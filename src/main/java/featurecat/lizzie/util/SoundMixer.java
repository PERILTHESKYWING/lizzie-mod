package featurecat.lizzie.util;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.SourceDataLine;

/**
 * Plays the short stone, capture and countdown sounds with a steady, low latency.
 *
 * <p>Each sound used to start a thread that opened a new audio line, which takes from a few to a
 * few hundred milliseconds depending on the system, so the click came at a different delay every
 * time; a shared counter (not thread safe) dropped sounds, and a jump through many moves started a
 * burst of threads. Here the sounds are decoded once, one line stays open, and a single audio
 * thread mixes up to {@link #MAX_VOICES} overlapping sounds, keeping the line's buffer at a fixed
 * fill so every sound is heard the same time after its move. Requests that come within {@link
 * #SETTLE_NANOS} of each other (a jump through many moves) play once, for the last one. Between
 * sounds the line plays an inaudible signal that keeps the audio device awake ({@link
 * #KEEP_AWAKE_LEVEL}).
 */
final class SoundMixer {
  static final long SETTLE_NANOS = 8_000_000L;
  static final int MAX_VOICES = 4;
  static final int CHUNK_MS = 10;
  static final int TARGET_MS = 40;
  static final int FADE_MS = 4;
  static final long IDLE_CLOSE_NANOS = 5L * 60 * 1_000_000_000L;

  /**
   * How long the line keeps playing after the last sound. Many audio devices (Bluetooth, HDMI, USB
   * headsets, power-saving sound cards) fall asleep within a second of silence and swallow the
   * first few hundred milliseconds when sound resumes, which is longer than a stone's click: stones
   * after a pause were not heard. A running stream keeps the device awake.
   */
  static final long KEEP_AWAKE_NANOS = 15L * 60 * 1_000_000_000L;

  /**
   * The keep-awake stream is a 25 Hz square wave of this many 16-bit steps (about -84 dBFS), not
   * digital silence. Some devices (HDMI and DisplayPort monitors, USB and wireless headsets,
   * amplifiers with a noise gate) stay asleep while a stream runs if its samples are all zero, so a
   * stream of zeros still cut off the click of a stone placed after a second's pause, and of the
   * first stone. This signal is far below what can be heard, but it is not silence.
   */
  static final int KEEP_AWAKE_LEVEL = 2;

  static final int KEEP_AWAKE_HALF_PERIOD_MS = 20;

  /** Decoded audio: signed 16-bit little-endian samples, interleaved by channel. */
  record Pcm(AudioFormat format, short[] samples) {}

  @FunctionalInterface
  interface Decoder {
    /** The decoded sound, or null when it cannot be decoded to 16-bit PCM (played the old way). */
    Pcm decode(String wav) throws Exception;
  }

  private static volatile SoundMixer shared;

  private final SoundPlayer.LineProvider lines;
  private final Decoder decoder;
  private final Consumer<String> fallback;

  private final Object lock = new Object();

  /** The newest request of each kind (stones, countdown), by kind; guarded by lock. */
  private final Map<String, Request> pending = new java.util.LinkedHashMap<>();

  private record Request(String wav, long at) {}

  private Thread thread; // guarded by lock

  // Audio thread only.
  private final Map<String, Pcm> cache = new HashMap<>();
  private final List<Voice> voices = new ArrayList<>();
  private SourceDataLine line;
  private AudioFormat lineFormat;
  private long idleSince;

  /** Whether the line was started (Java's isRunning() turns false during a momentary gap). */
  private boolean started;

  private long lastSoundNanos;

  /** Where the keep-awake signal is, so chunks join without a step. */
  private long keepAwakeFrame;

  private short[] mixBuffer = new short[0];
  private byte[] byteBuffer = new byte[0];

  SoundMixer(SoundPlayer.LineProvider lines, Decoder decoder, Consumer<String> fallback) {
    this(lines, decoder, fallback, KEEP_AWAKE_NANOS);
  }

  SoundMixer(
      SoundPlayer.LineProvider lines,
      Decoder decoder,
      Consumer<String> fallback,
      long keepAwakeNanos) {
    this.lines = lines;
    this.decoder = decoder;
    this.fallback = fallback;
    this.keepAwakeNanos = keepAwakeNanos;
  }

  private final long keepAwakeNanos;

  static SoundMixer shared() {
    SoundMixer m = shared;
    if (m == null) {
      synchronized (SoundMixer.class) {
        m = shared;
        if (m == null) {
          m =
              new SoundMixer(
                  SoundPlayer::defaultLine,
                  SoundPlayer::decode,
                  wav -> {
                    Thread t = new Thread(() -> SoundPlayer.play(wav), "sound-fallback");
                    t.setDaemon(true);
                    t.start();
                  });
          shared = m;
        }
      }
    }
    return m;
  }

  /**
   * Asks for {@code wav} to be played; returns at once. A newer request of the same {@code kind}
   * within {@link #SETTLE_NANOS} replaces it, so a burst plays once; other kinds are kept.
   */
  void play(String kind, String wav) {
    synchronized (lock) {
      pending.put(kind, new Request(wav, System.nanoTime()));
      if (thread == null || !thread.isAlive()) {
        thread = new Thread(this::run, "stone-sound");
        thread.setDaemon(true);
        thread.setPriority(Math.min(Thread.MAX_PRIORITY, Thread.NORM_PRIORITY + 3));
        thread.start();
      }
      lock.notifyAll();
    }
  }

  /** A request nothing newer of its kind followed for {@link #SETTLE_NANOS}. Holds the lock. */
  String takeSettled(long now) {
    for (var it = pending.values().iterator(); it.hasNext(); ) {
      Request r = it.next();
      if (now - r.at() >= SETTLE_NANOS) {
        it.remove();
        return r.wav();
      }
    }
    return null;
  }

  /** How long until the next pending request settles; Long.MAX_VALUE when none. Holds the lock. */
  private long nanosUntilSettled(long now) {
    long wait = Long.MAX_VALUE;
    for (Request r : pending.values()) wait = Math.min(wait, SETTLE_NANOS - (now - r.at()));
    return wait;
  }

  private static final String WARM_UP = "warm-up:";

  /** Opens the audio line ahead of the first sound and keeps the device awake. */
  void warmUp(String kind, String wav) {
    play(kind, WARM_UP + wav);
  }

  /** For tests: records a request made at {@code at} without starting the audio thread. */
  void requestAt(String kind, String wav, long at) {
    synchronized (lock) {
      pending.put(kind, new Request(wav, at));
    }
  }

  String takeSettledForTest(long now) {
    synchronized (lock) {
      return takeSettled(now);
    }
  }

  private void run() {
    try {
      while (true) {
        String wav = awaitWork();
        try {
          if (wav != null && wav.startsWith(WARM_UP)) warmUp(wav.substring(WARM_UP.length()));
          else if (wav != null) startVoice(wav);
          // A started line is fed while it plays or keeps awake, and stopped once that ends.
          if (line != null && (!voices.isEmpty() || started)) feedLine();
        } catch (RuntimeException e) {
          // A device that went away (headphones, Bluetooth, a changed default device) must not
          // end the audio thread: drop this sound, close the line, open it again for the next.
          SoundPlayer.reportFailure(e);
          voices.clear();
          closeLine();
        }
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    } finally {
      closeLine();
    }
  }

  /**
   * Waits until a request has settled or the line wants more audio; returns the request or null.
   * While nothing plays, it sleeps without waking up, and closes the line after a long silence.
   */
  private String awaitWork() throws InterruptedException {
    synchronized (lock) {
      while (true) {
        long now = System.nanoTime();
        String wav = takeSettled(now);
        if (wav != null) return wav;
        long wait;
        if (!voices.isEmpty() || keepingAwake(now)) {
          wait = nanosUntilLineNeedsAudio();
          if (wait <= 0) return null;
          wait = Math.min(wait, nanosUntilSettled(now));
        } else if (started) {
          return null; // keep-awake has ended: drain and stop the line before it idles
        } else if (!pending.isEmpty()) {
          wait = nanosUntilSettled(now);
        } else if (line != null) {
          long idleFrom = Math.max(idleSince, lastSoundNanos + keepAwakeNanos);
          wait = IDLE_CLOSE_NANOS - (now - idleFrom);
          if (wait <= 0) {
            closeLine();
            continue;
          }
        } else {
          lock.wait();
          continue;
        }
        java.util.concurrent.TimeUnit.NANOSECONDS.timedWait(lock, Math.max(1_000_000L, wait));
      }
    }
  }

  private void startVoice(String wav) {
    Pcm pcm;
    try {
      pcm = cache.get(wav);
      if (pcm == null) {
        pcm = decoder.decode(wav);
        if (pcm != null) cache.put(wav, pcm);
      }
    } catch (Exception e) {
      SoundPlayer.reportFailure(e);
      return;
    }
    if (pcm == null) {
      fallback.accept(wav);
      return;
    }
    if (line == null || !sameFormat(lineFormat, pcm.format())) {
      if (!voices.isEmpty()) {
        fallback.accept(wav); // another format while sounds play: play this one on its own
        return;
      }
      if (!openLine(pcm.format())) return;
    }
    startStreaming();
    int fade = frames(FADE_MS);
    int playing = 0;
    for (Voice v : voices) if (!v.fading()) playing++;
    for (int i = 0; playing >= MAX_VOICES && i < voices.size(); i++) {
      if (!voices.get(i).fading()) {
        voices.get(i).fadeOut(fade); // the oldest stops, softly, without a click
        playing--;
      }
    }
    voices.add(new Voice(pcm.samples(), lineFormat.getChannels()));
  }

  /** Starts the line at the steady-state fill, so the first sound is as late as the next ones. */
  private void startStreaming() {
    lastSoundNanos = System.nanoTime();
    if (!started) {
      line.start();
      started = true;
      short[] leadIn = new short[frames(TARGET_MS - CHUNK_MS) * lineFormat.getChannels()];
      addKeepAwakeSignal(leadIn);
      write(leadIn);
    }
  }

  /** Whether the line plays the keep-awake signal between sounds. */
  private boolean keepingAwake(long now) {
    return line != null && started && now - lastSoundNanos < keepAwakeNanos;
  }

  /**
   * Opens the line for {@code wav}'s format and starts the keep-awake stream, so even the first
   * stone after start-up finds the audio device awake.
   */
  private void warmUp(String wav) {
    try {
      Pcm pcm = cache.get(wav);
      if (pcm == null) {
        pcm = decoder.decode(wav);
        if (pcm == null) return;
        cache.put(wav, pcm);
      }
      if (line == null && !openLine(pcm.format())) return;
      startStreaming();
    } catch (Exception e) {
      SoundPlayer.reportFailure(e);
    }
  }

  /** Mixes and writes one chunk, or several until the line holds the target fill. */
  private void feedLine() {
    try {
      // At most one target fill per pass, so new requests are picked up in between.
      for (int chunk = 0;
          chunk <= TARGET_MS / CHUNK_MS
              && (!voices.isEmpty() || keepingAwake(System.nanoTime()))
              && nanosUntilLineNeedsAudio() <= 0;
          chunk++) {
        int samples = frames(CHUNK_MS) * lineFormat.getChannels();
        if (mixBuffer.length != samples) mixBuffer = new short[samples];
        mix(voices, mixBuffer);
        addKeepAwakeSignal(mixBuffer);
        write(mixBuffer);
      }
      if (voices.isEmpty() && started && !keepingAwake(System.nanoTime())) {
        line.drain();
        line.stop();
        started = false;
        idleSince = System.nanoTime();
      }
    } catch (RuntimeException e) {
      SoundPlayer.reportFailure(e);
      voices.clear();
      closeLine(); // a device that went away may be back for the next move
    }
  }

  /** Adds the voices into {@code out} (cleared first), dropping the ones that finished. */
  static void mix(List<Voice> voices, short[] out) {
    int[] sum = new int[out.length];
    for (int i = voices.size() - 1; i >= 0; i--) {
      if (!voices.get(i).addTo(sum)) voices.remove(i);
    }
    for (int i = 0; i < out.length; i++) {
      out[i] = (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, sum[i]));
    }
  }

  /** Adds the keep-awake signal to {@code samples} unless keep-awake is off. */
  private void addKeepAwakeSignal(short[] samples) {
    if (keepAwakeNanos <= 0) return;
    keepAwakeFrame =
        addKeepAwakeSignal(
            samples, lineFormat.getChannels(), keepAwakeFrame, frames(KEEP_AWAKE_HALF_PERIOD_MS));
  }

  /**
   * Adds {@link #KEEP_AWAKE_LEVEL} or its negative, switching every {@code halfPeriodFrames}
   * frames, to the interleaved {@code samples}, starting {@code frame} frames into the wave.
   * Returns where the next chunk continues.
   */
  static long addKeepAwakeSignal(short[] samples, int channels, long frame, int halfPeriodFrames) {
    for (int i = 0; i + channels <= samples.length; i += channels, frame++) {
      int level = (frame / halfPeriodFrames) % 2 == 0 ? KEEP_AWAKE_LEVEL : -KEEP_AWAKE_LEVEL;
      for (int c = 0; c < channels; c++) {
        int sum = samples[i + c] + level;
        samples[i + c] = (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, sum));
      }
    }
    return frame % (2L * halfPeriodFrames);
  }

  /** Writes 16-bit little-endian {@code samples} to the line. */
  private void write(short[] samples) {
    if (byteBuffer.length != samples.length * 2) byteBuffer = new byte[samples.length * 2];
    for (int i = 0; i < samples.length; i++) {
      byteBuffer[2 * i] = (byte) samples[i];
      byteBuffer[2 * i + 1] = (byte) (samples[i] >> 8);
    }
    line.write(byteBuffer, 0, byteBuffer.length);
  }

  private long nanosUntilLineNeedsAudio() {
    if (line == null) return 0;
    int queued = line.getBufferSize() - line.available();
    int target = frames(TARGET_MS) * lineFormat.getFrameSize();
    if (queued < target) return 0;
    double bytesPerNano = lineFormat.getFrameRate() * lineFormat.getFrameSize() / 1e9;
    return (long) ((queued - target) / bytesPerNano);
  }

  private boolean openLine(AudioFormat format) {
    closeLine();
    try {
      SourceDataLine l = lines.openLine(format);
      try {
        // Room for a little more than the target fill; most systems round this up.
        int bytes = frames(format, TARGET_MS * 2) * format.getFrameSize();
        l.open(format, bytes);
      } catch (Exception e) {
        l.close();
        throw e;
      }
      line = l;
      lineFormat = format;
      started = false;
      idleSince = System.nanoTime();
      return true;
    } catch (Exception e) {
      SoundPlayer.reportFailure(e);
      return false;
    }
  }

  private void closeLine() {
    if (line != null) {
      try {
        line.close();
      } catch (RuntimeException ignored) {
        // closing a line of a device that went away
      }
      line = null;
      lineFormat = null;
    }
    started = false;
  }

  private int frames(int millis) {
    return frames(lineFormat, millis);
  }

  private static int frames(AudioFormat format, int millis) {
    return Math.max(1, Math.round(format.getFrameRate() * millis / 1000f));
  }

  static boolean sameFormat(AudioFormat a, AudioFormat b) {
    return a != null
        && b != null
        && a.getSampleRate() == b.getSampleRate()
        && a.getChannels() == b.getChannels()
        && a.getSampleSizeInBits() == b.getSampleSizeInBits()
        && a.getEncoding().equals(b.getEncoding())
        && a.isBigEndian() == b.isBigEndian();
  }

  /** One sound being played. */
  static final class Voice {
    private final short[] samples;
    private final int channels;
    private int position;
    private int fadeTotal;
    private int fadeLeft = -1;

    Voice(short[] samples, int channels) {
      this.samples = samples;
      this.channels = channels;
    }

    boolean fading() {
      return fadeLeft >= 0;
    }

    /** Ends the sound with a linear fade over {@code frames} frames. */
    void fadeOut(int frames) {
      fadeTotal = Math.max(1, frames);
      fadeLeft = fadeTotal;
    }

    /** Adds the next samples; false once the sound has ended. */
    boolean addTo(int[] sum) {
      for (int i = 0; i < sum.length; i += channels) {
        if (position >= samples.length || fadeLeft == 0) return false;
        double gain = fadeLeft > 0 ? (double) fadeLeft / fadeTotal : 1;
        for (int c = 0; c < channels && position < samples.length; c++) {
          sum[i + c] += (int) Math.round(samples[position++] * gain);
        }
        if (fadeLeft > 0) fadeLeft--;
      }
      return position < samples.length && fadeLeft != 0;
    }
  }
}
