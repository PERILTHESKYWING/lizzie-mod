package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.progress.League;
import featurecat.lizzie.progress.Seal;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

class ProgressPinsTest {
  private static final int SIZE = 80;

  /** What a pin leaves on white paper. */
  private record Look(int inked, int coloured, long picture) {
    static Look of(Consumer<Graphics2D> pin) {
      BufferedImage im = new BufferedImage(SIZE + 20, SIZE + 20, BufferedImage.TYPE_INT_RGB);
      Graphics2D g = im.createGraphics();
      g.setColor(Color.WHITE);
      g.fillRect(0, 0, im.getWidth(), im.getHeight());
      pin.accept(g);
      g.dispose();
      int inked = 0;
      int coloured = 0;
      long picture = 7;
      for (int y = 0; y < im.getHeight(); y++) {
        for (int x = 0; x < im.getWidth(); x++) {
          Color c = new Color(im.getRGB(x, y));
          int most = Math.max(c.getRed(), Math.max(c.getGreen(), c.getBlue()));
          int least = Math.min(c.getRed(), Math.min(c.getGreen(), c.getBlue()));
          if (least < 250) inked++;
          if (most - least > 70) coloured++;
          picture = picture * 31 + im.getRGB(x, y);
        }
      }
      return new Look(inked, coloured, picture);
    }
  }

  @Test
  void everyBadgeHasAPictureOfItsOwnThatIsPaleUntilItIsEarned() {
    Set<Long> pictures = new HashSet<>();
    for (Seal s : Seal.values()) {
      Look earned = Look.of(g -> ProgressPins.badge(g, s, true, 10, 10, SIZE));
      Look pale = Look.of(g -> ProgressPins.badge(g, s, false, 10, 10, SIZE));
      assertTrue(earned.inked > SIZE * SIZE / 2, s + " fills its place");
      assertTrue(earned.coloured > 250, s + " has colours: " + earned.coloured);
      assertTrue(pale.inked > SIZE * SIZE / 3, s + " can be seen before it is earned");
      assertEquals(0, pale.coloured, s + " shows its colours only when it is earned");
      pictures.add(earned.picture);
    }
    assertEquals(Seal.values().length, pictures.size());
  }

  /** A plain disc is nothing to wish for: the picture must be seen before the badge is earned. */
  @Test
  void aBadgeToComeStillShowsItsPicture() {
    for (Seal s : Seal.values()) {
      BufferedImage im = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
      Graphics2D g = im.createGraphics();
      ProgressPins.badge(g, s, false, 0, 0, SIZE);
      g.dispose();
      int[] greens = new int[SIZE * SIZE / 4];
      for (int i = 0; i < greens.length; i++) {
        greens[i] = im.getRGB(SIZE / 4 + i % (SIZE / 2), SIZE / 4 + i / (SIZE / 2)) >> 8 & 255;
      }
      java.util.Arrays.sort(greens);
      int spread = greens[greens.length * 95 / 100] - greens[greens.length * 5 / 100];
      assertTrue(spread >= 30, s + " is a plain disc: " + spread);
    }
  }

  @Test
  void everyLeagueHasACrestOfItsOwn() {
    Set<Long> pictures = new HashSet<>();
    for (League l : League.values()) {
      Look crest = Look.of(g -> ProgressPins.crest(g, l, true, 10, 10, SIZE));
      assertTrue(crest.coloured > 250, l + " has colours: " + crest.coloured);
      assertEquals(
          0, Look.of(g -> ProgressPins.crest(g, l, false, 10, 10, SIZE)).coloured, l.name());
      pictures.add(crest.picture);
    }
    assertEquals(League.values().length, pictures.size());
  }

  @Test
  void everyMonthHasThePaintingOfItsSeason() {
    Set<String> seasons = new HashSet<>();
    for (int month = 1; month <= 12; month++) {
      String season = ProgressMonthPage.season(month);
      assertNotNull(getClass().getResource("/assets/progress/" + season + ".jpg"), season);
      seasons.add(season);
    }
    assertEquals(4, seasons.size());
    assertEquals("winter", ProgressMonthPage.season(12));
    assertEquals("spring", ProgressMonthPage.season(4));
  }
}
