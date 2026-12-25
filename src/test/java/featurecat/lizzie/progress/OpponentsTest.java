package featurecat.lizzie.progress;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.progress.Opponents.Meeting;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class OpponentsTest {
  private static final LocalDate DAY = LocalDate.of(2026, 12, 25);

  @TempDir Path dir;

  private final Map<String, Integer> graded = new HashMap<>();
  private final Map<String, Integer> waiting = new HashMap<>();
  private final Map<String, LocalDate> asked = new HashMap<>();

  private Opponents of(Meeting... meetings) {
    return Opponents.of(
        List.of(meetings),
        name -> graded.getOrDefault(name, 0),
        name -> waiting.getOrDefault(name, 0),
        asked::get);
  }

  private static Meeting met(String name, LocalDate day) {
    return new Meeting(name.toLowerCase(java.util.Locale.ROOT), name, day);
  }

  @Test
  void onlyWhoIsNotKnownYetIsAskedAbout() {
    graded.put("Known", Opponents.ENOUGH);
    graded.put("Here", 1);
    waiting.put("Here", 4);
    graded.put("Few", 1);
    waiting.put("Few", 1);
    Opponents all =
        of(met("Known", DAY), met("New", DAY), met("Here", DAY), met("New", DAY), met("Few", DAY));
    assertEquals(List.of("Known"), all.known());
    assertEquals(List.of("Here"), all.open(), "enough of their games are here already");
    assertEquals(List.of("New", "Few"), all.ask(), "the last met first, each once");
    assertEquals(4, all.all());
  }

  @Test
  void whoHasNoMoreGamesIsNotAskedAboutAgain() {
    asked.put("rare", DAY);
    asked.put("two", DAY);
    graded.put("Rare", 2);
    waiting.put("Two", 2);
    Opponents all = of(met("Rare", DAY), met("Two", DAY));
    assertEquals(List.of("Rare"), all.known());
    assertEquals(List.of("Two"), all.open());
    assertEquals(List.of(), all.ask());
  }

  @Test
  void whoIsMetAgainMonthsLaterMayHaveChanged() {
    asked.put("old", DAY.minusDays(Opponents.AGAIN_DAYS + 1));
    asked.put("undated", DAY.minusDays(900));
    graded.put("Old", Opponents.ENOUGH);
    graded.put("Undated", Opponents.ENOUGH);
    Opponents all = of(met("Old", DAY), met("Undated", null));
    assertEquals(List.of("Old"), all.ask());
    assertEquals(List.of("Undated"), all.known());
    assertEquals(List.of("Undated", "Old"), all.without("Old").known());
    assertEquals(all, all.without("Undated"), "only who would be asked about");
  }

  @Test
  void gamesOfLongAgoDoNotMatter() {
    List<Meeting> many = new ArrayList<>();
    for (int i = 0; i < Opponents.MEETINGS; i++) many.add(met("p" + i % 7, DAY));
    many.add(met("Long ago", DAY.minusYears(3)));
    assertEquals(7, of(many.toArray(Meeting[]::new)).all());
  }

  @Test
  void theOptionIsOffAndFastUntilItIsChanged() {
    OpponentLog log = OpponentLog.open(dir);
    assertFalse(log.on());
    assertEquals(64, log.visits());
    log.on(true);
    log.visits(200);
    log.ask(List.of("lee"), DAY);
    OpponentLog again = OpponentLog.open(dir);
    assertTrue(again.on());
    assertEquals(200, again.visits());
    assertEquals(DAY, again.asked("lee"));
    assertNull(again.asked("park"));
  }

  @Test
  void aBrokenLogIsOff() throws IOException {
    Files.writeString(dir.resolve(OpponentLog.FILE), "{\"on\":true,\"asked\":{\"lee\":\"soon\"}");
    OpponentLog log = OpponentLog.open(dir);
    assertNull(log.asked("lee"));
    assertEquals(64, log.visits());
  }
}
