package featurecat.lizzie.music;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.boss.Boss;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class PhrasesTest {
  /** A stone's click has 0.4. */
  private static final double LOUDEST = 0.35;

  @Test
  void everyPhraseIsQuietAndBeginsAndEndsInSilence() {
    for (String name : Phrases.names()) {
      float[] samples = Phrases.of(name, Phrases.RATE);
      double most = 0;
      for (float s : samples) {
        assertTrue(Float.isFinite(s), name);
        most = Math.max(most, Math.abs(s));
      }
      assertTrue(most > 0.1 && most < LOUDEST, name + " peaks at " + most);
      assertEquals(0, samples[0], 1e-6, name);
      assertEquals(0, samples[samples.length - 1], 1e-6, name);
      assertTrue(loudness(samples, samples.length - 200, 200) < 0.002, name + " is cut off");
      assertTrue(samples.length < 5 * Phrases.RATE, name + " is too long");
    }
  }

  @Test
  void everyBossHasOne() {
    for (Boss boss : Boss.values()) assertNotNull(Phrases.of(boss.id(), Phrases.RATE), boss.id());
  }

  @Test
  void itIsTheSameEveryTimeAndAtEveryRate() {
    float[] once = Phrases.of("won", Phrases.RATE);
    assertArrayEquals(once, Phrases.of("won", Phrases.RATE));
    float[] twice = Phrases.of("won", 2 * Phrases.RATE);
    assertEquals(2 * once.length, twice.length, 2);
  }

  @Test
  void aNoteOfAPhraseStandsAlone() {
    float[] all = Phrases.of("dragon", Phrases.RATE);
    float[] third = Phrases.of("dragon.3", Phrases.RATE);
    assertTrue(third.length < all.length);
    assertTrue(loudness(third, 0, 400) > 0.02, "it begins at once");
    assertNull(Phrases.of("dragon.4", Phrases.RATE));
    assertNull(Phrases.of("dragon.", Phrases.RATE));
    assertNull(Phrases.of("wind", Phrases.RATE));
  }

  @Test
  void aGoodMoveRisesAndALostFightFalls() {
    double octave = Composer.HOME * 2;
    float[] good = Phrases.of("good", Phrases.RATE);
    assertTrue(tone(good, 0, octave * Math.pow(2, 7 / 12.0)) > tone(good, 0, 2 * octave));
    float[] lost = Phrases.of("lost", Phrases.RATE);
    int end = (int) (1.3 * Phrases.RATE);
    assertTrue(tone(lost, end, octave * Math.pow(2, -5 / 12.0)) > tone(lost, end, octave));
  }

  private static double loudness(float[] samples, int from, int count) {
    double sum = 0;
    for (float s : Arrays.copyOfRange(samples, from, from + count)) sum += s * s;
    return Math.sqrt(sum / count);
  }

  /** How much of a tone sounds in the tenth of a second after {@code from}. */
  private static double tone(float[] samples, int from, double frequency) {
    double x = 0;
    double y = 0;
    for (int i = 0; i < Phrases.RATE / 10; i++) {
      double angle = 2 * Math.PI * frequency * i / Phrases.RATE;
      x += samples[from + i] * Math.cos(angle);
      y += samples[from + i] * Math.sin(angle);
    }
    return Math.hypot(x, y);
  }
}
