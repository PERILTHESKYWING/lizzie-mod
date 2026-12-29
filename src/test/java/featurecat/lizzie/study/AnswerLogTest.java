package featurecat.lizzie.study;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.Arrays;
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
  void anAnswerAfterACrashIsNotGluedToTheLineThatWasCutOff() throws Exception {
    Path file = folder.resolve("answers.jsonl");
    AnswerLog.Answer before = answer("read", true, 5);
    AnswerLog.Answer after = answer("count", true, 6);
    AnswerLog.Answer last = answer("sente", true, 7);
    try (AnswerLog log = new AnswerLog(file)) {
      log.add(before);
    }
    // the app went down in the middle of a Chinese character
    byte[] cut = "{\"at\":\"2026-12-24T10:00:00Z\",\"game\":\"柯".getBytes(StandardCharsets.UTF_8);
    Files.write(file, Arrays.copyOf(cut, cut.length - 1), StandardOpenOption.APPEND);
    try (AnswerLog log = new AnswerLog(file)) {
      assertEquals(List.of(before), log.all());
      log.add(after);
      log.add(last);
    }
    assertEquals(List.of(before, after, last), AnswerLog.read(file));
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

  @Test
  void whatWasAnsweredOnAnotherDeviceComesInOnceAndInOrder() {
    Path here = folder.resolve("here.jsonl");
    Path there = folder.resolve("there.jsonl");
    int[] told = {0};
    AnswerLog.Answer morning = at(8, "read");
    AnswerLog.Answer noon = at(12, "count");
    AnswerLog.Answer evening = at(20, "read");
    try (AnswerLog computer = new AnswerLog(here, () -> told[0]++);
        AnswerLog phone = new AnswerLog(there)) {
      computer.add(morning);
      computer.add(evening);
      phone.add(noon);
      assertEquals(1, computer.take(phone.since(0)));
      assertEquals(List.of(morning, noon, evening), computer.all());
      assertEquals(2, told[0], "it was told of where it was given");
      // what came in last stands last, so a device only asks for what it has not seen
      assertEquals(3, computer.count());
      assertEquals(1, computer.since(2).size());
      assertEquals(2, phone.take(computer.since(0)));
      assertEquals(computer.all(), phone.all());
      assertEquals(0, computer.take(phone.since(0)));
      assertEquals(0, phone.take(List.of("{\"at\":\"some day\"}", "[")));
    }
    try (AnswerLog computer = new AnswerLog(here)) {
      assertEquals(List.of(morning, noon, evening), computer.all());
      assertEquals(List.of(morning, noon, evening), AnswerLog.read(here));
      assertEquals(3, computer.count());
      assertTrue(computer.since(2).get(0).contains("count"));
    }
  }

  private static AnswerLog.Answer at(int hour, String kind) {
    return answer(Instant.parse("2026-12-23T00:00:00Z").plusSeconds(3600L * hour), kind, true, 1);
  }

  private static AnswerLog.Answer answer(String kind, boolean ok, int level) {
    return answer(Instant.parse("2026-12-23T10:00:00Z"), kind, ok, level);
  }

  private static AnswerLog.Answer answer(Instant at, String kind, boolean ok, int level) {
    return new AnswerLog.Answer(
        at, kind, "00ff", "3", "4", ok, level, 1.5, "", 0, "classic-1", 5200);
  }
}
