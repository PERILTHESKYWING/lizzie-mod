package featurecat.lizzie.util;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.SourceDataLine;

/**
 * Plays the short stone, capture and countdown sounds with a steady, low latency.
 *
 * <p>Each sound used to start a thread that opened a new audio line, which takes from a few to a
 * few hundred milliseconds depending on the system, so the click came at a different delay every
 * time; a shared counter (not thread safe) dropped sounds, and a jump through many moves started a
 * burst of threads. Here the sounds are decoded once, and a single audio thread mixes up to {@link
 * #MAX_VOICES} overlapping sounds on one line, keeping its buffer at a fixed fill so every sound is
 * heard the same time after its move. Requests that come within {@link #SETTLE_NANOS} of each other
 * (a jump through many moves) play once, for the last one.
 *
 * <p>Between sounds the line keeps playing a hum too low to hear ({@link #KEEP_AWAKE_DBFS}), from
 * start-up and for {@link #KEEP_AWAKE_NANOS} after the last sound. Many speakers and sound systems
 * go quiet after about a second without sound and swallow the start of the next one while they come
 * back, so the click of a stone after a pause, and of the first stone, lost its attack and only a
 * muffled tail was heard. Silence, or a signal far below the hum, does not keep them awake. To save
 * power the hum also ends when analysis is stopped, and moving the mouse over the board brings it
 * back ({@link #wake}) before the next stone.
 */
final class SoundMixer {
  static final long SETTLE_NANOS = 8_000_000L;
  static final int MAX_VOICES = 4;
  static final int CHUNK_MS = 10;
  static final int TARGET_MS = 40;
  static final int FADE_MS = 4;

  /** How long the line keeps playing the hum after the last sound or wake before it is closed. */
  static final long KEEP_AWAKE_NANOS = 60_000_000_000L;

  /** The hum ends once analysis has been off this long, so brief pauses in analysis do not. */
  static final long ANALYSIS_STOP_NANOS = 3_000_000_000L;

  /** Mouse movements wake the hum at most this often. */
  static final long WAKE_INTERVAL_NANOS = 500_000_000L;

  /**
   * Level of the keep-awake hum. On a Windows PC whose speakers cut the start of sounds after a
   * pause, a 25 Hz hum kept them awake at -54 dBFS and louder but not at -66 dBFS (nor at -84 or as
   * digital silence); -48 leaves a margin for a lower volume. A 25 Hz tone this quiet is far below
   * hearing, and small speakers barely reproduce it.
   */
  static final double KEEP_AWAKE_DBFS = -48;

  static final double KEEP_AWAKE_HZ = 25;

  /** The hum's peak in 16-bit steps. */
  static final int KEEP_AWAKE_AMPLITUDE =
      (int) Math.round(Short.MAX_VALUE * Math.pow(10, KEEP_AWAKE_DBFS / 20));

  /** The hum fades in and out over this long, so it never starts or stops with a step. */
  static final int HUM_FADE_MS = 50;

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

  /** Whether the line was started (Java's isRunning() turns false during a momentary gap). */
  private boolean started;

  /** When the last chunk with sound in it was written. */
  private long lastSoundNanos;

  /** The hum's phase in radians, and how many frames of it the line has played. */
  private double humPhase;

  private long humFrames;

  /** Whether sound was turned off: the hum ends once the sounds still playing have finished. */
  private boolean humStopped;

  /** Whether analysis ran since the hum (re)started, and since when it has been off. */
  private boolean analysisSeen;

  private boolean analysisOff;
  private long analysisOffSince;

  /** Whether analysis is running; read on the audio thread. */
  private volatile BooleanSupplier analysing = () -> false;

  /** Whether sound is on, so mouse movements may wake the hum. */
  private volatile boolean soundOn;

  private volatile long lastWakeNanos;

  private short[] mixBuffer = new short[0];
  private byte[] byteBuffer = new byte[0];

  SoundMixer(SoundPlayer.LineProvider lines, Decoder decoder, Consumer<String> fallback) {
    this(lines, decoder, fallback, KEEP_AWAKE_NANOS, KEEP_AWAKE_AMPLITUDE);
  }

  SoundMixer(
      SoundPlayer.LineProvider lines,
      Decoder decoder,
      Consumer<String> fallback,
      long keepAwakeNanos,
      int humAmplitude) {
    this(lines, decoder, fallback, keepAwakeNanos, humAmplitude, ANALYSIS_STOP_NANOS);
  }

  /**
   * {@code keepAwakeNanos}: how long the line keeps running after the last sound; {@code
   * humAmplitude}: the keep-awake hum's peak in 16-bit steps (0 keeps the line silent); {@code
   * analysisStopNanos}: how long analysis must stay off before the hum ends.
   */
  SoundMixer(
      SoundPlayer.LineProvider lines,
      Decoder decoder,
      Consumer<String> fallback,
      long keepAwakeNanos,
      int humAmplitude,
      long analysisStopNanos) {
    this.lines = lines;
    this.decoder = decoder;
    this.fallback = fallback;
    this.keepAwakeNanos = keepAwakeNanos;
    this.humAmplitude = humAmplitude;
    this.analysisStopNanos = analysisStopNanos;
  }

  private final long keepAwakeNanos;
  private final int humAmplitude;
  private final long analysisStopNanos;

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
  private static final String STOP = "stop:";
  private static final String KEEP_AWAKE = "keep-awake";

  /**
   * Sound is on: decodes {@code wav} and starts the line with the keep-awake hum, so the first
   * stone finds the audio device awake.
   */
  void warmUp(String wav) {
    soundOn = true;
    play(KEEP_AWAKE, WARM_UP + wav);
  }

  /** Sound was turned off: the hum ends once the sounds still playing have finished. */
  void soundOff() {
    soundOn = false;
    play(KEEP_AWAKE, STOP);
  }

  /**
   * The mouse moved over the board: while sound is on, (re)starts the hum so the speakers are awake
   * when the next stone is placed. Cheap enough to call on every mouse movement.
   */
  void wake(String wav) {
    if (!soundOn) return;
    long now = System.nanoTime();
    if (now - lastWakeNanos < WAKE_INTERVAL_NANOS) return;
    lastWakeNanos = now;
    play(KEEP_AWAKE, WARM_UP + wav);
  }

  /** Tells whether analysis is running; the hum ends when analysis is stopped. */
  void followAnalysis(BooleanSupplier analysing) {
    this.analysing = analysing;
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
          if (STOP.equals(wav)) {
            humStopped = true;
          } else if (wav != null && wav.startsWith(WARM_UP)) {
            startHum(wav.substring(WARM_UP.length()));
          } else if (wav != null) {
            startVoice(wav);
          }
          // An open line is fed while it plays or keeps awake, and closed once that ends.
          if (line != null) feedLine();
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
   * Waits until a request has settled, the line wants more audio or keep-awake has ended; returns
   * the request or null. While no line is open, it sleeps without waking up.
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
        } else if (line != null) {
          return null; // keep-awake has ended: fade the hum out and close the line
        } else if (!pending.isEmpty()) {
          wait = nanosUntilSettled(now);
        } else {
          lock.wait();
          continue;
        }
        java.util.concurrent.TimeUnit.NANOSECONDS.timedWait(lock, Math.max(1_000_000L, wait));
      }
    }
  }

  /** Decodes {@code wav} into the cache and starts the line with the hum. */
  private void startHum(String wav) {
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
    humStopped = false;
    analysisSeen = false;
    analysisOff = false;
    if (!started) {
      line.start();
      started = true;
      humPhase = 0;
      humFrames = 0;
      short[] leadIn = new short[frames(TARGET_MS - CHUNK_MS) * lineFormat.getChannels()];
      addHum(leadIn, false);
      write(leadIn);
    }
  }

  /** Whether the line keeps playing the hum to keep the audio device awake. */
  private boolean keepingAwake(long now) {
    return line != null
        && started
        && !humStopped
        && now - lastSoundNanos < keepAwakeNanos
        && !analysisStopped(now);
  }

  /** Whether analysis ran since the hum started and has been off for {@code analysisStopNanos}. */
  private boolean analysisStopped(long now) {
    if (analysing.getAsBoolean()) {
      analysisSeen = true;
      analysisOff = false;
      return false;
    }
    if (!analysisSeen) return false; // a game played without analysis keeps the hum
    if (!analysisOff) {
      analysisOff = true;
      analysisOffSince = now;
    }
    return now - analysisOffSince >= analysisStopNanos;
  }

  /** Adds the next stretch of the hum to {@code samples}, fading it out when {@code ending}. */
  private void addHum(short[] samples, boolean ending) {
    if (humAmplitude <= 0) return;
    double step = 2 * Math.PI * KEEP_AWAKE_HZ / lineFormat.getFrameRate();
    humPhase =
        addHum(
            samples,
            lineFormat.getChannels(),
            humAmplitude,
            humPhase,
            step,
            humFrames,
            frames(HUM_FADE_MS),
            ending);
    humFrames += samples.length / lineFormat.getChannels();
  }

  /**
   * Adds a sine of peak {@code amplitude} to the interleaved {@code samples}, starting at {@code
   * phase} and advancing {@code step} radians a frame; returns the phase to continue from. The
   * first {@code fadeFrames} frames of the hum ({@code playedFrames} counts those already played)
   * fade it in; with {@code ending}, it fades out to silence across {@code samples}.
   */
  static double addHum(
      short[] samples,
      int channels,
      int amplitude,
      double phase,
      double step,
      long playedFrames,
      int fadeFrames,
      boolean ending) {
    int frames = samples.length / channels;
    for (int f = 0; f < frames; f++) {
      double gain = Math.min(1, (playedFrames + f) / (double) Math.max(1, fadeFrames));
      if (ending) gain *= 1 - (f + 1) / (double) frames;
      int hum = (int) Math.round(amplitude * gain * Math.sin(phase));
      for (int c = 0; c < channels; c++) {
        int i = f * channels + c;
        samples[i] = (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, samples[i] + hum));
      }
      phase += step;
      if (phase >= 2 * Math.PI) phase -= 2 * Math.PI;
    }
    return phase;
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
        boolean sounding = !voices.isEmpty();
        mix(voices, mixBuffer);
        addHum(mixBuffer, false);
        write(mixBuffer);
        if (sounding) lastSoundNanos = System.nanoTime();
      }
      if (voices.isEmpty() && !keepingAwake(System.nanoTime())) {
        if (started) {
          short[] fadeOut = new short[frames(HUM_FADE_MS) * lineFormat.getChannels()];
          addHum(fadeOut, true);
          write(fadeOut);
          line.drain();
        }
        closeLine();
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
