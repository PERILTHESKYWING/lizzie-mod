package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import featurecat.lizzie.boss.Boss;
import featurecat.lizzie.boss.Event;
import featurecat.lizzie.boss.Grade;
import featurecat.lizzie.boss.Reading;
import featurecat.lizzie.boss.Turn;
import featurecat.lizzie.explorer.GoPosition;
import java.util.List;
import org.junit.jupiter.api.Test;

class BossWordsTest {
  private static final BossWords.Stand NOTHING = new BossWords.Stand(0, false, false, 0.9);

  private static Event.Blow blow(Grade grade, double lost, double from, double to) {
    Reading reading = new Reading(0, 0.5, Double.NaN);
    return new Event.Blow(
        new Turn(
            new GoPosition(9, 9),
            40,
            reading,
            reading,
            lost,
            "C3",
            List.of("C3"),
            List.of(),
            grade),
        from,
        to);
  }

  private static String said(Boss boss, Event.Blow what, BossWords.Stand stand) {
    BossWords.Said said = BossWords.blow(boss, what, stand);
    String tone =
        said.tone() == XianjingStyle.SEAL ? "- " : said.tone() == XianjingStyle.CELADON ? "+ " : "";
    return tone + said.words();
  }

  @Test
  void aMistakeIsNoGoodNewsHoweverMuchTheBossHadGivenAway() {
    assertEquals(
        "- With the best move: 90%.",
        said(Boss.TIGER, blow(Grade.MISTAKE, 14, 0.17, 0.7), NOTHING));
    assertEquals(
        "- With the best move: 10%.",
        said(Boss.DRAGON, blow(Grade.BLUNDER, 14, 0.5, 0.2), NOTHING),
        "of the Dragon it is the chance that it lives");
    assertEquals(
        "- This move cost 11 points.", said(Boss.MONKEY, blow(Grade.BLUNDER, 11, 0, 5), NOTHING));
  }

  @Test
  void theBestMoveIsNeverScolded() {
    assertEquals("", said(Boss.TORTOISE, blow(Grade.GOOD, 0, -2, -3.5), NOTHING).trim());
    assertEquals(
        "- You gave away 1.5.", said(Boss.TORTOISE, blow(Grade.FAIR, 1.5, -2, -4), NOTHING));
    assertEquals("+ You gained 6.", said(Boss.TORTOISE, blow(Grade.GOOD, 0, -9, -3), NOTHING));
  }

  @Test
  void aGroupThatHeldAndDoesNotAnyMoreIsNotCalledSafe() {
    Event.Blow small = blow(Grade.GOOD, 0, 0.89, 0.82);
    assertEquals(
        "+ Your group lives now. Hold on: 2 to go.",
        said(Boss.TIGER, small, new BossWords.Stand(2, false, false, 0.9)));
    BossWords.Stand gone = new BossWords.Stand(0, true, false, 0.9);
    assertEquals("- Not safe yet.", said(Boss.TIGER, small, gone));
    assertEquals("- Not dead yet.", said(Boss.DRAGON, small, gone));
    assertEquals(
        "A ko. It does not count until it is over.",
        said(Boss.TIGER, small, new BossWords.Stand(0, true, true, 0.9)));
  }
}
