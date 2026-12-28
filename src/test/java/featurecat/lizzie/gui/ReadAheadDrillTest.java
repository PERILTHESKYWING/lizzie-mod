package featurecat.lizzie.gui;

import static featurecat.lizzie.gui.StudyEdt.get;
import static featurecat.lizzie.gui.StudyEdt.run;
import static featurecat.lizzie.gui.StudyEdt.until;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.OpeningDatabase;
import featurecat.lizzie.practice.GameShelf;
import featurecat.lizzie.practice.Reading;
import featurecat.lizzie.study.AnswerLog;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import javax.swing.JPanel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ReadAheadDrillTest {
  @TempDir Path folder;
  private final AtomicInteger starts = new AtomicInteger();
  private FakePracticeDesk desk;
  private ReadAheadDrill drill;

  @BeforeEach
  void open() throws Exception {
    desk =
        new FakePracticeDesk(
            folder,
            () -> {
              starts.incrementAndGet();
              throw new IOException("no engine here");
            });
    drill = get(() -> new ReadAheadDrill(desk, new PracticeBoard(desk), new Random(2)));
    run(drill::opened);
    until(() -> drill.reading() != null);
  }

  @AfterEach
  void close() throws Exception {
    run(drill::closed);
    desk.close();
  }

  private void answer(boolean right) {
    Reading reading = drill.reading();
    switch (reading.kind()) {
      case CAPTURED -> {
        int stone =
            right
                ? reading.points().iterator().next()
                : java.util.stream.IntStream.range(0, 361)
                    .filter(p -> reading.before().get(p) != 0 && !reading.points().contains(p))
                    .findFirst()
                    .orElseThrow();
        drill.clicked(stone);
      }
      default -> drill.answer(right ? reading.number() : reading.number() % 6 + 1);
    }
  }

  private void next() throws Exception {
    Reading before = drill.reading();
    run(
        () ->
            drill.typed(
                new KeyEvent(new JPanel(), KeyEvent.KEY_PRESSED, 0, 0, KeyEvent.VK_ENTER, '\n')));
    until(() -> drill.reading() != null && drill.reading() != before);
    assertNotSame(before, drill.reading());
  }

  @Test
  void withoutAnEngineTheRulesAskAndTwoRightAnswersMakeItLonger() throws Exception {
    assertEquals(3, drill.reading().length());
    assertEquals(StudyTexts.get("Study.read.about"), drill.reached());
    run(() -> answer(true));
    next();
    assertEquals(3, drill.reading().length());
    run(() -> answer(true));
    assertEquals(StudyTexts.get("Study.read.reached", 3), drill.reached());
    next();
    assertEquals(4, drill.reading().length());
    run(() -> answer(false));
    next();
    assertEquals(3, drill.reading().length());
    List<AnswerLog.Answer> kept = desk.answers.of(ReadAheadDrill.KIND);
    assertEquals(List.of(true, true, false), kept.stream().map(AnswerLog.Answer::ok).toList());
    assertNotNull(kept.get(0).position());
    assertTrue(kept.get(0).game().startsWith("classic-"));
  }

  @Test
  void anEngineThatFailedIsAskedAgainWithTheNextQuestion() throws Exception {
    until(() -> starts.get() > 0);
    run(() -> {}); // what failed has been heard
    for (int i = 0; i < 3; i++) {
      int before = starts.get();
      run(() -> answer(true));
      next();
      until(() -> starts.get() > before);
    }
  }

  /** Sixty moves that jump from side to side: nothing in them to read. */
  private static String dull() {
    StringBuilder sgf = new StringBuilder("(;GM[1]SZ[19]KM[6.5]");
    for (int i = 0; i < 64; i++) {
      char x = (char) ((i % 2 == 0 ? 'a' : 'o') + i / 2 % 4);
      char y = (char) ('a' + i / 8 * 2);
      sgf.append(i % 2 == 0 ? ";B[" : ";W[").append(x).append(y).append(']');
    }
    return sgf.append(')').toString();
  }

  @Test
  void aLibraryWithNothingToReadIsNotSearchedForEver() throws Exception {
    GameMetadata info =
        new GameMetadata("a", "b", "", "", "", "", "", "", "", 19, 19, "", 6.5, 0, "f.sgf");
    FakePracticeDesk other =
        new FakePracticeDesk(
            folder.resolve("other"),
            () -> {
              throw new IOException("no engine here");
            },
            new GameShelf.Library() {
              @Override
              public void games(Consumer<List<OpeningDatabase.GameRef>> result) {
                result.accept(List.of(new OpeningDatabase.GameRef(1, info, true)));
              }

              @Override
              public String record(int id) {
                return dull();
              }
            });
    ReadAheadDrill own =
        get(() -> new ReadAheadDrill(other, new PracticeBoard(other), new Random(2)));
    run(own::opened);
    until(() -> own.reading() != null);
    assertTrue(own.reading().game().id().startsWith("classic-"));
    run(own::closed);
    other.close();
  }

  @Test
  void whatWasReachedIsReadBackFromTheAnswers() throws Exception {
    run(() -> answer(true));
    next();
    run(() -> answer(true));
    ReadAheadDrill later =
        get(() -> new ReadAheadDrill(desk, new PracticeBoard(desk), new Random(2)));
    assertEquals(StudyTexts.get("Study.read.reached", 3), get(later::reached));
  }
}
