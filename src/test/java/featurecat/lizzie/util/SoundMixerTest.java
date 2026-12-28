package featurecat.lizzie.util;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.SourceDataLine;
import org.junit.jupiter.api.Test;

class SoundMixerTest {
  private static final long MS = 1_000_000L;
  private static final AudioFormat FORMAT = new AudioFormat(22050, 16, 1, true, false);

  @Test
  void aBurstOfRequestsPlaysOnceForTheLastMove() {
    SoundMixer mixer = new SoundMixer(f -> null, w -> null, w -> {});
    for (int i = 0; i < 100; i++) mixer.requestAt("stone", "move" + i, i * 100_000L);
    mixer.requestAt("countdown", "5.wav", 0);

    assertEquals("5.wav", mixer.takeSettledForTest(9 * MS), "other kinds are not swallowed");
    assertNull(mixer.takeSettledForTest(9 * MS), "the burst has not settled yet");
    assertEquals("move99", mixer.takeSettledForTest(20 * MS));
    assertNull(mixer.takeSettledForTest(30 * MS));
  }

  @Test
  void movesAtKeyRepeatSpeedEachPlay() {
    SoundMixer mixer = new SoundMixer(f -> null, w -> null, w -> {});
    mixer.requestAt("stone", "a", 0);
    assertEquals("a", mixer.takeSettledForTest(SoundMixer.SETTLE_NANOS));
    mixer.requestAt("stone", "b", 33 * MS);
    assertEquals("b", mixer.takeSettledForTest(33 * MS + SoundMixer.SETTLE_NANOS));
  }

  @Test
  void overlappingSoundsAreAddedAndClipped() {
    List<SoundMixer.Voice> voices = new ArrayList<>();
    voices.add(new SoundMixer.Voice(new short[] {1000, 2000, 30000, 4}, 1));
    voices.add(new SoundMixer.Voice(new short[] {10, -20, 30000}, 1));
    short[] out = new short[4];

    SoundMixer.mix(voices, out);

    assertArrayEquals(new short[] {1010, 1980, Short.MAX_VALUE, 4}, out);
    assertTrue(voices.isEmpty(), "finished sounds are dropped");
  }

  @Test
  void aReplacedSoundFadesOutInsteadOfClicking() {
    short[] loud = new short[100];
    java.util.Arrays.fill(loud, (short) 10000);
    SoundMixer.Voice voice = new SoundMixer.Voice(loud, 1);
    voice.fadeOut(4);
    List<SoundMixer.Voice> voices = new ArrayList<>(List.of(voice));
    short[] out = new short[8];

    SoundMixer.mix(voices, out);

    assertArrayEquals(new short[] {10000, 7500, 5000, 2500, 0, 0, 0, 0}, out);
    assertTrue(voices.isEmpty());
  }

  @Test
  void soundsInQuickSuccessionShareOneLineAndArriveIntact() throws Exception {
    short[] clack = clack();
    AtomicInteger opened = new AtomicInteger();
    ByteArrayOutputStream written = new ByteArrayOutputStream();
    SoundMixer mixer =
        new SoundMixer(
            f -> {
              opened.incrementAndGet();
              return realTimeLine(written, new CountDownLatch(1));
            },
            w -> new SoundMixer.Pcm(FORMAT, clack),
            w -> {
              throw new AssertionError("no fallback for a supported sound");
            },
            TimeUnit.SECONDS.toNanos(10),
            0);

    mixer.play("stone", "/sound/Stone.wav");
    int first = awaitSound(written, clack, 0);
    mixer.play("stone", "/sound/Stone.wav");
    awaitSound(written, clack, first + clack.length);

    assertEquals(
        Math.round(22050 * (SoundMixer.TARGET_MS - SoundMixer.CHUNK_MS) / 1000f),
        first,
        "every sound starts after the same fixed fill");
    assertEquals(1, opened.get(), "moves in quick succession share the open line");
  }

  @Test
  void theHumIsAQuietSineThatContinuesAcrossChunks() {
    int amplitude = SoundMixer.KEEP_AWAKE_AMPLITUDE;
    assertEquals(-48, 20 * Math.log10(amplitude / 32767.0), 0.1);
    double step = 2 * Math.PI * SoundMixer.KEEP_AWAKE_HZ / 22050;
    short[] whole = new short[2 * 4410];
    SoundMixer.addHum(whole, 2, amplitude, 0, step, 0, 1102, false);
    short[] first = new short[2 * 1000];
    short[] second = new short[2 * 3410];
    double phase = SoundMixer.addHum(first, 2, amplitude, 0, step, 0, 1102, false);
    SoundMixer.addHum(second, 2, amplitude, phase, step, 1000, 1102, false);

    short[] joined = new short[whole.length];
    System.arraycopy(first, 0, joined, 0, first.length);
    System.arraycopy(second, 0, joined, first.length, second.length);
    assertArrayEquals(whole, joined, "chunks join without a step");
    assertEquals(0, whole[0], "it fades in from silence");
    for (int i = 0; i < whole.length; i += 2) assertEquals(whole[i], whole[i + 1]);
    assertEquals(amplitude, peak(whole, 2 * 1102, whole.length));
    assertTrue(peak(whole, 0, 2 * 200) < amplitude / 4, "it fades in");

    short[] ending = new short[1102];
    SoundMixer.addHum(ending, 1, amplitude, 0, step, 10_000, 1102, true);
    assertEquals(0, ending[ending.length - 1], "it fades out to silence");
  }

  @Test
  void warmingUpHumsBeforeTheFirstStone() throws Exception {
    short[] clack = clack();
    int amplitude = SoundMixer.KEEP_AWAKE_AMPLITUDE;
    AtomicInteger opened = new AtomicInteger();
    AtomicInteger decoded = new AtomicInteger();
    ByteArrayOutputStream written = new ByteArrayOutputStream();
    CountDownLatch closes = new CountDownLatch(1);
    SoundMixer mixer =
        new SoundMixer(
            f -> {
              opened.incrementAndGet();
              return realTimeLine(written, closes);
            },
            w -> {
              decoded.incrementAndGet();
              return new SoundMixer.Pcm(FORMAT, clack);
            },
            w -> {},
            TimeUnit.SECONDS.toNanos(10),
            amplitude);

    mixer.warmUp("/sound/Stone.wav");
    // Speakers that went quiet cut off the start of the first click: the line already plays a
    // hum, too low to hear but loud enough to keep them awake, before the first stone.
    short[] hum = awaitSamples(written, 5512);
    assertEquals(0, hum[0], "the hum fades in");
    assertEquals(amplitude, peak(hum, 3307, 5512), "after its fade-in it is at full level");
    assertEquals(1, opened.get());

    mixer.play("stone", "/sound/Stone.wav");
    awaitSound(written, clack, 5512, amplitude);
    assertEquals(1, opened.get(), "the first stone plays on the line that is already awake");
    assertEquals(1, decoded.get(), "with the sound decoded ahead");

    mixer.soundOff();
    assertTrue(closes.await(10, TimeUnit.SECONDS), "turning sound off ends the hum");
  }

  @Test
  void theLineKeepsHummingBetweenStones() throws Exception {
    short[] clack = clack();
    int amplitude = SoundMixer.KEEP_AWAKE_AMPLITUDE;
    AtomicInteger opened = new AtomicInteger();
    ByteArrayOutputStream written = new ByteArrayOutputStream();
    CountDownLatch closes = new CountDownLatch(1);
    SoundMixer mixer =
        new SoundMixer(
            f -> {
              opened.incrementAndGet();
              return realTimeLine(written, closes);
            },
            w -> new SoundMixer.Pcm(FORMAT, clack),
            w -> {},
            TimeUnit.SECONDS.toNanos(10),
            amplitude);

    mixer.play("stone", "/sound/Stone.wav");
    int end = awaitSound(written, clack, 0, amplitude) + clack.length;
    short[] pause = awaitSamples(written, end + 4410); // 200 ms after the stone
    mixer.play("stone", "/sound/Stone.wav");
    awaitSound(written, clack, end, amplitude);

    assertEquals(amplitude, peak(pause, end, end + 4410), "the pause is filled with the hum");
    assertEquals(1, opened.get(), "both stones play on the same running line");
    assertEquals(1, closes.getCount());
    mixer.soundOff();
    assertTrue(closes.await(10, TimeUnit.SECONDS));
  }

  @Test
  void theLineFadesOutAndClosesWhenKeepAwakeEnds() throws Exception {
    short[] clack = clack();
    int amplitude = SoundMixer.KEEP_AWAKE_AMPLITUDE;
    AtomicInteger opened = new AtomicInteger();
    ByteArrayOutputStream written = new ByteArrayOutputStream();
    CountDownLatch closes = new CountDownLatch(2);
    SoundMixer mixer =
        new SoundMixer(
            f -> {
              opened.incrementAndGet();
              return realTimeLine(written, closes);
            },
            w -> new SoundMixer.Pcm(FORMAT, clack),
            w -> {},
            TimeUnit.MILLISECONDS.toNanos(30),
            amplitude);

    mixer.play("stone", "/sound/Stone.wav");
    int first = awaitSound(written, clack, 0, amplitude);
    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
    while (closes.getCount() > 1 && System.nanoTime() < deadline) Thread.onSpinWait();
    assertEquals(1, closes.getCount(), "the line is closed once keep-awake has ended");
    short[] audio;
    synchronized (written) {
      audio = shorts(written.toByteArray());
    }
    assertEquals(0, audio[audio.length - 1], "the hum fades out instead of stopping with a step");
    assertTrue(peak(audio, first + clack.length, audio.length) <= amplitude);

    mixer.play("stone", "/sound/Stone.wav");
    awaitSound(written, clack, first + clack.length, amplitude);
    assertEquals(2, opened.get(), "the next stone opens the line again");
    assertTrue(closes.await(10, TimeUnit.SECONDS), "and that one is closed too");
  }

  @Test
  void movingTheMouseWakesTheHumOnlyWhileSoundIsOn() throws Exception {
    AtomicInteger opened = new AtomicInteger();
    ByteArrayOutputStream written = new ByteArrayOutputStream();
    CountDownLatch closes = new CountDownLatch(2);
    CountDownLatch fallback = new CountDownLatch(1);
    SoundMixer mixer =
        new SoundMixer(
            f -> {
              opened.incrementAndGet();
              return realTimeLine(written, closes);
            },
            w -> w.endsWith(".mid") ? null : new SoundMixer.Pcm(FORMAT, clack()),
            w -> fallback.countDown(),
            TimeUnit.MILLISECONDS.toNanos(30),
            SoundMixer.KEEP_AWAKE_AMPLITUDE);

    mixer.wake("/sound/Stone.wav");
    // Requests are handled in order: once this one has reached the fallback, the wake was handled.
    mixer.play("other", "/sound/other.mid");
    assertTrue(fallback.await(10, TimeUnit.SECONDS));
    assertEquals(0, opened.get(), "with sound off, moving the mouse starts nothing");

    mixer.warmUp("/sound/Stone.wav");
    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
    while (closes.getCount() > 1 && System.nanoTime() < deadline) Thread.onSpinWait();
    assertEquals(1, closes.getCount(), "the hum has ended after its keep-awake time");

    int before;
    synchronized (written) {
      before = written.size() / 2;
    }
    // Any mouse movement in the app's windows (board, dialogs, AI coach) wakes it.
    mixer
        .mouseWake("/sound/Stone.wav")
        .eventDispatched(
            new java.awt.event.MouseEvent(
                new java.awt.Panel(), java.awt.event.MouseEvent.MOUSE_MOVED, 0, 0, 5, 5, 0, false));
    short[] hum = awaitSamples(written, before + 2205);
    assertEquals(2, opened.get(), "moving the mouse starts the hum again");
    assertTrue(peak(hum, before, hum.length) > 0);
    assertTrue(closes.await(10, TimeUnit.SECONDS));
  }

  @Test
  void aDeviceErrorDoesNotSilenceLaterStones() throws Exception {
    AudioFormat format = new AudioFormat(22050, 16, 1, true, false);
    ByteArrayOutputStream written = new ByteArrayOutputStream();
    AtomicInteger opened = new AtomicInteger();
    CountDownLatch stops = new CountDownLatch(1);
    SoundMixer mixer =
        new SoundMixer(
            f -> {
              SourceDataLine real = fakeLine(written, stops);
              if (opened.incrementAndGet() > 1) return real;
              // The first device fails when started, like unplugged headphones.
              return (SourceDataLine)
                  Proxy.newProxyInstance(
                      SoundMixerTest.class.getClassLoader(),
                      new Class<?>[] {SourceDataLine.class},
                      (proxy, method, args) -> {
                        if (method.getName().equals("start")) {
                          throw new IllegalStateException("device went away");
                        }
                        return method.invoke(real, args);
                      });
            },
            w -> new SoundMixer.Pcm(format, new short[] {700, 700, 700}),
            w -> {},
            0,
            0);

    mixer.play("stone", "/sound/Stone.wav");
    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
    while (opened.get() < 1 && System.nanoTime() < deadline) Thread.onSpinWait();
    Thread.sleep(50); // let the failed sound finish failing
    mixer.play("stone", "/sound/Stone.wav");
    boolean heard = false;
    while (!heard && System.nanoTime() < deadline) {
      synchronized (written) {
        for (short v : shorts(written.toByteArray())) heard |= v == 700;
      }
    }
    assertTrue(heard, "the next stone plays on a newly opened line");
    assertEquals(2, opened.get());
  }

  @Test
  void aKeptSoundRingsOnUnderAsManyStonesAsThereAre() throws Exception {
    short[] ring = new short[22050 / 2];
    java.util.Arrays.fill(ring, (short) 3000);
    ByteArrayOutputStream written = new ByteArrayOutputStream();
    SoundMixer mixer =
        new SoundMixer(
            f -> realTimeLine(written, new CountDownLatch(1)),
            w -> new SoundMixer.Pcm(FORMAT, clack()),
            w -> {},
            TimeUnit.SECONDS.toNanos(10),
            0);
    mixer.keep(SoundMixer.MADE + "ring", new SoundMixer.Pcm(FORMAT, ring));

    mixer.play("made", SoundMixer.MADE + "ring");
    for (int i = 0; i < SoundMixer.MAX_VOICES + 3; i++) {
      Thread.sleep(9);
      mixer.play("stone", "/sound/Stone.wav");
    }
    int start = 22050 * (SoundMixer.TARGET_MS - SoundMixer.CHUNK_MS) / 1000;
    short[] audio = awaitSamples(written, start + 1 + ring.length);

    boolean stones = false;
    for (int i = start + 1; i < start + ring.length; i++) {
      assertTrue(audio[i] >= 3000, "cut off after " + (i - start) + " samples");
      stones |= audio[i] > 3000;
    }
    assertTrue(stones, "the stones are heard on top of it");
  }

  @Test
  void aMadeSoundIsMadeOnceForTheRateOfTheStones() {
    SoundMixer mixer = new SoundMixer(f -> null, w -> null, w -> {});
    List<Integer> rates = new ArrayList<>();
    MadeSound.Maker maker =
        rate -> {
          rates.add(rate);
          return new float[] {0, 1, -2};
        };
    assertTrue(MadeSound.make(mixer, "chime", maker));
    assertTrue(MadeSound.make(mixer, "chime", maker));
    assertEquals(List.of(22050), rates);
    assertTrue(mixer.has(SoundMixer.MADE + "chime"));
    assertTrue(!MadeSound.make(mixer, "nothing", rate -> null), "no sound, no fuss");
  }

  @Test
  void bundledSoundsDecodeToSixteenBitPcm() throws Exception {
    for (String name : List.of("Stone.wav", "deadStone.wav", "deadStoneMore.wav", "3.wav")) {
      SoundMixer.Pcm pcm = SoundPlayer.decode("/sound/" + name);
      assertEquals(16, pcm.format().getSampleSizeInBits(), name);
      assertTrue(pcm.samples().length > 2000, name);
    }
  }

  private static SourceDataLine fakeLine(ByteArrayOutputStream written, CountDownLatch stops) {
    boolean[] running = {false};
    return (SourceDataLine)
        Proxy.newProxyInstance(
            SoundMixerTest.class.getClassLoader(),
            new Class<?>[] {SourceDataLine.class},
            (proxy, method, args) ->
                switch (method.getName()) {
                  case "write" -> {
                    synchronized (written) {
                      written.write((byte[]) args[0], (int) args[1], (int) args[2]);
                    }
                    yield (int) args[2];
                  }
                  case "getBufferSize", "available" -> 1 << 16; // plays instantly
                  case "isRunning" -> running[0];
                  case "start" -> {
                    running[0] = true;
                    yield null;
                  }
                  case "stop" -> {
                    running[0] = false;
                    stops.countDown();
                    yield null;
                  }
                  default -> null;
                });
  }

  /** A line that plays its 200 ms buffer in real time, like a real device. */
  private static SourceDataLine realTimeLine(ByteArrayOutputStream written, CountDownLatch closes) {
    double bytesPerNano = 22050 * 2 / 1e9;
    int bufferSize = 22050 * 2 / 5;
    long[] queued = {0, System.nanoTime()}; // bytes not yet played, as of a time
    return (SourceDataLine)
        Proxy.newProxyInstance(
            SoundMixerTest.class.getClassLoader(),
            new Class<?>[] {SourceDataLine.class},
            (proxy, method, args) -> {
              synchronized (queued) {
                long now = System.nanoTime();
                queued[0] = Math.max(0, queued[0] - (long) ((now - queued[1]) * bytesPerNano));
                queued[1] = now;
                switch (method.getName()) {
                  case "write" -> {
                    synchronized (written) {
                      written.write((byte[]) args[0], (int) args[1], (int) args[2]);
                    }
                    queued[0] += (int) args[2];
                    return (int) args[2];
                  }
                  case "getBufferSize" -> {
                    return bufferSize;
                  }
                  case "available" -> {
                    return bufferSize - (int) queued[0];
                  }
                  case "close" -> {
                    closes.countDown();
                    return null;
                  }
                  default -> {
                    return null;
                  }
                }
              }
            });
  }

  /** Waits until {@code sound} has been written whole, at or after {@code from}; its index. */
  private static int awaitSound(ByteArrayOutputStream written, short[] sound, int from) {
    return awaitSound(written, sound, from, 0);
  }

  /** Like {@link #awaitSound}, allowing the hum ({@code tolerance}) to be added to the sound. */
  private static int awaitSound(
      ByteArrayOutputStream written, short[] sound, int from, int tolerance) {
    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
    while (System.nanoTime() < deadline) {
      short[] audio;
      synchronized (written) {
        audio = shorts(written.toByteArray());
      }
      search:
      for (int i = from; i + sound.length <= audio.length; i++) {
        for (int j = 0; j < sound.length; j++) {
          if (Math.abs(audio[i + j] - sound[j]) > tolerance) continue search;
        }
        return i;
      }
      Thread.onSpinWait();
    }
    throw new AssertionError("the sound was not played");
  }

  /** Waits until at least {@code count} samples have been written; all written so far. */
  private static short[] awaitSamples(ByteArrayOutputStream written, int count) {
    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
    while (System.nanoTime() < deadline) {
      synchronized (written) {
        if (written.size() >= 2 * count) return shorts(written.toByteArray());
      }
      Thread.onSpinWait();
    }
    throw new AssertionError("the line was not fed");
  }

  /** The largest magnitude among {@code samples[from..to)}. */
  private static int peak(short[] samples, int from, int to) {
    int peak = 0;
    for (int i = from; i < to; i++) peak = Math.max(peak, Math.abs(samples[i]));
    return peak;
  }

  /** 100 ms of distinct, non-zero samples. */
  private static short[] clack() {
    short[] clack = new short[2205];
    for (int i = 0; i < clack.length; i++) clack[i] = (short) (1000 + i);
    return clack;
  }

  private static short[] shorts(byte[] bytes) {
    short[] out = new short[bytes.length / 2];
    for (int i = 0; i < out.length; i++) {
      out[i] = (short) ((bytes[2 * i] & 0xff) | (bytes[2 * i + 1] << 8));
    }
    return out;
  }
}
