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
            TimeUnit.SECONDS.toNanos(10));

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
  void aStoneAfterAPauseStartsANewStream() throws Exception {
    short[] clack = clack();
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
            TimeUnit.MILLISECONDS.toNanos(30));

    mixer.play("stone", "/sound/Stone.wav");
    int first = awaitSound(written, clack, 0);
    // A line kept running through the pause (silent, or with a quiet keep-awake signal) cut off
    // the start of the next click on some systems: it is closed once the sound has played.
    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
    while (closes.getCount() > 1 && System.nanoTime() < deadline) Thread.onSpinWait();
    assertEquals(1, closes.getCount(), "the line is closed after the sound and a short linger");

    mixer.play("stone", "/sound/Stone.wav");
    awaitSound(written, clack, first + clack.length);
    assertEquals(2, opened.get(), "the next stone opens a new line");
    assertTrue(closes.await(10, TimeUnit.SECONDS), "and that one is closed too");
  }

  @Test
  void preloadingDecodesWithoutOpeningALine() throws Exception {
    short[] clack = clack();
    AtomicInteger opened = new AtomicInteger();
    AtomicInteger decoded = new AtomicInteger();
    ByteArrayOutputStream written = new ByteArrayOutputStream();
    CountDownLatch fallback = new CountDownLatch(1);
    SoundMixer mixer =
        new SoundMixer(
            f -> {
              opened.incrementAndGet();
              return fakeLine(written, new CountDownLatch(1));
            },
            w -> {
              if (w.equals("/sound/other.mid")) return null;
              decoded.incrementAndGet();
              return new SoundMixer.Pcm(FORMAT, clack);
            },
            w -> fallback.countDown(),
            0);

    mixer.preload("preload", "/sound/Stone.wav");
    // Requests are handled in order: once this one has reached the fallback, preloading is done.
    mixer.play("other", "/sound/other.mid");
    assertTrue(fallback.await(10, TimeUnit.SECONDS));

    assertEquals(1, decoded.get(), "the stone sound is decoded ahead of the first move");
    assertEquals(0, opened.get(), "no line runs before the first stone");
    mixer.play("stone", "/sound/Stone.wav");
    awaitSound(written, clack, 0);
    assertEquals(1, decoded.get(), "the first stone uses the decoded sound");
    assertEquals(1, opened.get());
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
    long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
    while (System.nanoTime() < deadline) {
      short[] audio;
      synchronized (written) {
        audio = shorts(written.toByteArray());
      }
      for (int i = from; i + sound.length <= audio.length; i++) {
        if (audio[i] == sound[0]
            && java.util.Arrays.equals(audio, i, i + sound.length, sound, 0, sound.length)) {
          return i;
        }
      }
      Thread.onSpinWait();
    }
    throw new AssertionError("the sound was not played");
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
