package featurecat.lizzie.gui;

import static featurecat.lizzie.study.GameMovesTest.analyse;
import static featurecat.lizzie.study.GameMovesTest.candidate;
import static featurecat.lizzie.study.GameMovesTest.move;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.OpeningDatabase;
import featurecat.lizzie.explorer.SgfReader;
import featurecat.lizzie.ghost.Ghost;
import featurecat.lizzie.ghost.GhostMeter;
import featurecat.lizzie.ghost.GhostStyle;
import featurecat.lizzie.ghost.PlayerHabits;
import featurecat.lizzie.mygames.MyGames;
import featurecat.lizzie.opponent.OpponentStyles;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.study.FakeEngine;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyRank;
import featurecat.lizzie.training.CoachLevel;
import featurecat.lizzie.training.HumanSlTrainingConfig;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import javax.swing.SwingUtilities;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GhostToolTest {
  private final FakeStudyDesk desk = new FakeStudyDesk(() -> new FakeEngine(GhostToolTest::answer));
  private GhostTool tool;

  @AfterEach
  void stop() throws Exception {
    edt(
        () -> {
          if (tool != null) tool.closed();
          return null;
        });
    desk.engine.close();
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

  /** Twelve games of one player with Black, who always begins on the 3-4 point Q17. */
  private void kifus() {
    String[] last = {"fc", "nq", "qn", "cn", "jd", "jp", "dj", "pj", "nc", "fq", "jj", "ck"};
    for (int i = 0; i < last.length; i++) {
      String sgf =
          "(;GM[1]SZ[19]KM[7.5]PB[Ko Yose]PW[Other "
              + i
              + "]BR[3d]WR[1d];B[pc];W[dd];B[dq];W[pp];B[cf];W["
              + last[i]
              + "])";
      desk.records.put(i, sgf);
      desk.kifus.add(
          new OpeningDatabase.GameRef(i, GameMetadata.of(SgfReader.parse(sgf).get(0), "t"), true));
    }
  }

  /**
   * Black's moves: 1 Q17 the ghost's and fine, 3 K10 loses 6 where the ghost plays D3, 5 R14 costs
   * nothing where the ghost's C10 loses 5, 7 G3 loses 4 and is what everyone plays.
   */
  private void game() {
    BoardHistoryNode root = new BoardHistoryNode(BoardData.empty(19, 19));
    int[][] points = {{15, 2}, {3, 3}, {9, 9}, {15, 15}, {16, 5}, {2, 9}, {6, 16}};
    BoardHistoryNode node = root;
    for (int i = 0; i < points.length; i++) {
      node = node.add(move(points[i][0], points[i][1], i % 2 == 0, i + 1));
    }
    String[] played = {"Q17", "D16", "K10", "Q4", "R14", "C10", "G3"};
    BoardHistoryNode at = root;
    for (int i = 0; i < 7; i++, at = at.next().get()) {
      if (i == 2) {
        analyse(at, 500, 60, 3, candidate("D3", 0, 300, 60, 3), candidate("K10", 1, 90, 40, -3));
      } else if (i == 4) {
        analyse(at, 500, 60, 3, candidate("R14", 0, 300, 60, 3), candidate("C10", 1, 90, 42, -2));
      } else if (i == 6) {
        analyse(at, 500, 60, 3, candidate("R3", 0, 300, 60, 3), candidate("G3", 1, 90, 45, -1));
      } else {
        analyse(at, 500, 50, 0, candidate(played[i], 0, 300, 50, 0));
      }
    }
    desk.game.root = root;
    desk.game.current = root;
  }

  private static JSONObject answer(JSONObject query) {
    return switch (query.getJSONArray("moves").length()) {
      case 0 -> FakeEngine.human("Q16", 0.6, "Q17", 0.3);
      case 2 -> FakeEngine.human("D3", 0.5, "D4", 0.3);
      case 4 -> FakeEngine.human("C10", 0.7, "R14", 0.1);
      default -> FakeEngine.human("G3", 0.8, "R3", 0.1);
    };
  }

  private void open() throws Exception {
    tool =
        edt(
            () -> {
              desk.settings().put("ghost-tab", 1);
              GhostTool made = new GhostTool(desk);
              made.opened();
              return made;
            });
  }

  @Test
  void aGameIsHeldAgainstTheGhostMoveByMove() throws Exception {
    kifus();
    game();
    open();
    // No Fox games yet: the player's own ghost has nothing to learn from.
    assertTrue(edt(() -> tool.notice().text()).contains("0"));
    assertFalse(edt(() -> tool.playButton().isVisible()));
    edt(
        () -> {
          tool.pick();
          return null;
        });
    until(() -> tool.list().getComponentCount() == 1);
    StudyMoveRow player = (StudyMoveRow) tool.list().getComponent(0);
    assertEquals("Ko Yose", player.word(), "the others have one game each");
    assertEquals("Whose ghost?", tool.title());
    edt(
        () -> {
          tool.choosePlayer(desk.ghosts().players().join().get(0));
          return null;
        });
    until(
        () ->
            tool.game().rows().size() == 3
                && tool.game().same().equals("The ghost plays 2 of 4 moves too."));
    assertEquals(
        "3 Ghost better \u22126.0; 5 You better +5.0; 7 Both miss \u22124.0; ",
        edt(
            () -> {
              StringBuilder words = new StringBuilder();
              for (StudyMoveRow row : tool.game().rows()) {
                words.append(row.getAccessibleContext().getAccessibleName()).append("; ");
              }
              return words.toString();
            }));
    assertEquals("Ko Yose\u2019s ghost", tool.title());
    assertEquals(
        "You played K10. The ghost plays D3, 6.0 points better.",
        tool.game().rows().get(0).detail());
    assertEquals(
        "You played R14. The ghost plays C10, 5.0 points worse.",
        tool.game().rows().get(1).detail());
    assertEquals("The ghost plays G3 too. R3 is better.", tool.game().rows().get(2).detail());

    edt(
        () -> {
          tool.game().open(5);
          return null;
        });
    assertEquals(4, edt(() -> desk.game.current.getData().moveNumber), "the board goes there");
    assertTrue(desk.suggestionsHidden);
    assertEquals(
        3, edt(() -> desk.drawing.count()), "the good move with its ring, and the ghost's");
    edt(
        () -> {
          tool.game().filter(0);
          return null;
        });
    assertEquals(1, edt(() -> tool.game().list().getComponentCount()), "only the habits");
    assertFalse(edt(() -> tool.game().rows().get(1).isOpen()));

    edt(
        () -> {
          tool.playButton().doClick();
          return null;
        });
    assertEquals("Ko Yose", desk.ghostPlayed.ghost().name());
  }

  @Test
  void aMoveAnalysedLaterJoinsTheOthers() throws Exception {
    kifus();
    game();
    List<BoardHistoryNode> nodes = new java.util.ArrayList<>();
    for (BoardHistoryNode at = desk.game.root; at != null; at = at.next().orElse(null)) {
      nodes.add(at);
    }
    for (int i : new int[] {2, 4, 6}) nodes.get(i).getData().setPlayouts(0);
    open();
    edt(
        () -> {
          tool.choosePlayer(desk.ghosts().players().join().get(0));
          return null;
        });
    String wanted = StudyTexts.get("Study.noAnalysis");
    until(() -> tool.ghost() != null && tool.game().notice().text().equals(wanted));
    assertEquals("", edt(() -> tool.game().same()), "one move says nothing");
    nodes.get(2).getData().setPlayouts(500);
    nodes.get(4).getData().setPlayouts(500);
    edt(
        () -> {
          tool.look();
          return null;
        });
    until(
        () ->
            tool.game().rows().size() == 2
                && tool.game().same().equals("The ghost plays 1 of 3 moves too."));
    assertFalse(edt(() -> tool.game().notice().isShown()));
    StudyMoveRow row = edt(() -> tool.game().rows().get(1));
    edt(
        () -> {
          tool.game().open(5);
          nodes.get(6).getData().setPlayouts(500);
          tool.look();
          return null;
        });
    until(
        () ->
            tool.game().rows().size() == 3
                && tool.game().same().equals("The ghost plays 2 of 4 moves too."));
    assertSame(row, edt(() -> tool.game().rows().get(1)));
    assertTrue(row.isOpen(), "it is being read");
    BoardHistoryNode sixth = nodes.get(5);
    edt(
        () -> {
          sixth.deleteChild(0);
          tool.look();
          return null;
        });
    until(
        () ->
            tool.game().rows().size() == 2
                && tool.game().same().equals("The ghost plays 1 of 3 moves too."));
    assertFalse(desk.suggestionsHidden, "the row went with the old list");
  }

  @Test
  void theSetupSheetOffersTheGhostAtItsOwnStrength() throws Exception {
    Ghost ghost = new Ghost("Ko Yose", StudyRank.kyu(3), false, new PlayerHabits());
    GhostHome home = edt(() -> new GhostHome(desk, () -> {}));
    assertNull(home.style());
    home.offer(new GhostStyle(ghost));
    assertTrue(home.takeWish());
    assertFalse(home.takeWish(), "the next time the sheet opens as it was");
    GhostStyle style = home.style();
    assertSame(OpponentStyles.NATURAL, setupSheet(style, false).config().style);
    CoachSetupForm form = setupSheet(style, true);
    assertSame(style, form.config().style);
    assertEquals(CoachLevel.KYU_3, form.config().level);

    assertEquals(
        CoachLevel.DAN_5,
        new Ghost("", StudyRank.dan(5), false, new PlayerHabits()).strength().level());
    assertEquals(
        CoachLevel.KYU_10,
        new Ghost("", StudyRank.kyu(20), false, new PlayerHabits()).strength().level());
    assertEquals(
        CoachLevel.DAN_10,
        new Ghost("", StudyRank.dan(9), true, new PlayerHabits()).strength().level());
  }

  @Test
  void itsStrengthStandsWhereTheRanksWere() throws Exception {
    Ghost ghost = new Ghost("Ko Yose", StudyRank.kyu(3), false, new PlayerHabits());
    CoachSetupForm form = setupSheet(new GhostStyle(ghost), true);
    CoachSetupWidgets.RankSlider slider = slider(form);
    assertFalse(slider.isVisible(), "a rank would change nothing");
    assertEquals(CoachLevel.KYU_3, form.level());
    form = setupSheet(new GhostStyle(ghost), false);
    assertTrue(slider(form).isVisible());
    assertEquals(CoachLevel.DEFAULT, form.level());
  }

  private static CoachSetupWidgets.RankSlider slider(CoachSetupForm form) {
    return (CoachSetupWidgets.RankSlider)
        Arrays.stream(form.getComponents())
            .filter(each -> each instanceof CoachSetupWidgets.RankSlider)
            .findFirst()
            .orElseThrow();
  }

  /** A ghost of Ko Yose whose strength is known from {@code moves} of theirs. */
  private void measured(Path folder, int moves) throws Exception {
    desk.meter = new GhostMeter(folder, desk.engine);
    StringBuilder lines = new StringBuilder();
    for (int i = 0; i < moves; i++) {
      JSONArray costs = new JSONArray();
      for (int at = 0; at < 15; at++) costs.put(2 - 0.1 * at);
      lines
          .append(
              new JSONObject()
                  .put("game", String.valueOf(i % 12))
                  .put("move", 1 + i)
                  .put("player", i % 2 == 0 ? 0.9 : 1.5)
                  .put("ghost", costs)
                  .put("guessed", i % 5 < 3 ? "111111111111111" : "000000000000000")
                  .put("usual", i % 2 == 0)
                  .put("profile", "rank_3d"))
          .append('\n');
    }
    Files.writeString(
        folder.resolve("koyose-" + Integer.toHexString("ko yose".hashCode()) + ".jsonl"), lines);
  }

  private void openGhost() throws Exception {
    open();
    edt(
        () -> {
          tool.turnTo(0);
          tool.choosePlayer(desk.ghosts().players().join().get(0));
          return null;
        });
    until(() -> tool.ghost() != null);
  }

  @Test
  void whoGuessesMoreIsOnlySaidWhenItIsNotLuck(@TempDir Path folder) throws Exception {
    kifus();
    measured(folder, 240);
    openGhost();
    String said = edt(tool.sheet()::said);
    assertTrue(said.contains("Counted on 240 of their moves."), said);
    assertFalse(said.contains("Moves guessed"), said);
  }

  @Test
  void theGhostIsShownNextToThePlayersOwnNumbers(@TempDir Path folder) throws Exception {
    kifus();
    measured(folder, 480);
    openGhost();
    GhostSheet sheet = tool.sheet();
    assertEquals("Exactly as strong as Ko Yose", edt(sheet::headline));
    String said = edt(sheet::said);
    assertTrue(said.contains("Counted on 480 of their moves."), said);
    assertTrue(said.contains("12 games"), said);
    assertTrue(said.contains("Moves guessed: 3d 50%, Ghost 60%"), said);
    assertTrue(said.contains("Ko Yose 1.20, Ghost 1.20"), said);

    // Any opening, the last hundred games, and as strong as the user: each choice does something.
    edt(
        () -> {
          sheet.openingsChoice().pick(1);
          sheet.whoseChoice().pick(1);
          tool.playButton().doClick();
          return null;
        });
    String mine = desk.settings().rank().label();
    assertEquals("About as strong as " + mine, edt(sheet::headline), "no games of the user's here");
    assertFalse(desk.ghostPlayed.playsOpenings());
    assertEquals(
        desk.settings().rank().label(), desk.ghostPlayed.like().rank().label(), "nothing better");
    Ghost before = tool.ghost();
    edt(
        () -> {
          sheet.gamesChoice().pick(0);
          return null;
        });
    until(() -> tool.ghost() != null && tool.ghost() != before);
    assertEquals(100, edt(sheet::most));
  }

  @Test
  void withFewMovesKnownItSaysHowFarItIs(@TempDir Path folder) throws Exception {
    kifus();
    measured(folder, 40);
    openGhost();
    assertTrue(edt(tool.sheet()::said).contains("Looking at their moves: 40 of 100"));
    assertEquals("About as strong as 3d", edt(tool.sheet()::headline), "not known, so not claimed");
    assertEquals(
        2.0,
        edt(tool.sheet()::style).strength().reading().usual(),
        1e-9,
        "its rank is all there is");
  }

  @Test
  void countingMakesWayAndEndsWithItsGhost(@TempDir Path folder) throws Exception {
    kifus();
    measured(folder, 40);
    int[] asked = {0};
    StudyEngine counted =
        new StudyEngine(
            () ->
                new FakeEngine(
                    query -> {
                      asked[0]++;
                      return answer(query);
                    }));
    try {
      desk.meter = new GhostMeter(folder, counted);
      desk.live = true;
      openGhost();
      StudyEngine.Job counting = edt(tool::job);
      assertFalse(counting.isCancelled());
      assertEquals(0, asked[0], "a live game has the engine");
      edt(
          () -> {
            tool.pick();
            return null;
          });
      assertTrue(counting.isCancelled(), "nobody looks at this player any more");
    } finally {
      counted.close();
    }
  }

  @Test
  void whatWentWrongIsStillThereAfterALookAtTheGame(@TempDir Path folder) throws Exception {
    kifus();
    measured(folder, 40);
    StudyEngine broken =
        new StudyEngine(
            () -> {
              throw new IOException("no KataGo");
            });
    try {
      desk.meter = new GhostMeter(folder, broken);
      openGhost();
      until(() -> tool.notice().isShown());
      edt(
          () -> {
            tool.turnTo(1);
            tool.turnTo(0);
            return null;
          });
      assertTrue(edt(() -> tool.notice().isShown()));
    } finally {
      broken.close();
    }
  }

  @Test
  void withoutAnyCountingAGhostCanStillBeAsStrongAsTheUsersOwn(@TempDir Path folder)
      throws Exception {
    kifus();
    StringBuilder list = new StringBuilder();
    for (int i = 0; i < 6; i++) {
      Files.writeString(
          folder.resolve(i + ".sgf"),
          "(;GM[1]SZ[19]KM[7.5]PB[me]PW[you]BR[5d]WR[5d];B[pd];W[dp];B[pp];W[dd])");
      list.append(
              new JSONObject()
                  .put("id", String.valueOf(i))
                  .put("account", "me")
                  .put("date", "2026-12-0" + (i + 1))
                  .put("black", true)
                  .put("opponent", "you")
                  .put("result", "WON")
                  .put("moves", 4)
                  .put("rank", "5d")
                  .put("state", "OLDER")
                  .put("mistakes", new JSONArray())
                  .put("opened", false))
          .append('\n');
    }
    Files.writeString(folder.resolve("games.jsonl"), list);
    desk.myGames.close();
    desk.myGames = new MyGames(folder, new NoFox(), desk.engine);
    desk.myGames.follow("me");
    openGhost();
    edt(
        () -> {
          tool.sheet().whoseChoice().pick(1);
          return null;
        });
    until(() -> tool.sheet().headline().equals("About as strong as 5d"));
    desk.myGames.close();
  }

  @Test
  void aNameFindsAPlayer() throws Exception {
    kifus();
    open();
    edt(
        () -> {
          tool.pick();
          return null;
        });
    until(() -> tool.list().getComponentCount() == 1);
    assertEquals(0, edt(() -> found("nobody")));
    assertEquals(1, edt(() -> found(" yose")));
  }

  private int found(String name) {
    tool.search().setText(name);
    return tool.list().getComponentCount();
  }

  private static CoachSetupForm setupSheet(GhostStyle ghost, boolean wanted) throws Exception {
    CoachSetupContext context =
        new CoachSetupContext(
            false,
            7.5,
            9,
            new ClawdSetting(() -> null),
            CoachSetupContext.withGhost(ghost),
            wanted);
    return edt(
        () -> {
          CoachSetupForm form = new CoachSetupForm((key, fallback) -> fallback, context, () -> {});
          form.restore(HumanSlTrainingConfig.builder().build(), false);
          return form;
        });
  }

  @Test
  void afterAGameAgainstTheGhostACardSaysHowItEnded() throws Exception {
    Ghost ghost = new Ghost("", StudyRank.kyu(3), false, new PlayerHabits());
    int[] opened = {0};
    GhostHome home = edt(() -> new GhostHome(desk, () -> opened[0]++));
    desk.ghostGame = new GhostHome.Game(ghost, false, null);
    desk.taken = true;
    edt(
        () -> {
          home.look();
          return null;
        });
    assertFalse(home.card().isVisible(), "not while it is on");
    desk.ghostGame = new GhostHome.Game(ghost, false, true);
    edt(
        () -> {
          home.look();
          desk.ghostGame = null;
          home.look();
          return null;
        });
    assertFalse(home.card().isVisible(), "the AI Coach still has the board");
    desk.taken = false;
    edt(
        () -> {
          home.look();
          return null;
        });
    assertTrue(home.card().isVisible());
    assertEquals("You beat your ghost", home.card().title());
    assertEquals("white", desk.settings().text(HowHardTool.SIDE_KEY, ""));
    assertEquals(1, desk.settings().number("ghost-tab", 0), "the tool opens on this game");

    // A game that was given up has no result, and nothing is said.
    GhostHome other = edt(() -> new GhostHome(desk, () -> {}));
    desk.ghostGame = new GhostHome.Game(ghost, true, null);
    edt(
        () -> {
          other.look();
          desk.ghostGame = null;
          other.look();
          return null;
        });
    assertFalse(other.card().isVisible());
  }
}
