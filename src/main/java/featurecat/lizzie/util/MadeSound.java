package featurecat.lizzie.util;

import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import javax.sound.sampled.AudioFormat;

/**
 * Sounds the app makes itself, played on the line of the stones. Each is made once, on a thread of
 * its own, and stays in memory.
 */
public final class MadeSound {
  @FunctionalInterface
  public interface Maker {
    /** One channel of samples from -1 to 1 for so many samples a second, or null for no sound. */
    float[] samples(int rate);
  }

  private static final ThreadPoolExecutor MAKERS =
      new ThreadPoolExecutor(
          0,
          1,
          20,
          TimeUnit.SECONDS,
          new LinkedBlockingQueue<>(),
          task -> {
            Thread thread = new Thread(task, "made-sound");
            thread.setDaemon(true);
            return thread;
          });

  private MadeSound() {}

  /** Plays the sound of this name, which {@code maker} makes the first time; returns at once. */
  public static void play(String name, Maker maker) {
    MAKERS.execute(
        () -> {
          SoundMixer mixer = SoundMixer.shared();
          if (make(mixer, name, maker)) mixer.play(SoundMixer.MADE, SoundMixer.MADE + name);
        });
  }

  /** Whether there is such a sound; it is the mixer's from here on. */
  static boolean make(SoundMixer mixer, String name, Maker maker) {
    String kept = SoundMixer.MADE + name;
    if (mixer.has(kept)) return true;
    try {
      // The line is open in the format of the stones, and one format is all it can play.
      SoundMixer.Pcm stone = SoundPlayer.decode(StoneSound.path(0));
      if (stone == null) return false;
      float[] samples = maker.samples(Math.round(stone.format().getSampleRate()));
      if (samples == null) return false;
      mixer.keep(kept, pcm(samples, stone.format()));
      return true;
    } catch (Exception e) {
      SoundPlayer.reportFailure(e);
      return false;
    }
  }

  private static SoundMixer.Pcm pcm(float[] samples, AudioFormat format) {
    int channels = format.getChannels();
    short[] all = new short[samples.length * channels];
    for (int i = 0; i < all.length; i++) {
      double value = Math.max(-1, Math.min(1, samples[i / channels]));
      all[i] = (short) Math.round(value * Short.MAX_VALUE);
    }
    return new SoundMixer.Pcm(format, all);
  }
}
