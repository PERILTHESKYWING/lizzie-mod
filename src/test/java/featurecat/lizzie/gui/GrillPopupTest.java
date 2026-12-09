package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.gui.ClawdMotion.Act;
import featurecat.lizzie.gui.ClawdMotion.Mood;
import featurecat.lizzie.training.GrillVerdict;
import java.awt.Rectangle;
import java.awt.Shape;
import java.util.List;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

class GrillPopupTest {
  private final long[] now = {50_000};

  private static GrillPopup.Content content(String line, boolean clawd) {
    return new GrillPopup.Content(
        line,
        GrillQuips.Tone.RIGHT,
        GrillMeStyle.PERFECT,
        GrillVerdict.PERFECT,
        false,
        Act.STAR,
        Mood.IDLE,
        clawd);
  }

  @Test
  void longerLinesRestLongerUpToACap() {
    long shortRest = GrillPopup.Timeline.rest("Nice!");
    long longRest = GrillPopup.Timeline.rest("Better than the game. Barely. Look once more!");
    assertEquals(GrillPopup.Timeline.MIN_REST, shortRest);
    assertTrue(longRest > shortRest);
    assertEquals(GrillPopup.Timeline.MAX_REST, GrillPopup.Timeline.rest("x".repeat(500)));
  }

  @Test
  void itRisesInRestsAndFadesOut() {
    String line = "Clean. Calm. Perfect.";
    long total = GrillPopup.Timeline.total(line);
    assertEquals(0, GrillPopup.Timeline.alpha(line, 0), 1e-9);
    assertEquals(1, GrillPopup.Timeline.alpha(line, GrillPopup.Timeline.IN + 10), 1e-9);
    assertTrue(GrillPopup.Timeline.drop(0, 14) > 0);
    assertEquals(0, GrillPopup.Timeline.drop(GrillPopup.Timeline.IN, 14), 1e-9);
    assertTrue(GrillPopup.Timeline.alpha(line, total - 20) < 0.2);
    assertEquals(0, GrillPopup.Timeline.alpha(line, total), 1e-9);
    assertFalse(GrillPopup.Timeline.moving(line, GrillPopup.Timeline.IN + 100));
  }

  @Test
  void theCardSitsOnTheHalfAwayFromTheMarks() {
    assertTrue(GrillPopup.placeOnTop(List.of(new int[] {3, 15}, new int[] {16, 16}), 19));
    assertFalse(GrillPopup.placeOnTop(List.of(new int[] {3, 2}), 19));
    assertFalse(GrillPopup.placeOnTop(List.of(), 19), "bottom when nothing is marked");
  }

  @Test
  void theComponentTakesOnlyTheCardsBoundsAndNeverTheMouse() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          Rectangle board = new Rectangle(100, 40, 760, 760);
          GrillPopup popup = new GrillPopup(() -> now[0], () -> board);
          popup.show(content("That’s the AI’s move!", true), List.of(new int[] {3, 2}), 19);

          assertTrue(popup.showing());
          Rectangle bounds = popup.getBounds();
          assertTrue(bounds.width < board.width, "not the whole board: " + bounds);
          assertTrue(board.contains(bounds), bounds + " inside the board");
          assertTrue(bounds.y > board.y + board.height / 2, "marks on top, card below");
          GrillPopup.Card card = popup.card();
          Shape cloud =
              GrillPopup.cloud(card.x(), card.y(), card.width(), card.height(), card.puff(), true);
          assertTrue(bounds.contains(cloud.getBounds()), "the puffs fit in the bounds");
          int clawdHeight =
              (ClawdSprite.ROWS * ClawdSprite.UNIT + ClawdMotion.HEADROOM) * card.clawdScale();
          assertTrue(bounds.y <= card.y() - clawdHeight, "Clawd fits above the card");
          assertFalse(popup.contains(bounds.width / 2, bounds.height / 2));

          now[0] += GrillPopup.Timeline.total("That’s the AI’s move!");
          popup.tick();
          assertFalse(popup.showing());
          assertFalse(popup.isVisible());
          assertNull(popup.card());
        });
  }

  @Test
  void noBoardOrATinyOneShowsNothing() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          GrillPopup none = new GrillPopup(() -> now[0], () -> null);
          none.show(content("Nice", false), List.of(), 19);
          assertFalse(none.showing());
          GrillPopup tiny = new GrillPopup(() -> now[0], () -> new Rectangle(0, 0, 80, 80));
          tiny.show(content("Nice", false), List.of(), 19);
          assertFalse(tiny.showing());
        });
  }

  @Test
  void theCardGrowsWithTheBoard() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          GrillPopup small = new GrillPopup(() -> now[0], () -> new Rectangle(0, 0, 400, 400));
          GrillPopup large = new GrillPopup(() -> now[0], () -> new Rectangle(0, 0, 1100, 1100));
          small.show(content("Solid move.", false), List.of(), 19);
          large.show(content("Solid move.", false), List.of(), 19);
          assertTrue(large.card().textSize() > small.card().textSize());
          assertTrue(small.card().textSize() >= 18, "never small words");
        });
  }
}
