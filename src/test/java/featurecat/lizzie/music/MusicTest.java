package featurecat.lizzie.music;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.util.Random;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class MusicTest {
  /** A speaker that takes everything at once and keeps it. */
  private static final class Recorder implements Music.Speaker {
    private final ByteArrayOutputStream heard = new ByteArrayOutputStream();
    private volatile Runnable atSecond = () -> {};

    @Override
    public synchronized void write(byte[] samples) {
      heard.writeBytes(samples);
      if (heard.size() == Music.RATE * 4) atSecond.run();
    }

    @Override
    public void close() {}

    /** The left channel. */
    synchronized short[] samples() {
      byte[] bytes = heard.toByteArray();
      short[] samples = new short[bytes.length / 4];
      for (int i = 0; i < samples.length; i++) {
        samples[i] = (short) (bytes[4 * i] & 0xff | bytes[4 * i + 1] << 8);
      }
      return samples;
    }
  }

  @Test
  void itFadesOutAndClosesTheLineWhenNobodyListens() throws Exception {
    BlockingQueue<Recorder> closed = new LinkedBlockingQueue<>();
    AtomicBoolean inFront = new AtomicBoolean(true);
    Music music =
        new Music(
            format ->
                new Music.Speaker() {
                  private final Recorder recorder = new Recorder();

                  {
                    recorder.atSecond = () -> inFront.set(false);
                  }

                  @Override
                  public void write(byte[] samples) {
                    recorder.write(samples);
                  }

                  @Override
                  public void close() {
                    closed.add(recorder);
                  }
                },
            inFront::get,
            new Random(3),
            60_000);
    music.setOn(true);
    Recorder recorder = closed.poll(20, TimeUnit.SECONDS);
    music.close();
    assertFalse(music.isOn());
    short[] samples = recorder.samples();
    assertTrue(samples.length < 2.2 * Music.RATE, "it stops soon after");
    int loudest = 0;
    for (short sample : samples) loudest = Math.max(loudest, Math.abs(sample));
    assertTrue(loudest > 300, "something was heard");
    assertTrue(Math.abs(samples[0]) < 20, "it starts from silence");
    for (int i = samples.length - 20; i < samples.length; i++) {
      assertTrue(Math.abs(samples[i]) < loudest / 20, "and ends in it");
    }
  }

  @Test
  void aMissingSoundDeviceIsAskedForAgainOnlyAfterAWhile() throws Exception {
    BlockingQueue<Integer> opened = new LinkedBlockingQueue<>();
    AtomicInteger tries = new AtomicInteger();
    Music.Speakers none =
        format -> {
          opened.add(tries.incrementAndGet());
          throw new IllegalArgumentException("no device");
        };
    Music patient = new Music(none, () -> true, new Random(3), 60_000);
    patient.setOn(true);
    assertEquals(1, opened.poll(10, TimeUnit.SECONDS));
    // Every refresh of the window turns it on.
    for (int i = 0; i < 20; i++) patient.setOn(true);
    assertTrue(patient.isOn());
    assertNull(opened.poll(100, TimeUnit.MILLISECONDS), "not at every refresh");
    patient.close();
    Music quick = new Music(none, () -> true, new Random(3), 1);
    quick.setOn(true);
    assertEquals(2, opened.poll(10, TimeUnit.SECONDS));
    assertEquals(3, opened.poll(10, TimeUnit.SECONDS), "it comes back with the device");
    quick.close();
  }

  @Test
  void theMusicHasNoSilentGaps() {
    for (double tension : new double[] {0, 0.2, 0.5, 1}) {
      double gap = longestSilence(new Music.Band(new Random(1)), tension, 40);
      assertTrue(gap < 1, "at " + tension + " it is silent for " + gap + " s");
    }
  }

  /** The longest time without a note to be heard (under -46 dBFS, the hum left out), in seconds. */
  private static double longestSilence(Music.Band band, double tension, int seconds) {
    byte[] chunk = new byte[4 * Music.CHUNK];
    double longest = 0;
    double silent = 0;
    for (int i = 0; i < seconds * Music.RATE / Music.CHUNK; i++) {
      band.play(tension, 1, 1, chunk);
      double sum = 0;
      for (int k = 0; k < Music.CHUNK; k++) {
        double value = (short) (chunk[4 * k] & 0xff | chunk[4 * k + 1] << 8) - hum(i, k);
        sum += value * value;
      }
      boolean heard = Math.sqrt(sum / Music.CHUNK) > 0.005 * Short.MAX_VALUE;
      silent = heard ? 0 : silent + Music.CHUNK / (double) Music.RATE;
      longest = Math.max(longest, silent);
    }
    return longest;
  }

  private static double hum(int chunk, int sample) {
    double time = ((long) chunk * Music.CHUNK + sample) % Music.RATE / (double) Music.RATE;
    return Music.HUM * Short.MAX_VALUE * Math.sin(2 * Math.PI * Music.HUM_HZ * time);
  }

  @Test
  void theHumThatKeepsTheSpeakersAwakeIsUnderTheMusic() {
    Music.Band band = new Music.Band(new Random(7));
    byte[] chunk = new byte[4 * Music.CHUNK];
    double both = 0;
    int chunks = 10 * Music.RATE / Music.CHUNK;
    for (int i = 0; i < chunks; i++) {
      band.play(0, 1, 1, chunk);
      for (int k = 0; k < Music.CHUNK; k++) {
        both += (short) (chunk[4 * k] & 0xff | chunk[4 * k + 1] << 8) * hum(i, k);
      }
    }
    double hum = Music.HUM * Short.MAX_VALUE;
    assertEquals(1, both / (chunks * (double) Music.CHUNK) / (hum * hum / 2), 0.05);
  }

  @Test
  void aQuestionIsAnsweredAndComesHome() {
    Composer composer = new Composer(new Random(4));
    for (int i = 0; i < 20; i++) {
      Composer.Phrase question = composer.next(0.2);
      Composer.Phrase answer = composer.next(0.2);
      assertEquals(question.seconds(), answer.seconds(), 1e-9, "both are as long");
      assertEquals(0, tone(lastOfTheMelody(answer)), "it comes home");
      assertEquals(7, tone(lastOfTheMelody(question)), "it stays open, on the fifth");
    }
  }

  /** Semitones above home, whatever the octave. */
  private static long tone(double frequency) {
    double semitones = 12 * Math.log(frequency / Composer.HOME) / Math.log(2);
    return Math.floorMod(Math.round(semitones), 12L);
  }

  /** The melody is written before the low strings and ends on its latest note. */
  private static double lastOfTheMelody(Composer.Phrase phrase) {
    Composer.Note last = phrase.notes().get(0);
    for (Composer.Note note : phrase.notes()) {
      if (note.at() < last.at()) break;
      last = note;
    }
    return last.frequency();
  }

  @Test
  void aStringSoundsAtItsPitchAndDiesAway() {
    for (double pitch : new double[] {Composer.HOME / 2, 220, 659.255}) {
      Pluck string = new Pluck(pitch, 0.6, 0, Music.RATE, new Random(5));
      int size = Music.RATE;
      float[] left = new float[size];
      string.add(left, new float[size], 0, size);
      double there = strength(left, pitch);
      double cents = 25;
      assertTrue(there > strength(left, pitch * Math.pow(2, cents / 1200)), pitch + " is not flat");
      assertTrue(there > strength(left, pitch * Math.pow(2, -cents / 1200)), pitch + " nor sharp");
      double early = loudness(left, 0, size / 4);
      for (int i = 0; i < 9; i++) string.add(new float[size], new float[size], 0, size);
      assertTrue(string.isOver());
      assertTrue(loudness(left, 3 * size / 4, size / 4) < early);
    }
  }

  /** How much of a frequency there is (Goertzel). */
  private static double strength(float[] samples, double frequency) {
    double w = 2 * Math.PI * frequency / Music.RATE;
    double a = 0;
    double b = 0;
    for (int i = 0; i < samples.length; i++) {
      double window = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / samples.length);
      a += samples[i] * window * Math.cos(w * i);
      b += samples[i] * window * Math.sin(w * i);
    }
    return Math.hypot(a, b);
  }

  private static double loudness(float[] samples, int from, int count) {
    double sum = 0;
    for (int i = from; i < from + count; i++) sum += samples[i] * samples[i];
    return Math.sqrt(sum / count);
  }

  @Test
  void aTenseGameIsPlayedQuickerAndDarker() {
    Composer calm = new Composer(new Random(1));
    Composer tense = new Composer(new Random(1));
    double calmNotes = 0;
    double calmSeconds = 0;
    double tenseNotes = 0;
    double tenseSeconds = 0;
    for (int i = 0; i < 40; i++) {
      Composer.Phrase a = calm.next(0);
      Composer.Phrase b = tense.next(1);
      calmNotes += a.notes().size();
      calmSeconds += a.seconds();
      tenseNotes += b.notes().size();
      tenseSeconds += b.seconds();
      for (Composer.Note note : b.notes()) {
        assertTrue(note.at() < b.seconds());
        assertTrue(note.frequency() > 60 && note.frequency() < 1200, "in reach of the strings");
      }
    }
    assertTrue(tenseNotes / tenseSeconds > 2 * calmNotes / calmSeconds);
    assertEquals(4, Composer.scale(0)[2], "calm has the major third");
    assertEquals(1, Composer.scale(1)[1], "tense the small second");
  }

  @Test
  void aCloseGameWithMuchAtStakeIsTense() {
    double quiet = Tension.of(0.5, 0, 0, 5);
    double middle = Tension.of(0.5, 0, 0, 100);
    double crisis = Tension.of(0.5, 12, 0, 100);
    assertTrue(quiet < 0.1 && quiet < middle && middle < crisis);
    assertTrue(crisis > 0.8);
    assertTrue(Tension.of(0.99, 12, 0, 200) < 0.2, "a decided game is calm again");
    assertTrue(Tension.of(0.9, 0, 0.6, 200) > 0.4, "but not right after it turned");
    assertEquals(1, Tension.of(0.5, 40, 1, 300));
  }
}
