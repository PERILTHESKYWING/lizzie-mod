package featurecat.lizzie.study;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AnswerLogTest {
  @TempDir Path folder;

  @Test
  void answersAreThereAfterARestartAndABrokenLineIsSkipped() throws Exception {
    Path file = folder.resolve("deep").resolve("answers.jsonl");
    AnswerLog.Answer read = answer("read", true, 5);
    AnswerLog.Answer count = answer("count", false, 1);
    try (AnswerLog log = new AnswerLog(file)) {
      log.add(read);
      log.add(count);
      assertEquals(List.of(read), log.of("read"));
    }
    Files.writeString(file, "{\"at\":\"2026-", StandardOpenOption.APPEND);
    try (AnswerLog log = new AnswerLog(file)) {
      assertEquals(List.of(read, count), log.all());
      assertTrue(log.of("daily").isEmpty());
    }
  }

  @Test
  void everyNewAnswerIsToldAndNoOldOne() {
    Path file = folder.resolve("answers.jsonl");
    int[] told = {0};
    try (AnswerLog log = new AnswerLog(file, () -> told[0]++)) {
      log.add(answer("read", true, 5));
      log.add(answer("read", false, 5));
    }
    assertEquals(2, told[0]);
    try (AnswerLog log = new AnswerLog(file, () -> told[0]++)) {
      assertEquals(2, log.all().size());
    }
    assertEquals(2, told[0]);
  }

  private static AnswerLog.Answer answer(String kind, boolean ok, int level) {
    return new AnswerLog.Answer(
        Instant.parse("2026-12-23T10:00:00Z"),
        kind,
        "00ff",
        "3",
        "4",
        ok,
        level,
        1.5,
        "",
        0,
        "classic-1",
        5200);
  }
}
