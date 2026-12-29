package featurecat.lizzie.gui;

import static featurecat.lizzie.study.GameMovesTest.analyse;
import static featurecat.lizzie.study.GameMovesTest.candidate;
import static featurecat.lizzie.study.GameMovesTest.move;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.study.FakeEngine;
import featurecat.lizzie.study.HumanLens;
import featurecat.lizzie.study.StudyRank;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import javax.swing.SwingUtilities;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class HowHardToolTest {
  private FakeStudyDesk desk;
  private HowHardTool tool;
  private BoardHistoryNode root;

  @AfterEach
  void stop() throws Exception {
    edt(
        () -> {
          if (tool != null) tool.closed();
          return null;
        });
    if (desk != null) desk.engine.close();
  }

  private static <T> T edt(Callable<T> task) throws Exception {
    FutureTask<T> run = new FutureTask<>(task);
    SwingUtilities.invokeLater(run);
    return run.get();
  }

  private static void until(Callable<Boolean> done) throws Exception {
    long end = System.nanoTime() + 10_000_000_000L;
    while (!edt(done)) {
      assertTrue(System.nanoTime() < end, "nothing happened");
      Thread.sleep(5);
    }
  }

  /**
   * Black's moves: 1 Q16 fine, 3 C3 loses 5 (Q4 was the move), 5 R14 loses 6 (K10 was the move), 7
   * C10 a good move few would play.
   */
  private void open(Function<JSONObject, JSONObject> answers) throws Exception {
    desk = new FakeStudyDesk(() -> new FakeEngine(answers));
    root = new BoardHistoryNode(BoardData.empty(19, 19));
    int[][] points = {{15, 3}, {3, 15}, {2, 16}, {3, 3}, {16, 5}, {15, 15}, {2, 9}};
    BoardHistoryNode node = root;
    for (int i = 0; i < points.length; i++) {
      node = node.add(move(points[i][0], points[i][1], i % 2 == 0, i + 1));
    }
    BoardHistoryNode at = root;
    String[] played = {"Q16", "D4", "C3", "D16", "R14", "Q4", "C10"};
    for (int i = 0; i < 7; i++, at = at.next().get()) {
      if (i == 2) {
        analyse(at, 500, 60, 3, candidate("Q4", 0, 300, 60, 3), candidate("C3", 1, 90, 45, -2));
      } else if (i == 4) {
        analyse(at, 500, 60, 3, candidate("K10", 0, 300, 60, 3), candidate("R14", 1, 90, 42, -3));
      } else if (i == 6) {
        analyse(at, 500, 60, 3, candidate("C10", 0, 300, 60, 3), candidate("R3", 1, 90, 45, -1));
      } else {
        analyse(at, 500, 50, 0, candidate(played[i], 0, 300, 50, 0));
      }
    }
    desk.game.root = root;
    desk.game.current = root;
    tool =
        edt(
            () -> {
              HowHardTool made = new HowHardTool(desk);
              made.opened();
              return made;
            });
  }

  /** What a rank plays at each of Black's moves. */
  private static JSONObject ranks(JSONObject query) {
    boolean strong = FakeEngine.profile(query).equals("rank_2d");
    return switch (query.getJSONArray("moves").length()) {
      case 2 -> strong ? FakeEngine.human("Q4", 0.9) : FakeEngine.human("Q4", 0.6, "C3", 0.3);
      case 4 -> FakeEngine.human("K10", 0.2, "R14", 0.7);
      case 6 -> FakeEngine.human("R3", 0.8, "C10", 0.01);
      default -> FakeEngine.human("Q16", 0.5);
    };
  }

  private String words() {
    StringBuilder words = new StringBuilder();
    for (StudyMoveRow row : tool.rows()) {
      words.append(row.getAccessibleContext().getAccessibleName()).append("; ");
    }
    return words.toString();
  }

  @Test
  void namesEveryMistakeAndCelebratesAFind() throws Exception {
    open(HowHardToolTest::ranks);
    until(() -> tool.rows().size() == 3 && tool.rows().stream().allMatch(r -> r.word() != null));
    edt(
        () -> {
          tool.settle();
          assertEquals("3 Slip \u22125.0; 5 Stretch \u22126.0; 7 Find +4.0; ", words());
          assertEquals(
              java.util.List.of(1, 1, 0),
              tool.tally().counts().stream().map(StudyTally.Count::number).toList());
          assertTrue(tool.grillButton().isVisible());
          tool.grillButton().doClick(0);
          assertEquals(java.util.List.of(3, 5), grilled(), "both can be learned at this rank");
          return null;
        });
  }

  private java.util.List<Integer> grilled() {
    return desk.grilled.stream().map(featurecat.lizzie.study.StudyMove::number).toList();
  }

  @Test
  void aCountShowsOnlyItsMistakesAndGrillsThem() throws Exception {
    open(HowHardToolTest::ranks);
    until(() -> tool.rows().size() == 3 && tool.rows().stream().allMatch(r -> r.word() != null));
    edt(
        () -> {
          tool.settle();
          tool.open(3);
          tool.filter(1);
          assertEquals(1, tool.tally().chosen());
          assertFalse(tool.rows().get(0).isShowing() || tool.rows().get(0).getParent() != null);
          assertFalse(tool.rows().get(0).isOpen(), "a row that is gone is not open");
          assertNotNull(tool.rows().get(1).getParent());
          tool.grillButton().doClick(0);
          assertEquals(java.util.List.of(5), grilled());
          tool.filter(1);
          assertEquals(-1, tool.tally().chosen());
          assertNotNull(tool.rows().get(0).getParent());
          return null;
        });
  }

  @Test
  void aCountClosesAnOpenFind() throws Exception {
    open(HowHardToolTest::ranks);
    until(() -> tool.rows().size() == 3 && tool.rows().stream().allMatch(r -> r.word() != null));
    edt(
        () -> {
          tool.settle();
          tool.open(7);
          assertTrue(tool.rows().get(2).isOpen());
          tool.filter(1);
          assertFalse(tool.rows().get(2).isOpen());
          assertNull(tool.rows().get(2).getParent());
          assertNotNull(tool.rows().get(1).getParent());
          return null;
        });
  }

  @Test
  void openingARowShowsThePositionWithBothMoves() throws Exception {
    open(HowHardToolTest::ranks);
    until(() -> tool.rows().size() == 3 && tool.rows().stream().allMatch(r -> r.word() != null));
    BoardHistoryNode before = root.next().get().next().get();
    edt(
        () -> {
          tool.open(3);
          assertSame(before, desk.game.current);
          assertNotNull(desk.game.marks);
          assertTrue(tool.rows().get(0).isOpen());
          assertEquals(
              "You played C3. Q4 was the move. Most 1d players find it.",
              tool.rows().get(0).detail());
          desk.game.current = root;
          tool.boardChanged();
          assertNull(desk.game.marks, "the marks belong to that position only");
          desk.game.current = before;
          tool.boardChanged();
          assertNotNull(desk.game.marks);
          tool.closed();
          assertNull(desk.game.marks);
          return null;
        });
  }

  @Test
  void theNextRankPageListsWhatThatRankWouldHavePlayed() throws Exception {
    open(HowHardToolTest::ranks);
    edt(
        () -> {
          tool.showPage(HowHardTool.Page.NEXT_RANK);
          return null;
        });
    until(() -> tool.rows().size() == 1);
    edt(
        () -> {
          assertEquals("3 Q4 +5.0; ", words());
          assertEquals("2d players play Q4 here, not C3.", tool.rows().get(0).detail());
          assertEquals(1, tool.tally().counts().get(0).number());
          return null;
        });
  }

  @Test
  void theNextRankPageKeepsItsAnswerWhenTheBoardMovesMeanwhile() throws Exception {
    CountDownLatch looked = new CountDownLatch(1);
    open(
        query -> {
          try {
            looked.await(10, TimeUnit.SECONDS);
          } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
          }
          return ranks(query);
        });
    edt(
        () -> {
          tool.showPage(HowHardTool.Page.NEXT_RANK);
          tool.look();
          return null;
        });
    looked.countDown();
    until(() -> tool.rows().size() == 1);
    assertEquals("3 Q4 +5.0; ", edt(this::words));
  }

  @Test
  void anotherRankOrSideAsksAgain() throws Exception {
    open(HowHardToolTest::ranks);
    until(() -> tool.rows().size() == 3 && tool.rows().stream().allMatch(r -> r.word() != null));
    edt(
        () -> {
          desk.settings.setRank(StudyRank.dan(5));
          tool.opened();
          assertTrue(tool.rows().stream().allMatch(row -> row.word() == null));
          tool.side(false);
          assertFalse(tool.black());
          assertEquals("white", desk.settings.text(HowHardTool.SIDE_KEY, ""));
          assertTrue(tool.rows().isEmpty());
          assertTrue(tool.notice().isShown());
          return null;
        });
  }

  @Test
  void offersTheDownloadWithoutAHumanNetwork() throws Exception {
    boolean[] installed = {false};
    open(
        query -> {
          if (!installed[0]) throw new HumanLens.NoHumanNetwork();
          return ranks(query);
        });
    until(() -> tool.notice().isShown());
    edt(
        () -> {
          assertTrue(tool.rows().isEmpty());
          assertEquals("Download", tool.notice().button().getText());
          installed[0] = true;
          tool.notice().button().doClick(0);
          assertEquals(1, desk.downloads);
          return null;
        });
    until(() -> tool.rows().size() == 3);
    assertFalse(edt(() -> tool.notice().isShown()));
  }

  @Test
  void saysWhatTheEngineSaidWhenItFails() throws Exception {
    open(query -> new JSONObject().put("error", "bad query"));
    until(() -> tool.notice().isShown());
    assertTrue(edt(() -> tool.notice().text()).contains("bad query"));
  }

  @Test
  void theOpenRowStaysWhileTheSearchGoesDeeper() throws Exception {
    open(HowHardToolTest::ranks);
    until(() -> tool.rows().size() == 3 && tool.rows().stream().allMatch(r -> r.word() != null));
    BoardHistoryNode before = root.next().get().next().get();
    edt(
        () -> {
          tool.open(3);
          StudyMoveRow row = tool.rows().get(0);
          analyse(
              before, 900, 60, 3, candidate("Q4", 0, 700, 60, 3), candidate("C3", 1, 190, 45, 0));
          tool.look();
          assertSame(row, tool.rows().get(0));
          assertTrue(row.isOpen());
          assertTrue(row.getAccessibleContext().getAccessibleName().endsWith("\u22123.0"));
          analyse(
              before, 2000, 60, 3, candidate("C3", 0, 1700, 60, 3), candidate("Q4", 1, 90, 50, 1));
          tool.look();
          assertTrue(row.isOpen(), "it is being read");
          assertEquals(3, tool.rows().size());
          tool.open(5);
          tool.look();
          assertEquals(2, tool.rows().size(), "no mistake any more");
          assertTrue(tool.rows().get(0).isOpen());
          return null;
        });
  }

  @Test
  void theOpenRowOfTheNextRankStaysToo() throws Exception {
    open(HowHardToolTest::ranks);
    edt(
        () -> {
          tool.showPage(HowHardTool.Page.NEXT_RANK);
          return null;
        });
    until(() -> tool.rows().size() == 1);
    StudyMoveRow old =
        edt(
            () -> {
              tool.open(3);
              BoardHistoryNode at = root.next().get().next().get();
              analyse(
                  at, 900, 60, 3, candidate("Q4", 0, 700, 60, 3), candidate("C3", 1, 190, 45, 0));
              tool.look();
              return tool.rows().get(0);
            });
    until(() -> tool.rows().get(0) != old);
    assertTrue(edt(() -> tool.rows().get(0).isOpen()));
  }

  @Test
  void theReasonStaysWhenTheAnalysisGoesOn() throws Exception {
    open(query -> new JSONObject().put("error", "bad query"));
    until(() -> tool.notice().isShown());
    edt(
        () -> {
          BoardHistoryNode third = root.next().get().next().get();
          analyse(third, 600, 60, 3, candidate("Q4", 0, 300, 60, 3), candidate("C3", 1, 90, 45, 2));
          tool.look();
          assertTrue(tool.notice().isShown(), "it still cannot answer");
          assertTrue(tool.rows().isEmpty(), "no rows that would wait for ever");
          return null;
        });
  }

  @Test
  void aGameAnalysedHereAndThereIsNotCalledClean() throws Exception {
    open(HowHardToolTest::ranks);
    until(() -> tool.rows().size() == 3);
    BoardHistoryNode other = new BoardHistoryNode(BoardData.empty(19, 19));
    BoardHistoryNode at = other;
    for (int i = 0; i < 6; i++) at = at.add(move(i, 9, i % 2 == 0, i + 1));
    analyse(other, 500, 50, 0, candidate("A10", 0, 300, 50, 0));
    edt(
        () -> {
          desk.game.root = desk.game.current = other;
          tool.look();
          assertEquals(StudyTexts.get("Study.noAnalysis"), tool.notice().text());
          tool.notice().button().doClick(0);
          assertEquals(1, desk.game.analyses);
          BoardHistoryNode next = other.next().get().next().get();
          analyse(next, 500, 50, 0, candidate("C10", 0, 300, 50, 0));
          next = next.next().get().next().get();
          analyse(next, 500, 50, 0, candidate("E10", 0, 300, 50, 0));
          tool.look();
          assertEquals(StudyTexts.get("Study.clean"), tool.notice().text());
          return null;
        });
  }

  @Test
  void aGameWithoutAnalysisOffersToAnalyseIt() throws Exception {
    open(HowHardToolTest::ranks);
    edt(
        () -> {
          desk.game.root = new BoardHistoryNode(BoardData.empty(19, 19));
          tool.look();
          assertTrue(tool.rows().isEmpty());
          tool.notice().button().doClick(0);
          assertEquals(1, desk.game.analyses);
          return null;
        });
  }
}
