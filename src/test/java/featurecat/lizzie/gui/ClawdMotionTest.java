package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.gui.ClawdMotion.Act;
import featurecat.lizzie.gui.ClawdMotion.Mood;
import featurecat.lizzie.gui.ClawdSprite.Eyes;
import featurecat.lizzie.gui.ClawdSprite.Mark;
import featurecat.lizzie.gui.ClawdSprite.Pose;
import featurecat.lizzie.training.MoveVerdict;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.List;
import org.junit.jupiter.api.Test;

class ClawdMotionTest {
  @Test
  void clawdFollowsTheMomentOfTheGame() {
    assertEquals(Mood.IDLE, ClawdMotion.mood(yourTurn(null)));
    assertEquals(Mood.THINKING, ClawdMotion.mood(aiThinking()));
    assertEquals(Mood.THINKING, ClawdMotion.mood(yourTurn(judging())), "rating the move");
    assertEquals(Mood.WORRIED, ClawdMotion.mood(decision()));
    assertEquals(Mood.HINT, ClawdMotion.mood(hint()));
    assertEquals(Mood.WON, ClawdMotion.mood(over(true)));
    assertEquals(Mood.LOST, ClawdMotion.mood(over(false)));
  }

  @Test
  void clawdReactsOnceToEachNewlyRatedMove() {
    CoachPanelState before = yourTurn(null);

    assertEquals(Act.HELLO, ClawdMotion.reaction(null, before), "a game starts");
    assertEquals(Act.HELLO, ClawdMotion.reaction(CoachPanelState.EMPTY, before));
    assertEquals(Act.NOD, ClawdMotion.reaction(before, yourTurn(rated("Q16", MoveVerdict.GOOD))));
    assertNull(
        ClawdMotion.reaction(
            yourTurn(rated("Q16", MoveVerdict.GOOD)), yourTurn(rated("Q16", MoveVerdict.GOOD))),
        "the panel refreshes every half second; the same move is not cheered again");
    assertEquals(
        Act.STAR, ClawdMotion.reaction(before, yourTurn(rated("R4", MoveVerdict.BRILLIANT))));
    assertEquals(Act.HMM, ClawdMotion.reaction(before, yourTurn(rated("R4", MoveVerdict.SLOW))));
    assertEquals(Act.HMM, ClawdMotion.reaction(before, yourTurn(rated("R4", MoveVerdict.PROBLEM))));
    assertEquals(Act.OOPS, ClawdMotion.reaction(before, decision()));
    assertNull(ClawdMotion.reaction(decision(), decision()));
    assertEquals(Act.WIN, ClawdMotion.reaction(before, over(true)));
    assertEquals(Act.CHEER_UP, ClawdMotion.reaction(before, over(false)));
  }

  @Test
  void aBlunderStartlesClawdInsteadOfLookingLikeACheer() {
    Pose startled = ClawdMotion.pose(Act.OOPS, 150, Color.RED);
    Pose cheering = ClawdMotion.pose(Act.STAR, 250, null);

    assertEquals(Mark.BANG, startled.mark());
    assertEquals(Color.RED, startled.markColor(), "the ! takes the blunder colour");
    assertEquals(Eyes.WIDE, startled.eyes());
    assertNotEquals(cheering.left(), startled.left());
    assertTrue(cheering.lift() > 0, "a brilliant move makes Clawd hop");
  }

  @Test
  void hopsSignsAndConfettiStayInsideClawdsOwnRoom() {
    for (Act act : Act.values()) {
      for (long t = 0; t < ClawdMotion.duration(act); t += 10) {
        assertInside(ClawdMotion.pose(act, t, Color.RED), act + " at " + t + " ms");
      }
    }
    for (Mood mood : Mood.values()) {
      for (long t = 0; t < 30_000; t += 50) {
        assertInside(ClawdMotion.pose(mood, t), mood + " at " + t + " ms");
      }
      assertInside(ClawdMotion.pose(mood, ClawdMotion.SLEEP_AFTER + 1_000), mood + " asleep");
    }
  }

  @Test
  void restingClawdWakesTheTimerOnlyAFewTimesAMinute() {
    assertTrue(wakeUps(Mood.IDLE, 0, 60_000) <= 40, "idle: blinks and glances only");
    assertTrue(wakeUps(Mood.WORRIED, 0, 60_000) <= 30, "the sweat drop slides once, then holds");
    assertTrue(
        wakeUps(Mood.THINKING, 8_000, 68_000) <= 30,
        "a long AI think stops cycling the dots after two rounds");
  }

  @Test
  void clawdDozesOffAfterALongThinkOnThePlayersTurn() {
    assertEquals(Eyes.OPEN, ClawdMotion.pose(Mood.IDLE, 1_000).eyes());
    Pose asleep = ClawdMotion.pose(Mood.IDLE, ClawdMotion.SLEEP_AFTER + 100);

    assertEquals(Eyes.CLOSED, asleep.eyes());
    assertEquals(Mark.Z, asleep.mark());
    assertTrue(ClawdMotion.next(Mood.IDLE, ClawdMotion.SLEEP_AFTER - 500) <= 500);
  }

  @Test
  void helloRisesFromBehindTheButtonsAndByeDucksBackBehindThem() {
    assertEquals(ClawdMotion.HIDDEN_LIFT, ClawdMotion.pose(Act.HELLO, 0, null).lift());
    assertEquals(0, ClawdMotion.pose(Act.HELLO, 400, null).lift());
    long bye = ClawdMotion.duration(Act.BYE);
    assertTrue(ClawdMotion.pose(Act.BYE, bye - 1, null).lift() < -25, "hidden at the end");
  }

  /** How often the timer wakes for {@code mood} between {@code from} and {@code to}. */
  private static int wakeUps(Mood mood, long from, long to) {
    int count = 0;
    for (long t = from; t < to; t += Math.max(1, ClawdMotion.next(mood, t))) {
      count++;
    }
    return count;
  }

  /** Paints {@code pose} as the panel does and checks no pixel lands outside Clawd's bounds. */
  private static void assertInside(Pose pose, String what) {
    int margin = 40;
    BufferedImage image =
        new BufferedImage(
            CoachClawd.WIDTH + 2 * margin,
            CoachClawd.HEIGHT + 2 * margin,
            BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = image.createGraphics();
    g.translate(margin, margin);
    ClawdSprite.paint(
        g,
        CoachClawd.ART_RIGHT - ClawdSprite.COLUMNS * ClawdSprite.UNIT,
        CoachClawd.HEIGHT,
        ClawdSprite.UNIT,
        pose);
    g.dispose();
    for (int y = 0; y < image.getHeight(); y++) {
      for (int x = 0; x < image.getWidth(); x++) {
        boolean inside =
            x >= margin
                && x < margin + CoachClawd.WIDTH
                && y >= margin
                && y < margin + CoachClawd.HEIGHT;
        if (!inside && (image.getRGB(x, y) >>> 24) != 0) {
          throw new AssertionError(
              what + " paints outside its bounds at " + (x - margin) + "," + (y - margin));
        }
      }
    }
  }

  private static CoachPanelState.MoveCard rated(String move, MoveVerdict verdict) {
    return new CoachPanelState.MoveCard(
        "Your last move", move, "+1%", verdict, verdict.name(), "", false);
  }

  private static CoachPanelState.MoveCard judging() {
    return new CoachPanelState.MoveCard("Your last move", "Q16", "Rating…", null, null, null, true);
  }

  private static CoachPanelState yourTurn(CoachPanelState.MoveCard card) {
    return state("Your turn", CoachPanelState.Tone.ACTIVE, card, null, null);
  }

  private static CoachPanelState aiThinking() {
    return state("AI thinking", CoachPanelState.Tone.WAITING, null, null, null);
  }

  private static CoachPanelState decision() {
    return state(
        "Your call",
        CoachPanelState.Tone.WARNING,
        rated("A1", MoveVerdict.BLUNDER),
        new CoachPanelState.Prompt(
            true, "Blunder", MoveVerdict.BLUNDER, "Move 31 · A1", "−25%", null, "", List.of()),
        null);
  }

  private static CoachPanelState hint() {
    return state(
        "Your turn",
        CoachPanelState.Tone.ACTIVE,
        null,
        new CoachPanelState.Prompt(false, "Hint", null, "Hint", null, null, "", List.of()),
        null);
  }

  private static CoachPanelState over(boolean won) {
    return state(
        "Game over",
        CoachPanelState.Tone.DONE,
        null,
        null,
        new CoachPanelState.Summary("Result", "", won, "", "", "", List.of()));
  }

  private static CoachPanelState state(
      String status,
      CoachPanelState.Tone tone,
      CoachPanelState.MoveCard card,
      CoachPanelState.Prompt prompt,
      CoachPanelState.Summary summary) {
    return new CoachPanelState(
        "3 dan AI",
        "Plays White",
        status,
        tone,
        false,
        "You",
        "0 captured",
        "AI",
        "0 captured",
        "",
        null,
        card,
        prompt,
        summary,
        null);
  }
}
