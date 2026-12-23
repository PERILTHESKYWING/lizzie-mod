package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.training.GrillVerdict;
import java.awt.Rectangle;
import java.awt.geom.Rectangle2D;
import java.util.List;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

class GrillPopupTest {
  private final long[] now = {50_000};

  private static GrillPopup.Content content(String line, boolean clawd) {
    return content(line, clawd ? ClawdScene.Kind.SLASH : null);
  }

  private static GrillPopup.Content content(String line, ClawdScene.Kind scene) {
    return new GrillPopup.Content(
        line,
        GrillQuips.Tone.RIGHT,
        GrillMeStyle.PERFECT,
        GrillVerdict.PERFECT,
        false,
        scene,
        new int[] {15, 15},
        true);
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
  void theCardAloneTakesOnlyItsBoundsAndNeverTheMouse() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          Rectangle board = new Rectangle(100, 40, 760, 760);
          GrillPopup popup = new GrillPopup(() -> now[0], () -> board);
          popup.show(content("That’s the AI’s move!", false), List.of(new int[] {3, 2}), 19);

          assertTrue(popup.showing());
          assertFalse(popup.clawdOnBoard());
          Rectangle bounds = popup.getBounds();
          assertTrue(bounds.width < board.width, "not the whole board: " + bounds);
          assertTrue(board.contains(bounds), bounds + " inside the board");
          assertTrue(bounds.y > board.y + board.height / 2, "marks on top, card below");
          GrillPopup.Card card = popup.card();
          Rectangle outline = card.outline().getBounds();
          outline.height += card.edge();
          assertTrue(bounds.contains(outline), "the card and its lip fit in the bounds");
          assertFalse(popup.contains(bounds.width / 2, bounds.height / 2));

          now[0] += GrillPopup.Timeline.total("That’s the AI’s move!");
          popup.tick();
          assertFalse(popup.showing());
          assertFalse(popup.isVisible());
          assertNull(popup.card());
        });
  }

  @Test
  void aSceneTakesTheBoardButNeverTheMouseAndEndsWithClawd() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          Rectangle board = new Rectangle(100, 40, 760, 760);
          GrillPopup popup = new GrillPopup(() -> now[0], () -> board);
          popup.show(content("Clean. Calm. Perfect.", ClawdScene.Kind.SLASH), List.of(), 19);

          assertTrue(popup.clawdOnBoard());
          assertEquals(board, popup.getBounds(), "Clawd can go anywhere on the board");
          assertFalse(popup.contains(380, 380));
          assertNotNull(popup.frame());
          assertEquals(0, popup.frame().card(), 1e-9, "the line waits for Clawd");

          now[0] += ClawdScene.cardAt(ClawdScene.Kind.SLASH) + 300;
          popup.tick();
          assertEquals(1, popup.frame().card(), 1e-9);
          now[0] += ClawdScene.duration(ClawdScene.Kind.SLASH, 0);
          popup.tick();
          assertFalse(popup.showing());
          assertFalse(popup.clawdOnBoard());
        });
  }

  @Test
  void theCardMovesOffClawdWhereHePeeksIn() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          Rectangle board = new Rectangle(100, 40, 760, 760);
          GrillPopup popup = new GrillPopup(() -> now[0], () -> board);
          // Marks on top: the card goes to the bottom, where Clawd pops up at the right.
          popup.show(
              content(
                  "Better than the game, and by a lot more than you think.",
                  ClawdScene.Kind.PEEK_UP),
              List.of(new int[] {3, 2}),
              19);
          Rectangle2D body =
              ClawdScene.body(ClawdScene.resting(ClawdScene.Kind.PEEK_UP, popup.stage(), 0));
          Rectangle2D clawd =
              new Rectangle2D.Double(
                  board.x + body.getX(), board.y + body.getY(), body.getWidth(), body.getHeight());
          Rectangle card = popup.card().bounds();
          assertTrue(card.y > board.y + board.height / 2, "the card is at the bottom");
          assertFalse(clawd.intersects(card), card + " clear of " + clawd);
          assertTrue(board.contains(card), "and still on the board");
        });
  }

  @Test
  void aMissPutsTheCardOnTopOfTheBoardWhileClawdKnocksBelow() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          Rectangle board = new Rectangle(0, 0, 760, 760);
          GrillPopup popup = new GrillPopup(() -> now[0], () -> board);
          popup.show(content("Hello?", ClawdScene.Kind.KNOCK), List.of(new int[] {3, 2}), 19);
          assertTrue(popup.card().y() < board.height / 2);
        });
  }

  @Test
  void withoutARealPointClawdNeverPlaysAStone() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          Rectangle board = new Rectangle(0, 0, 760, 760);
          GrillPopup popup = new GrillPopup(() -> now[0], () -> board);
          GrillPopup.Content nowhere =
              new GrillPopup.Content(
                  "Mine!",
                  GrillQuips.Tone.CLOSE,
                  GrillMeStyle.INK,
                  null,
                  false,
                  ClawdScene.Kind.PLAY_STONE,
                  null,
                  true);
          popup.show(nowhere, List.of(), 19);
          assertEquals(ClawdScene.Kind.PEEK_UP, popup.content().scene());
          popup.show(content("Mine!", ClawdScene.Kind.PLAY_STONE), List.of(), 19);
          assertEquals(ClawdScene.Kind.PLAY_STONE, popup.content().scene(), "15-15 is real");
        });
  }

  @Test
  void aStoneIsPlayedADifferentWayEachTime() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          Rectangle board = new Rectangle(0, 0, 760, 760);
          GrillPopup popup =
              new GrillPopup(() -> now[0], () -> board, () -> new GrillPopup.Grid(38, 38, 38));
          popup.random(new java.util.Random(3));
          java.util.Set<ClawdScene.Kind> seen = java.util.EnumSet.noneOf(ClawdScene.Kind.class);
          ClawdScene.Kind last = null;
          for (int i = 0; i < 40; i++) {
            popup.show(content("Mine!", ClawdScene.Kind.PLAY_STONE), List.of(), 19);
            assertEquals(ClawdScene.Kind.PLAY_STONE, popup.content().scene(), "what was asked");
            ClawdScene.Kind playing = popup.playing();
            assertTrue(playing.placesStone(), playing + " plays the stone");
            assertTrue(playing != last, "not the same way twice in a row");
            assertEquals(playing, ClawdScene.Kind.valueOf(playing.name()));
            ClawdScene.Frame landed = ClawdScene.frame(playing, popup.stage(), ClawdScene.LAND, 0);
            assertEquals(popup.stage().targetX(), landed.stoneX(), 1e-6);
            assertEquals(popup.stage().targetY(), landed.stoneY(), 1e-6);
            seen.add(playing);
            last = playing;
          }
          java.util.Set<ClawdScene.Kind> fitting = java.util.EnumSet.noneOf(ClawdScene.Kind.class);
          for (ClawdScene.Kind way : ClawdStoneScenes.ALL) {
            if (ClawdStoneScenes.fits(way, popup.stage())) {
              fitting.add(way);
            }
          }
          assertEquals(fitting, seen, "every way that suits the point comes up");
          assertTrue(seen.size() >= 3, "several ways: " + seen);
          popup.show(content("Nice", ClawdScene.Kind.SLASH), List.of(), 19);
          assertEquals(ClawdScene.Kind.SLASH, popup.playing(), "other scenes play as asked");
          popup.dismiss();
          assertNull(popup.playing());
        });
  }

  @Test
  void theStoneGoesToItsPointOnTheGrid() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          Rectangle board = new Rectangle(100, 40, 760, 760);
          GrillPopup popup =
              new GrillPopup(() -> now[0], () -> board, () -> new GrillPopup.Grid(140, 80, 38));
          popup.show(content("Mine!", ClawdScene.Kind.PLAY_STONE), List.of(), 19);
          ClawdScene.Stage stage = popup.stage();
          assertEquals(140 + 15 * 38 - 100, stage.targetX(), 1e-9);
          assertEquals(80 + 15 * 38 - 40, stage.targetY(), 1e-9);
          assertEquals(38, stage.square(), 1e-9);
          assertTrue(stage.blackStone());

          GrillPopup.Content content = content("Mine!", ClawdScene.Kind.PLAY_STONE);
          ClawdScene.Stage guessed =
              GrillPopup.stage(content, new Rectangle(0, 0, 400, 400), null, 19, false);
          assertEquals(20, guessed.square(), 1e-9, "without a grid, an even one fills the board");
          assertEquals(20 + 15 * 20, guessed.targetX(), 1e-9);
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
