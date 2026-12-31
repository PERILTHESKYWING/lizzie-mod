package featurecat.lizzie.music;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.BooleanSupplier;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Quiet music that follows the game, made while it plays. It has an audio line and a thread of its
 * own, so the stones' sound is not touched, and holds both only while it can be heard: turned off,
 * or with the app behind other windows, it fades out and closes the line.
 */
public class Music implements AutoCloseable {
  /** Where the sound goes. */
  interface Speaker extends AutoCloseable {
    /** Takes 16-bit stereo samples and returns when there is room for the next ones. */
    void write(byte[] samples);

    @Override
    void close();
  }

  @FunctionalInterface
  interface Speakers {
    Speaker open(AudioFormat format) throws Exception;
  }

  static final int RATE = 44100;
  static final int CHUNK = RATE / 50;

  /** Well under the stones, so that it stays behind the game. */
  private static final double LOUDNESS = 0.36;

  /**
   * Under the notes a hum too low and too quiet to hear goes on, or some speakers fall asleep and
   * swallow the start of the next note: the values that {@code SoundMixer} found out (-48 dBFS).
   */
  static final double HUM = 0.004;

  static final double HUM_HZ = 25;

  private static final double FADE_SECONDS = 1.6;

  /** How often a silent player looks whether it is wanted again. */
  private static final long LOOK_MILLIS = 500;

  /** How long it waits after a sound device failed before it tries again. */
  private static final long RETRY_MILLIS = 60_000;

  private static final Logger LOG = LoggerFactory.getLogger(Music.class);

  private final Speakers speakers;
  private final BooleanSupplier heard;
  private final Random random;
  private final long retryMillis;
  private Thread thread; // guarded by this; none when nothing is to be played
  private volatile boolean on;
  private volatile double tension = Tension.UNKNOWN;

  /**
   * @param heard whether the app is in front, so that somebody listens
   */
  public Music(BooleanSupplier heard) {
    this(Music::system, heard, new Random(), RETRY_MILLIS);
  }

  Music(Speakers speakers, BooleanSupplier heard, Random random, long retryMillis) {
    this.speakers = speakers;
    this.heard = heard;
    this.random = random;
    this.retryMillis = retryMillis;
  }

  public synchronized void setOn(boolean value) {
    on = value;
    if (value && thread == null) {
      thread = new Thread(this::run, "music");
      thread.setDaemon(true);
      thread.start();
    }
    notifyAll();
  }

  public boolean isOn() {
    return on;
  }

  /** What the next phrases are to sound like, from 0 (calm) to 1. */
  public void setTension(double value) {
    tension = value;
  }

  private static Speaker system(AudioFormat format) throws Exception {
    SourceDataLine line = AudioSystem.getSourceDataLine(format);
    line.open(format, RATE / 5 * format.getFrameSize());
    line.start();
    return new Speaker() {
      private boolean broken;

      @Override
      public void write(byte[] samples) {
        if (line.write(samples, 0, samples.length) < samples.length) {
          broken = true;
          throw new IllegalStateException("The sound device stopped taking samples");
        }
      }

      @Override
      public void close() {
        if (!broken) line.drain(); // a line that stopped would never be empty
        line.close();
      }
    };
  }

  private void run() {
    boolean failed = false;
    try {
      while (isWanted()) {
        long pause = LOOK_MILLIS;
        try {
          if (heard.getAsBoolean()) {
            play();
            failed = false;
          }
        } catch (Exception e) {
          if (!failed) LOG.warn("No sound device plays the music", e);
          failed = true;
          pause = retryMillis;
        }
        long until = System.nanoTime() + pause * 1_000_000;
        synchronized (this) {
          for (long left; on && (left = until - System.nanoTime()) > 0; ) {
            wait(left / 1_000_000 + 1);
          }
        }
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  /** Whether the thread goes on; when it does not, the next switch starts a new one. */
  private synchronized boolean isWanted() {
    if (!on) thread = null;
    return on;
  }

  /** Plays until nobody listens any more. */
  private void play() throws Exception {
    AudioFormat format = new AudioFormat(RATE, 16, 2, true, false);
    try (Speaker speaker = speakers.open(format)) {
      Band band = new Band(random);
      double gain = 0;
      double fade = CHUNK / (FADE_SECONDS * RATE);
      byte[] bytes = new byte[CHUNK * 4];
      while (true) {
        boolean wanted = on && heard.getAsBoolean();
        double next = Math.max(0, Math.min(1, gain + (wanted ? fade : -fade)));
        if (!wanted && next <= 0) return;
        band.play(tension, gain, next, bytes);
        gain = next;
        speaker.write(bytes);
      }
    }
  }

  /** The strings in their room, and what they play. */
  static final class Band {
    private final Random random;
    private final Composer composer;
    private final Room room = new Room(RATE);
    private final List<Pluck> strings = new ArrayList<>();
    private final List<Composer.Note> waiting = new ArrayList<>();
    private final float[] left = new float[CHUNK];
    private final float[] right = new float[CHUNK];

    private double phraseAt;
    private double phraseEnds;
    private double mood = -1;
    private long played;

    Band(Random random) {
      this.random = random;
      this.composer = new Composer(random);
    }

    /** The next {@link #CHUNK} samples, faded from {@code from} to {@code to}. */
    void play(double tension, double from, double to, byte[] samples) {
      double now = played / (double) RATE;
      if (now >= phraseEnds) {
        // The mood changes over a few phrases, never from one note to the next.
        mood = mood < 0 ? tension : mood + 0.45 * (tension - mood);
        Composer.Phrase phrase = composer.next(mood);
        phraseAt = phraseEnds; // not now, which is a little later: the beat goes on
        phraseEnds += phrase.seconds();
        waiting.addAll(phrase.notes());
      }
      java.util.Arrays.fill(left, 0);
      java.util.Arrays.fill(right, 0);
      for (Pluck string : strings) string.add(left, right, 0, CHUNK);
      strings.removeIf(Pluck::isOver);
      double end = (played + CHUNK) / (double) RATE;
      for (var each = waiting.iterator(); each.hasNext(); ) {
        Composer.Note note = each.next();
        double at = phraseAt + note.at();
        if (at >= end) continue;
        each.remove();
        Pluck string = new Pluck(note.frequency(), note.strength(), note.pan(), RATE, random);
        int start = Math.max(0, (int) Math.round(at * RATE - played));
        string.add(left, right, Math.min(start, CHUNK - 1), CHUNK);
        strings.add(string);
      }
      room.add(left, right, CHUNK);
      for (int i = 0; i < CHUNK; i++) {
        double gain = from + (to - from) * i / CHUNK;
        double time = (played + i) % RATE / (double) RATE;
        double hum = HUM * Math.sin(2 * Math.PI * HUM_HZ * time);
        put(samples, 4 * i, (LOUDNESS * left[i] + hum) * gain);
        put(samples, 4 * i + 2, (LOUDNESS * right[i] + hum) * gain);
      }
      played += CHUNK;
    }

    private static void put(byte[] samples, int at, double value) {
      int sample = (int) Math.round(Short.MAX_VALUE * Math.tanh(value));
      samples[at] = (byte) sample;
      samples[at + 1] = (byte) (sample >> 8);
    }
  }

  @Override
  public void close() {
    setOn(false);
  }
}
