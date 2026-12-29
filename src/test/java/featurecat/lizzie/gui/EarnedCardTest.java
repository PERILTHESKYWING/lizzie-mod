package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.progress.Feat;
import featurecat.lizzie.progress.Ledger;
import featurecat.lizzie.progress.Title;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntConsumer;
import javax.swing.JLayeredPane;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

class EarnedCardTest {
  private static final LocalDate DAY = LocalDate.of(2026, 12, 25);

  private final JLayeredPane window = new JLayeredPane();
  private final List<ProgressNav.Place> opened = new ArrayList<>();
  private long now;
  private final StudyMotion motion = new StudyMotion(() -> now);
  private final EarnedCard card =
      new EarnedCard(
          new ProgressTexts(ResourceBundle.getBundle("l10n.DisplayStrings", Locale.US)),
          () -> window,
          motion,
          opened::add);

  private static Ledger.News feat(Feat feat, int step) {
    return new Ledger.News(feat, step, 500 * (step + 1), DAY, null);
  }

  private static Ledger.News title(Title title) {
    return new Ledger.News(null, 0, 0, null, title);
  }

  private static void onEvents(Runnable work) throws Exception {
    SwingUtilities.invokeAndWait(work);
  }

  private void after(int millis) {
    now += millis;
    motion.tick();
  }

  private BufferedImage painted() {
    BufferedImage im =
        new BufferedImage(EarnedCard.WIDTH, EarnedCard.HEIGHT, BufferedImage.TYPE_INT_RGB);
    card.paint(im.createGraphics());
    return im;
  }

  @Test
  void comesUpInTheCornerTurnsTheBadgeOverAndLeaves() throws Exception {
    onEvents(
        () -> {
          window.setSize(1000, 700);
          card.show(List.of(feat(Feat.PUZZLES, 1)));
          assertEquals(700, card.getY(), "it starts below the window");
          after(1300);
          assertTrue(card.getY() + card.getHeight() < 700 && card.getX() > 600);
          BufferedImage still = painted();
          after(1000);
          assertEquals(0, differs(still, painted()), "then it is still");
          after(5000);
          assertNull(card.news());
          assertFalse(card.isVisible());
          assertEquals(0, window.getComponentCount());
        });
  }

  @Test
  void aNewBadgeIsPaleUntilItIsTurnedOver() throws Exception {
    onEvents(
        () -> {
          window.setSize(1000, 700);
          card.show(List.of(feat(Feat.WINS, 0)));
          after(300);
          BufferedImage pale = painted();
          after(1000);
          assertNotEquals(0, differs(pale, painted()));
        });
  }

  @Test
  void manyAtOnceShowTheGreatestAndTheTitleLast() throws Exception {
    onEvents(
        () -> {
          window.setSize(1000, 700);
          card.show(
              List.of(
                  title(Title.RABBIT),
                  feat(Feat.PUZZLES, 0),
                  feat(Feat.READ, 3),
                  feat(Feat.JUDGE, 1)));
          List<Object> shown = new ArrayList<>();
          for (int i = 0; i < 3; i++) {
            shown.add(card.news().feat() == null ? card.news().title() : card.news().feat());
            after(6000);
          }
          assertEquals(List.of(Feat.JUDGE, Feat.READ, Title.RABBIT), shown);
          assertNull(card.news());
        });
  }

  @Test
  void aClickOpensThePageItIsOn() throws Exception {
    onEvents(
        () -> {
          window.setSize(1000, 700);
          card.show(List.of(feat(Feat.PUZZLES, 0)));
          press();
          card.show(List.of(title(Title.PIG)));
          press();
        });
    assertEquals(List.of(ProgressNav.Place.FEATS, ProgressNav.Place.TITLES), opened);
    assertFalse(card.isVisible());
  }

  @Test
  void aCardWhoseWindowClosedUnderTheMouseDoesNotHoldUpTheNextOnes() throws Exception {
    onEvents(
        () -> {
          window.setSize(1000, 700);
          card.show(List.of(feat(Feat.PUZZLES, 0)));
          MouseEvent e = new MouseEvent(card, MouseEvent.MOUSE_ENTERED, 0, 0, 5, 5, 0, false);
          for (var l : card.getMouseListeners()) l.mouseEntered(e);
          after(4900);
          assertFalse(motion.isRunning(), "it stays while the mouse is on it");
          // the window closes: nobody tells the card that the mouse is gone
          card.show(List.of(title(Title.PIG)));
          assertEquals(Title.PIG, card.news().title());
          after(4900);
          assertTrue(motion.isRunning(), "the mouse is not on this one");
          after(400);
          assertNull(card.news());
        });
  }

  private void press() {
    MouseEvent e = new MouseEvent(card, MouseEvent.MOUSE_PRESSED, 0, 0, 5, 5, 1, false);
    for (var l : card.getMouseListeners()) l.mousePressed(e);
  }

  @Test
  void answersOnTheWayAreLookedAtOnce() {
    List<Runnable> waiting = new ArrayList<>();
    AtomicInteger looks = new AtomicInteger();
    List<Integer> told = new ArrayList<>();
    IntConsumer note = told::add;
    Earnings earnings =
        new Earnings(
            () -> {
              if (looks.incrementAndGet() == 2) throw new IllegalStateException("a broken file");
              return List.of(feat(Feat.PUZZLES, 0));
            },
            waiting::add,
            Runnable::run,
            news -> note.accept(news.size()));
    earnings.trained();
    earnings.trained();
    assertEquals(1, waiting.size());
    waiting.remove(0).run();
    earnings.trained();
    waiting.remove(0).run(); // fails, and is only logged
    earnings.trained();
    waiting.remove(0).run();
    assertEquals(3, looks.get());
    assertEquals(List.of(1, 1), told);
  }

  private static int differs(BufferedImage a, BufferedImage b) {
    int n = 0;
    for (int y = 0; y < a.getHeight(); y++) {
      for (int x = 0; x < a.getWidth(); x++) if (a.getRGB(x, y) != b.getRGB(x, y)) n++;
    }
    return n;
  }
}
