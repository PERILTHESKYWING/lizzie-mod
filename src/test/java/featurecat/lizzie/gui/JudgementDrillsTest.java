package featurecat.lizzie.gui;

import static featurecat.lizzie.gui.StudyEdt.get;
import static featurecat.lizzie.gui.StudyEdt.run;
import static featurecat.lizzie.gui.StudyEdt.until;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.practice.Counting;
import featurecat.lizzie.practice.Questions;
import featurecat.lizzie.practice.SenteQuestion;
import featurecat.lizzie.practice.WeakGroup;
import featurecat.lizzie.study.AnswerLog;
import featurecat.lizzie.study.FakeEngine;
import featurecat.lizzie.study.Region;
import featurecat.lizzie.study.StudyQuery;
import featurecat.lizzie.study.Tenuki;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;
import java.util.Set;
import javax.swing.JPanel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JudgementDrillsTest {
  private static final PlayedGame GAME = game("C3 C9 C4 C10 C5 C11 Q3 Q16 Q4 Q17 Q5 Q15 K10");

  @TempDir Path folder;
  private FakePracticeDesk desk;

  private Questions questions() {
    return new Questions(desk.games(), desk.engine(), new Random(4));
  }

  private void open(boolean engine) {
    desk =
        new FakePracticeDesk(
            folder,
            () -> {
              if (!engine) throw new IOException("no engine here");
              return new FakeEngine(query -> FakeEngine.answer(i -> 0));
            });
  }

  @AfterEach
  void close() {
    if (desk != null) desk.close();
  }

  private static int point(String name) {
    return StudyQuery.point(name, 19, 19);
  }

  private static PlayedGame game(String names) {
    String[] parts = names.split(" ");
    int[] moves = new int[parts.length];
    boolean[] black = new boolean[parts.length];
    for (int i = 0; i < parts.length; i++) {
      moves[i] = point(parts[i]);
      black[i] = i % 2 == 0;
    }
    GameMetadata info =
        new GameMetadata(
            "A", "B", "", "", "2020-01-01", "", "", "", "", 19, 19, "Chinese", 7.5, 0, "");
    return new PlayedGame("test", info, new GoPosition(19, 19), moves, black);
  }

  private static KeyEvent key(int code, char c) {
    return new KeyEvent(new JPanel(), KeyEvent.KEY_PRESSED, 0, 0, code, c);
  }

  private AnswerLog.Answer kept(String kind) {
    List<AnswerLog.Answer> all = desk.answers.of(kind);
    return all.get(all.size() - 1);
  }

  @Test
  void countingWithTheDeadStonesOff() throws Exception {
    open(true);
    CountDrill drill = get(() -> new CountDrill(desk, new PracticeBoard(desk), questions()));
    assertEquals(StudyTexts.get("Study.count.about"), drill.reached());
    Counting counting =
        new Counting(
            GAME,
            Set.of(point("C9"), point("C10"), point("C11")),
            Set.of(),
            Set.of(),
            Set.of(),
            7.5,
            -4.5);
    run(() -> drill.ask(counting));
    run(() -> drill.clicked(point("C10")));
    assertEquals(3, drill.lifted().size());
    run(() -> drill.clicked(point("C10")));
    assertTrue(drill.lifted().isEmpty(), "a second click puts them back");
    run(() -> drill.clicked(point("C10")));
    run(() -> drill.typed(key(KeyEvent.VK_W, 'w')));
    run(() -> drill.typed(key(KeyEvent.VK_5, '5')));
    assertEquals(-5.5, drill.score().score());
    run(() -> drill.typed(key(KeyEvent.VK_ENTER, '\n')));
    assertTrue(kept(CountDrill.KIND).ok());
    assertEquals(1, kept(CountDrill.KIND).off(), 1e-9);
    assertEquals("-4.5", kept(CountDrill.KIND).right());
    assertEquals(StudyTexts.get("Study.count.reached", 1), drill.reached());

    run(() -> drill.ask(counting));
    run(() -> drill.clicked(point("Q16")));
    run(() -> drill.score().set(-4.5));
    run(drill::done);
    assertFalse(kept(CountDrill.KIND).ok(), "living stones were taken off");
    assertEquals(StudyTexts.get("Study.count.alive"), drill.detail.text());
  }

  @Test
  void theScoreTurnsOverAtZero() throws Exception {
    PracticeScore score = get(PracticeScore::new);
    run(() -> score.start(7.5));
    assertEquals(0.5, score.score());
    run(() -> score.step(-1));
    assertEquals(-0.5, score.score());
    run(() -> score.start(0));
    run(() -> score.step(-1));
    assertEquals(-1, score.score());
    run(() -> score.step(1));
    assertEquals(-2, score.score());
  }

  @Test
  void senteOrGote() throws Exception {
    open(true);
    SenteDrill drill = get(() -> new SenteDrill(desk, new PracticeBoard(desk), questions()));
    Tenuki.Verdict verdict =
        new Tenuki.Verdict(
            Tenuki.Answer.NO,
            6,
            "R4",
            "D16",
            List.of("D16", "R4"),
            new Region(List.of(point("R4")), 4));
    run(() -> drill.ask(new SenteQuestion(GAME, 11, verdict)));
    run(() -> drill.answer(false));
    assertFalse(kept(SenteDrill.KIND).ok());
    assertTrue(drill.detail.text().contains("R4"));
    run(() -> drill.answer(true));
    assertEquals(1, desk.answers.of(SenteDrill.KIND).size(), "one answer to a question");
    run(() -> drill.ask(new SenteQuestion(GAME, 11, verdict)));
    run(() -> drill.typed(key(KeyEvent.VK_S, 's')));
    assertTrue(kept(SenteDrill.KIND).ok());
    assertFalse(drill.detail.text().contains("{"), drill.detail.text());
    assertEquals(StudyTexts.get("Study.senteGote.about"), drill.reached(), "too few to say");
    AnswerLog.Answer right = kept(SenteDrill.KIND);
    assertEquals(
        StudyTexts.get("Study.practice.right", 5, 5),
        SenteDrill.right(List.of(right, right, right, right, right), ""));
  }

  @Test
  void theWeakestGroupIsClicked() throws Exception {
    open(true);
    WeakGroupDrill drill =
        get(() -> new WeakGroupDrill(desk, new PracticeBoard(desk), questions()));
    WeakGroup weak =
        new WeakGroup(
            GAME,
            13,
            List.of(
                new WeakGroup.Group(true, Set.of(point("C3"), point("C4"), point("C5")), 0.4),
                new WeakGroup.Group(false, Set.of(point("C9"), point("C10"), point("C11")), 0.7),
                new WeakGroup.Group(true, Set.of(point("Q3"), point("Q4"), point("Q5")), 0.9)));
    run(() -> drill.ask(weak));
    run(() -> drill.clicked(point("K10")));
    assertTrue(desk.answers.of(WeakGroupDrill.KIND).isEmpty(), "a single stone is no answer");
    run(() -> drill.clicked(point("C10")));
    assertFalse(kept(WeakGroupDrill.KIND).ok());
    assertEquals(0.3, kept(WeakGroupDrill.KIND).off(), 1e-9);
    run(() -> drill.ask(weak));
    run(() -> drill.clicked(point("C4")));
    assertTrue(kept(WeakGroupDrill.KIND).ok());
  }

  @Test
  void withoutAnEngineTheDrillSaysSo() throws Exception {
    open(false);
    CountDrill drill = get(() -> new CountDrill(desk, new PracticeBoard(desk), questions()));
    run(drill::opened);
    until(() -> drill.ask.text().equals(StudyTexts.get("Study.count")));
    run(drill::closed);
  }
}
