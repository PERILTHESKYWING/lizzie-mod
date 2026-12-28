package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.mygames.MyGame;
import featurecat.lizzie.mygames.MyGames;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.study.GameMovesTest;
import java.awt.event.MouseEvent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MyGamesHomeTest {
  private final FakeStudyDesk desk =
      new FakeStudyDesk(
          () -> {
            throw new IOException("no engine");
          });
  private final StudyPanel panel = new StudyPanel(desk);
  private int listOpened;
  private final MyGamesHome home = new MyGamesHome(desk, panel, () -> listOpened++);

  @AfterEach
  void stop() {
    home.card().leave();
    desk.myGames.close();
    desk.engine.close();
  }

  private static MyGame game(String id, MyGame.Mistake... mistakes) {
    return new MyGame(
        "me",
        id,
        LocalDate.of(2026, 12, 20),
        true,
        "Rival",
        "3d",
        MyGame.Result.LOST,
        120,
        MyGame.State.READY,
        List.of(mistakes),
        false);
  }

  private static StudyButton button(StudyCard card, String label) {
    List<StudyButton> found = new ArrayList<>();
    collect(card, found);
    return found.stream().filter(b -> b.getText().equals(label)).findFirst().orElseThrow();
  }

  private static void collect(java.awt.Container from, List<StudyButton> found) {
    for (java.awt.Component part : from.getComponents()) {
      if (part instanceof StudyButton b) found.add(b);
      else if (part instanceof java.awt.Container c) collect(c, found);
    }
  }

  @Test
  void aNewGameShowsACardAndItsButtonStartsTheRound() throws Exception {
    BoardHistoryNode root = new BoardHistoryNode(BoardData.empty(19, 19));
    desk.board =
        () -> {
          BoardHistoryNode first = root.add(GameMovesTest.move(15, 3, true, 1));
          GameMovesTest.analyse(root, 500, 60, 8, GameMovesTest.candidate("D4", 0, 300, 60, 8));
          GameMovesTest.analyse(first, 500, 60, 1, GameMovesTest.candidate("C3", 0, 300, 60, 1));
          desk.game.root = root;
        };
    home.ready(game("g1", new MyGame.Mistake(1, "Q16", 9)));
    StudyEdt.until(() -> home.card().isVisible());
    assertTrue(home.card().title().contains("Rival"));
    assertEquals(StudyTexts.get("Study.fox.oneMistake"), home.card().detail());
    StudyEdt.run(() -> button(home.card(), StudyTexts.get("Study.fox.grillOne")).doClick());
    assertFalse(home.card().isVisible());
    assertEquals("g1.sgf", desk.opened.getFileName().toString());
    assertEquals(1, desk.grilled.size());
    assertEquals("Q16", desk.grilled.get(0).played());
  }

  @Test
  void severalNewGamesShareOneCardThatOpensTheList() throws Exception {
    desk.taken = true;
    home.ready(game("g1"));
    home.ready(game("g2"));
    StudyEdt.run(() -> assertFalse(home.card().isVisible(), "not over another game"));
    desk.taken = false;
    StudyEdt.run(home::look);
    assertEquals(StudyTexts.get("Study.fox.cardMany", 2), home.card().title());
    StudyEdt.run(() -> button(home.card(), StudyTexts.get("Study.fox.see")).doClick());
    assertEquals(1, listOpened);
    StudyEdt.run(home::look);
    assertFalse(home.card().isVisible(), "it was answered");
  }

  @Test
  void theButtonSaysWhetherAllMistakesComeOrOnlyTheBiggest() {
    MyGame.Mistake[] mistakes = new MyGame.Mistake[10];
    for (int i = 0; i < 10; i++) mistakes[i] = new MyGame.Mistake(2 * i + 1, "Q16", 3 + i);
    assertEquals(StudyTexts.get("Study.fox.grill", 5), MyGameRow.replay(game("g1", mistakes)));
    assertEquals(
        StudyTexts.get("Study.fox.grillAll", 3),
        MyGameRow.replay(game("g2", java.util.Arrays.copyOf(mistakes, 3))));
  }

  @Test
  void theCardLeavesWhenTheListOpens() throws Exception {
    home.ready(game("g1"));
    StudyEdt.until(() -> home.card().isVisible());
    StudyEdt.run(
        () -> {
          panel.open(home.tool());
          home.look();
          assertFalse(home.card().isVisible(), "the list says it already");
        });
  }

  @Test
  void theNameIsAskedForOnceAndKept() throws Exception {
    MyGamesTool tool = StudyEdt.get(home::tool);
    StudyEdt.run(
        () -> {
          tool.opened();
          assertTrue(tool.nameField().getParent() != null);
          tool.nameField().setText(" me ");
          tool.follow();
          assertEquals(null, tool.nameField().getParent(), "it is not asked for again");
        });
    assertEquals("me", desk.settings.text(MyGamesHome.NAME_KEY, ""));
    assertEquals("me", desk.myGames.account());
  }

  @Test
  void newsOfTheGamesDoesNotTakeTheNameFieldFromWhoWritesInIt() throws Exception {
    MyGamesTool tool = StudyEdt.get(home::tool);
    AtomicInteger left = new AtomicInteger();
    StudyEdt.run(
        () -> {
          tool.opened();
          tool.nameField().addHierarchyListener(event -> left.incrementAndGet());
          tool.nameField().setText("m");
          tool.show();
          assertEquals(0, left.get());
          assertEquals("m", tool.nameField().getText());
        });
  }

  @Test
  void aRowStaysUnderTheFingerWhileGamesAreAnalysed(@TempDir Path folder) throws Exception {
    Files.writeString(
        folder.resolve("games.jsonl"),
        "{\"account\":\"me\",\"id\":\"g1\",\"date\":\"2026-12-20\",\"black\":true,\"opponent\":\"Rival\",\"rank\":\"3d\",\"result\":\"LOST\",\"moves\":120,\"state\":\"READY\",\"mistakes\":[],\"opened\":true}\n");
    desk.settings.put(MyGamesHome.NAME_KEY, "me");
    desk.myGames.close();
    desk.myGames = new MyGames(folder, new NoFox(), desk.engine);
    MyGamesTool tool = StudyEdt.get(() -> new MyGamesHome(desk, panel, () -> listOpened++).tool());
    StudyEdt.run(
        () -> {
          tool.opened();
          MyGameRow row = tool.rows().get(0);
          tool.show();
          assertSame(row, tool.rows().get(0));
          press(row);
        });
    assertEquals("g1.sgf", desk.opened.getFileName().toString());
  }

  private static void press(MyGameRow row) {
    row.dispatchEvent(
        new MouseEvent(row, MouseEvent.MOUSE_PRESSED, 0, 0, 5, 5, 1, false, MouseEvent.BUTTON1));
  }

  @Test
  void aRowSaysHowItWentInOneLine() {
    LocalDate today = LocalDate.of(2026, 12, 21);
    String line =
        MyGameRow.line(
            game("g1", new MyGame.Mistake(1, "Q16", 9), new MyGame.Mistake(3, "D4", 4)), -1, today);
    assertEquals("Lost  \u00b7  2 mistakes  \u00b7  Yesterday", line);
    String later = MyGameRow.line(game("g1"), -1, LocalDate.of(2026, 12, 30));
    assertTrue(later.endsWith("  \u00b7  Dec 20"), later);
    String nextYear = MyGameRow.line(game("g1"), -1, LocalDate.of(2027, 1, 30));
    assertTrue(nextYear.contains("Dec 20") && nextYear.contains("2026"), nextYear);
  }
}
