package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.house.House;
import featurecat.lizzie.house.Houses;
import featurecat.lizzie.house.Sorting;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

class ProgressHousesPageTest {
  private static final int WIDTH = 924;

  private final List<String> asked = new ArrayList<>();
  private final ProgressSeen seen = ProgressSeen.nowhere();
  private final ProgressPage.Host host =
      new ProgressPage.Host() {
        private final ProgressTexts texts =
            new ProgressTexts(ResourceBundle.getBundle("l10n.DisplayStrings", Locale.US));

        @Override
        public ProgressTexts texts() {
          return texts;
        }

        @Override
        public void openGame(int gameId) {}

        @Override
        public void moves(int gameId, Consumer<featurecat.lizzie.rating.KifuGame> then) {}

        @Override
        public void knock() {}

        @Override
        public ProgressSeen seen() {
          return seen;
        }

        @Override
        public void train() {}

        @Override
        public void player(String id) {
          asked.add(id);
        }

        @Override
        public void addPlayers() {}
      };

  private static void onEvents(Runnable work) throws Exception {
    SwingUtilities.invokeAndWait(work);
  }

  private final java.util.Set<String> strangers = new java.util.HashSet<>();

  private ProgressHousesPage page(Houses houses) {
    ProgressHousesPage page =
        new ProgressHousesPage(
            host,
            new ProgressHousesPage.Desk() {
              @Override
              public boolean knows(String id) {
                return !strangers.contains(id);
              }

              @Override
              public void join(House house) {
                asked.add(house.name());
              }

              @Override
              public void found() {
                asked.add("found");
              }
            }) {
          @Override
          public boolean isShowing() {
            return true;
          }
        };
    page.setSize(WIDTH, 800);
    page.houses(houses);
    page.motion.stop();
    page.moved = 1;
    page.setSize(WIDTH, page.heightFor(WIDTH));
    return page;
  }

  /** What a page says; it draws itself for that, so its places can be clicked on afterwards. */
  private static List<TextProbe.Text> texts(ProgressPage page) {
    TextProbe probe = new TextProbe();
    page.paint(probe);
    return probe.texts;
  }

  private static String said(ProgressPage page) {
    return String.join(" ", texts(page).stream().map(TextProbe.Text::words).toList());
  }

  private static void press(ProgressPage page, String words) {
    for (TextProbe.Text t : texts(page)) {
      if (!t.words().equals(words)) continue;
      Rectangle2D at = t.area();
      page.click(new Point((int) at.getCenterX(), (int) at.getCenterY()), 1);
      return;
    }
    throw new AssertionError(words + " is not on the page");
  }

  @Test
  void theFirstVisitKeepsTheHouseToItselfUntilItIsFound() throws Exception {
    onEvents(
        () -> {
          ProgressHousesPage page = page(SampleHouses.of("me", -1.5, 0.2, 0.3, List.of()));
          page.moved = 0.4;
          String before = said(page);
          assertFalse(before.contains("House of Fire"), before);
          assertTrue(before.contains(" games"), before);
          assertNull(page.known(), "nor does the list at the left say it");
          page.moved = 1;
          assertEquals(House.FIRE, page.known());
          assertTrue(said(page).contains("House of Fire"));

          page.leave();
          assertEquals(List.of("found"), asked);
          page.enter();
          page.motion.stop();
          page.moved = 0.4;
          assertTrue(said(page).contains("House of Fire"), "it is no secret the second time");
        });
  }

  @Test
  void aHouseThatComesWhileThePageIsOpenIsFoundThere() throws Exception {
    onEvents(
        () -> {
          ProgressHousesPage page = page(new Houses("me", 7, List.of()));
          page.houses(SampleHouses.of("me", -1.5, 0.2, 0.3, List.of()));
          page.motion.stop();
          page.moved = 0.4;
          assertNull(page.known());
          assertTrue(said(page).contains("Finding your house"));
        });
  }

  @Test
  void whatSomebodyElseSawHereIsNotKnownToThePlayer() throws Exception {
    onEvents(
        () -> {
          page(SampleHouses.of("other", -1.5, 0.2, 0.3, List.of())).leave();
          ProgressHousesPage page = page(SampleHouses.of("me", 1.5, 0.2, 0.3, List.of()));
          page.moved = 0.4;
          assertNull(page.known());
          page.leave();
          page.enter();
          page.motion.stop();
          assertEquals(House.WIND, page.known());
        });
  }

  @Test
  void itSaysWhyThisIsTheHouse() throws Exception {
    onEvents(
        () -> {
          String far = said(page(SampleHouses.of("me", 1.7, 0.1, 0.3, List.of())));
          assertTrue(far.contains("further from the last stones than 19 of 20"), far);
          assertTrue(far.contains("as high as most players"), far);
          String low = said(page(SampleHouses.of("me", -0.1, -1, 0.3, List.of())));
          assertTrue(low.contains("lower than 17 of 20"), low);
          assertTrue(low.contains("as far from the last stones as most players"), low);
        });
  }

  @Test
  void nobodyWithoutAPageCanBePressed() throws Exception {
    onEvents(
        () -> {
          Houses all = SampleHouses.of("me", -0.6, 0.5, 0.3, List.of());
          ProgressHousesPage page = page(all);
          said(page);
          String far = all.of(House.WIND).get(0).id();
          strangers.add(far);
          page.click(page.map().place(far), 1);
          assertEquals(List.of(), asked);
        });
  }

  @Test
  void namesStandInTheQuarterOfTheirDotAndTheOwnStoneOnNoCrest() throws Exception {
    onEvents(
        () -> {
          Houses all = SampleHouses.of("me", 0, 4, 0.3, List.of());
          HouseMap map = new HouseMap(host.texts(), all);
          TextProbe probe = new TextProbe();
          int size = 476;
          Sorting.Stand far = new Sorting.Stand(4, 4, 200);
          map.paint(probe, 0, 0, size, null, null, far, false);
          int named = 0;
          for (TextProbe.Text t : probe.texts) {
            Point dot = map.place(t.words());
            if (dot == null) continue;
            named++;
            Rectangle2D at = t.area();
            assertEquals(dot.x > size / 2, at.getMinX() > size / 2.0, t.words());
            assertEquals(dot.x < size / 2, at.getMaxX() < size / 2.0, t.words());
            assertEquals(dot.y > size / 2, at.getCenterY() > size / 2.0, t.words());
          }
          assertTrue(named > 5, named + " names");
        });
  }

  @Test
  void whoFitsTwoHousesChoosesAndWhoFitsOneDoesNot() throws Exception {
    onEvents(
        () -> {
          Houses between = SampleHouses.of("me", -0.6, 0.5, 0.3, List.of());
          ProgressHousesPage page = page(between);
          press(page, "Join the House of Forest");
          assertEquals(List.of("FOREST"), asked);
          page.houses(between.with(House.FOREST));
          assertTrue(said(page).contains("Join the House of Fire"), "and may go back");

          assertFalse(
              said(page(SampleHouses.of("me", -1.6, 0.2, 0.3, List.of()))).contains("Join"));
        });
  }

  @Test
  void whoeverHasNoHouseIsToldWhatIsMissing() throws Exception {
    onEvents(
        () -> {
          String few = said(page(new Houses("me", 7, List.of())));
          assertTrue(few.contains("No house yet"), few);
          assertTrue(few.contains("20") && few.contains("7"), few);
          assertTrue(said(page(new Houses("me", 40, List.of()))).contains("Grade a few"));
          assertTrue(said(page(new Houses("", 0, List.of()))).contains("Pick your name"));
        });
  }

  @Test
  void everybodyStandsInTheQuarterOfTheirHouseAndLeadsToTheirPage() throws Exception {
    onEvents(
        () -> {
          Houses all = SampleHouses.of("me", -0.6, 0.5, 0.3, List.of());
          ProgressHousesPage page = page(all);
          said(page);
          Point fire = corner(page, all, House.FIRE);
          Point wind = corner(page, all, House.WIND);
          Point forest = corner(page, all, House.FOREST);
          Point mountain = corner(page, all, House.MOUNTAIN);
          assertTrue(wind.x < fire.x && wind.y < fire.y, "opposites lie across from one another");
          assertTrue(forest.x > mountain.x && forest.y < mountain.y);

          Houses.Member far = all.of(House.WIND).get(0);
          page.click(page.map().place(far.id()), 1);
          assertEquals(List.of(far.id()), asked);
        });
  }

  /** The middle of where the members of a house stand. */
  private static Point corner(ProgressHousesPage page, Houses all, House house) {
    int x = 0;
    int y = 0;
    List<Houses.Member> members = all.of(house);
    for (Houses.Member m : members) {
      Point at = page.map().place(m.id());
      x += at.x;
      y += at.y;
    }
    return new Point(x / members.size(), y / members.size());
  }

  @Test
  void aHouseThatIsPressedStandsOutUntilItIsPressedAgain() throws Exception {
    onEvents(
        () -> {
          ProgressHousesPage page = page(SampleHouses.of("me", -0.6, 0.5, 0.3, List.of()));
          press(page, "Mountain");
          assertEquals(House.MOUNTAIN, page.chosen());
          press(page, "Mountain");
          assertNull(page.chosen());
        });
  }

  @Test
  void theColourOfAHouseIsTheClothOfItsCrest() {
    for (House house : House.values()) {
      BufferedImage im = new BufferedImage(80, 92, BufferedImage.TYPE_INT_ARGB);
      Graphics2D g = im.createGraphics();
      HouseCrest.paint(g, house, 0, 0, 80);
      g.dispose();
      assertEquals(0, im.getRGB(1, 90) >>> 24, "nothing is painted beside the shield");
      int[] like = new int[House.values().length];
      for (int y = 0; y < 92; y++) {
        for (int x = 0; x < 80; x++) {
          Color c = new Color(im.getRGB(x, y), true);
          // the gold and the white of the thread are the same on all of them
          if (c.getAlpha() == 255 && c.getRed() < 190 && !isGold(c)) like[nearest(c).ordinal()]++;
        }
      }
      for (House other : House.values()) {
        if (other != house)
          assertTrue(
              like[house.ordinal()] > 2 * like[other.ordinal()],
              house + " " + java.util.Arrays.toString(like));
      }
    }
  }

  private static boolean isGold(Color c) {
    float hue = Color.RGBtoHSB(c.getRed(), c.getGreen(), c.getBlue(), null)[0];
    return hue > 0.05 && hue < 0.2;
  }

  private static House nearest(Color c) {
    House nearest = null;
    double least = Double.MAX_VALUE;
    for (House h : House.values()) {
      float[] its = hue(HouseCrest.colour(h));
      float[] own = hue(c);
      double away = Math.hypot(its[0] - own[0], its[1] - own[1]);
      if (away < least) {
        least = away;
        nearest = h;
      }
    }
    return nearest;
  }

  /** A colour's direction and strength as a point. */
  private static float[] hue(Color c) {
    float[] hsb = Color.RGBtoHSB(c.getRed(), c.getGreen(), c.getBlue(), null);
    double turn = 2 * Math.PI * hsb[0];
    return new float[] {(float) (hsb[1] * Math.cos(turn)), (float) (hsb[1] * Math.sin(turn))};
  }
}
