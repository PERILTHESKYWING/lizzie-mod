package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.analysis.MoveData;
import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.rules.Stone;
import featurecat.lizzie.rules.Zobrist;
import featurecat.lizzie.training.GrillPicker;
import featurecat.lizzie.training.GrillSession;
import featurecat.lizzie.training.GrillVerdict;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class GrillMeControllerTest {
  private static BoardData move(int x, int y, boolean blackPlayed, int number) {
    Stone[] stones = new Stone[19 * 19];
    java.util.Arrays.fill(stones, Stone.EMPTY);
    return BoardData.move(
        stones,
        new int[] {x, y},
        blackPlayed ? Stone.BLACK : Stone.WHITE,
        !blackPlayed,
        new Zobrist(),
        number,
        new int[19 * 19],
        0,
        0,
        50,
        0);
  }

  private static MoveData candidate(String move, int visits, double winrate, double lead) {
    MoveData data = new MoveData();
    data.coordinate = move;
    data.playouts = visits;
    data.winrate = winrate;
    data.scoreMean = lead;
    data.isKataData = true;
    return data;
  }

  private static void analyse(
      BoardData data, int visits, double winrate, double lead, MoveData... moves) {
    data.setPlayouts(visits);
    data.winrate = winrate;
    data.scoreMean = lead;
    data.isKataData = true;
    data.bestMoves = new ArrayList<>(List.of(moves));
  }

  /** A board of one game: Black Q16, White's blunder D4, Black C3. */
  static final class FakeHost implements GrillMeHost {
    final BoardHistoryNode root = new BoardHistoryNode(BoardData.empty(19, 19));
    BoardHistoryNode gameRoot = root;
    final BoardHistoryNode first;
    final BoardHistoryNode blunder;
    BoardHistoryNode current;
    boolean hidden;
    Boolean hints;
    int restored;
    int analysing;
    BoardMarks marks;
    final List<ProblemMoveEntry> white = new ArrayList<>();

    FakeHost() {
      first = root.add(new BoardHistoryNode(move(15, 3, true, 1)));
      blunder = first.add(new BoardHistoryNode(move(3, 15, false, 2)));
      blunder.add(new BoardHistoryNode(move(2, 16, true, 3)));
      current = root;
      white.add(new ProblemMoveEntry(false, 2, "D4", 24, 8.5, true, 800, false, 4));
    }

    @Override
    public BoardHistoryNode root() {
      return gameRoot;
    }

    @Override
    public BoardHistoryNode current() {
      return current;
    }

    @Override
    public void show(BoardHistoryNode node) {
      current = node;
    }

    @Override
    public BoardHistoryNode play(int x, int y) {
      for (BoardHistoryNode child : current.getVariations()) {
        int[] last = child.getData().lastMove.get();
        if (last[0] == x && last[1] == y) {
          current = child;
          return current;
        }
      }
      BoardData data = current.getData();
      BoardHistoryNode node =
          new BoardHistoryNode(move(x, y, data.blackToPlay, data.moveNumber + 1));
      current.variations.add(node);
      current.setPreviousForChild(node);
      current = node;
      return current;
    }

    @Override
    public boolean occupied(int x, int y) {
      return false;
    }

    @Override
    public void remove(BoardHistoryNode variation) {
      BoardHistoryNode parent = variation.previous().get();
      if (current == variation) current = parent;
      parent.deleteChild(parent.indexOfNode(variation));
    }

    @Override
    public Optional<int[]> boardPoint(int screenX, int screenY) {
      return Optional.of(new int[] {screenX, screenY});
    }

    @Override
    public int boardWidth() {
      return 19;
    }

    @Override
    public int boardHeight() {
      return 19;
    }

    @Override
    public ProblemListSnapshot problems() {
      return new ProblemListSnapshot(ProblemListMetric.WINRATE_LOSS, List.of(), white, 3, 3, false);
    }

    @Override
    public String playerName(boolean black) {
      return black ? "Ke Jie" : "";
    }

    @Override
    public boolean engineReady() {
      return true;
    }

    @Override
    public void keepAnalysing() {
      analysing++;
    }

    @Override
    public void hideAnalysis() {
      hidden = true;
    }

    @Override
    public void restoreAnalysis() {
      hidden = false;
      restored++;
    }

    @Override
    public void showHints(boolean shown) {
      hints = shown;
    }

    @Override
    public void setMarks(BoardMarks value) {
      marks = value;
    }

    @Override
    public void refreshBoard() {}

    @Override
    public void relayout() {}

    @Override
    public boolean coachActive() {
      return false;
    }

    @Override
    public void analyseGame() {}
  }

  private long now;

  private GrillMeController controller(FakeHost host) {
    return new GrillMeController(host, () -> now);
  }

  /** White to play after Q16: KataGo prefers Q4 and also looked hard at R4. */
  static void analysePuzzle(FakeHost host) {
    analyse(
        host.first.getData(),
        1000,
        48,
        -1.0,
        candidate("Q4", 600, 48, -1.0),
        candidate("R4", 300, 46.8, -1.3));
  }

  @Test
  void aRoundShowsThePositionBeforeTheBlunderWithAnalysisHidden() {
    FakeHost host = new FakeHost();
    GrillMeController controller = controller(host);
    assertTrue(controller.open());
    assertEquals(GrillMeController.Phase.SETUP, controller.phase());
    assertTrue(controller.start(GrillPicker.Side.WHITE));
    assertEquals(GrillMeController.Phase.ANSWERING, controller.phase());
    assertSame(host.first, host.current);
    assertTrue(host.hidden);
    assertSame(controller.marks(), host.marks);
    assertEquals(3, controller.marks().gameMove()[0], "D4 is crossed out");
  }

  @Test
  void noRoundWithoutBlundersForTheSide() {
    FakeHost host = new FakeHost();
    GrillMeController controller = controller(host);
    controller.open();
    assertFalse(controller.start(GrillPicker.Side.BLACK));
    assertEquals(GrillMeController.Phase.SETUP, controller.phase());
    assertFalse(host.hidden);
  }

  @Test
  void theEnginesMoveIsJudgedAtOnceAndScores() {
    FakeHost host = new FakeHost();
    analysePuzzle(host);
    GrillMeController controller = controller(host);
    controller.start(GrillPicker.Side.WHITE);
    int[] q4 = Board.convertNameToCoordinates("Q4", 19);
    assertTrue(controller.boardClicked(q4[0], q4[1]));
    assertEquals(GrillMeController.Phase.JUDGED, controller.phase());
    assertEquals(GrillVerdict.PERFECT, controller.grade().verdict());
    assertEquals(100, controller.session().score());
  }

  @Test
  void aMoveTheSearchHardlyLookedAtWaitsForItsOwnSearch() {
    FakeHost host = new FakeHost();
    analysePuzzle(host);
    GrillMeController controller = controller(host);
    controller.start(GrillPicker.Side.WHITE);
    int[] k10 = Board.convertNameToCoordinates("K10", 19);
    controller.boardClicked(k10[0], k10[1]);
    assertEquals(GrillMeController.Phase.CHECKING, controller.phase());
    assertTrue(host.analysing >= 2, "the engine keeps analysing the answer");
    BoardHistoryNode answer = host.current;
    assertSame(host.first, answer.previous().get());
    // Black, to play after K10, has 54.5%: White kept 45.5%, 2.5 below the best 48%.
    analyse(answer.getData(), 300, 54.5, 1.6);
    now += 500;
    controller.tick();
    assertEquals(GrillMeController.Phase.CHECKING, controller.phase(), "below the target");
    analyse(answer.getData(), 1000, 54.5, 1.6);
    now += 500;
    controller.tick();
    assertEquals(GrillMeController.Phase.JUDGED, controller.phase());
    assertEquals(2.5, controller.grade().winrateLoss(), 1e-9);
    assertEquals(GrillVerdict.GREAT, controller.grade().verdict());
    assertEquals("Q4", controller.grade().bestMove());
  }

  @Test
  void theGameMoveNeedsNoEngine() {
    FakeHost host = new FakeHost();
    GrillMeController controller = controller(host);
    controller.start(GrillPicker.Side.WHITE);
    controller.boardClicked(3, 15);
    assertEquals(GrillMeController.Phase.JUDGED, controller.phase());
    assertTrue(controller.grade().gameMove());
    assertSame(host.blunder, host.current, "the game's own node, not a new variation");
  }

  @Test
  void anEngineThatNeverSearchesIsReported() {
    FakeHost host = new FakeHost();
    GrillMeController controller = controller(host);
    controller.start(GrillPicker.Side.WHITE);
    controller.boardClicked(9, 9);
    now += 30_000;
    controller.tick();
    assertEquals(GrillMeController.Phase.NO_ENGINE, controller.phase());
    controller.retry();
    assertEquals(GrillMeController.Phase.ANSWERING, controller.phase());
    assertSame(host.first, host.current);
  }

  @Test
  void endingTheRoundRemovesTriedVariationsAndRestoresTheDisplay() {
    FakeHost host = new FakeHost();
    analysePuzzle(host);
    GrillMeController controller = controller(host);
    controller.start(GrillPicker.Side.WHITE);
    controller.boardClicked(9, 9);
    assertEquals(2, host.first.numberOfChildren());
    controller.skip();
    assertEquals(GrillMeController.Phase.SUMMARY, controller.phase());
    assertEquals(1, host.first.numberOfChildren(), "only the game's move is left");
    assertSame(host.blunder, host.first.getVariations().get(0));
    assertFalse(host.hidden);
    assertNull(host.marks);
    assertEquals(GrillSession.Outcome.SKIPPED, controller.session().entries().get(0).outcome());
    assertFalse(controller.ownsBoard());
    controller.close();
    assertEquals(GrillMeController.Phase.CLOSED, controller.phase());
    assertEquals(1, host.restored, "restored once");
  }

  @Test
  void aHintMarksTheAreaAndHalvesThePoints() {
    FakeHost host = new FakeHost();
    analysePuzzle(host);
    GrillMeController controller = controller(host);
    controller.start(GrillPicker.Side.WHITE);
    controller.hint();
    assertTrue(controller.session().current().hinted());
    assertEquals(8, CoachBoardMarks.areaOf(15, 15, 19, 19));
    int[] area = controller.marks().area();
    assertEquals(13, area[0], "the lower right third holds Q4");
    int[] q4 = Board.convertNameToCoordinates("Q4", 19);
    controller.boardClicked(q4[0], q4[1]);
    assertEquals(50, controller.session().score());
    assertNull(controller.marks().area(), "the hint area goes once the answer is graded");
    controller.retry();
    assertEquals(13, controller.marks().area()[0], "a retry of a hinted puzzle shows it again");
  }

  @Test
  void clicksOutsideARoundAreLeftToTheBoard() {
    FakeHost host = new FakeHost();
    GrillMeController controller = controller(host);
    assertFalse(controller.boardClicked(1, 1));
    controller.open();
    assertFalse(controller.boardClicked(1, 1), "choosing a player does not own the board");
  }

  @Test
  void openingAnotherGameEndsTheRound() {
    FakeHost host = new FakeHost();
    GrillMeController controller = controller(host);
    controller.start(GrillPicker.Side.WHITE);
    host.gameRoot = new BoardHistoryNode(BoardData.empty(19, 19));
    host.current = host.gameRoot;
    controller.tick();
    assertEquals(GrillMeController.Phase.CLOSED, controller.phase());
    assertEquals(1, host.restored);
    assertNull(host.marks);
  }

  @Test
  void theEnginesHintsStayHiddenUnlessThePlayerTurnsThemOn() {
    FakeHost host = new FakeHost();
    GrillMeController controller = controller(host);
    controller.start(GrillPicker.Side.WHITE);
    assertEquals(Boolean.FALSE, host.hints, "winrate, graph and candidates hidden by default");

    controller.setHints(true);
    assertEquals(Boolean.TRUE, host.hints);
    controller.close();

    FakeHost next = new FakeHost();
    GrillMeController withHints = controller(next);
    withHints.setHints(true);
    assertNull(next.hints, "nothing changes before a round");
    withHints.start(GrillPicker.Side.WHITE);
    assertEquals(Boolean.TRUE, next.hints);
  }

  /** Q4 is best and KataGo expects Black R6, then White O3. */
  private static void analyseWithLine(FakeHost host) {
    MoveData q4 = candidate("Q4", 600, 48, -1.0);
    q4.variation = new ArrayList<>(List.of("Q4", "R6", "O3", "pass", "K10"));
    analyse(host.first.getData(), 1000, 48, -1.0, q4, candidate("R4", 300, 46.8, -1.3));
  }

  @Test
  void theFollowUpPlaysTheEnginesLineOneNumberedStoneAtATime() {
    FakeHost host = new FakeHost();
    analyseWithLine(host);
    GrillMeController controller = controller(host);
    controller.start(GrillPicker.Side.WHITE);
    int[] q4 = Board.convertNameToCoordinates("Q4", 19);
    controller.boardClicked(q4[0], q4[1]);
    assertEquals(List.of("Q4", "R6", "O3"), controller.followUpMoves(), "stops at the pass");
    assertTrue(controller.followUpKnown());

    controller.followUp();
    assertTrue(controller.followingUp());
    assertSame(host.first, host.current, "starts from the puzzle");
    for (int i = 1; i <= 3; i++) {
      controller.tick();
      assertEquals(i, controller.marks().sequence().size());
      now += GrillMeController.FOLLOW_UP_STEP_MILLIS;
    }
    assertFalse(controller.followingUp());
    int[] o3 = Board.convertNameToCoordinates("O3", 19);
    assertEquals(o3[0], host.current.getData().lastMove.get()[0]);
    assertEquals(o3[1], host.current.getData().lastMove.get()[1]);

    controller.close();
    assertEquals(1, host.first.getVariations().size(), "the played-out line goes with the round");
    assertNull(host.marks);
  }

  @Test
  void theFollowUpBeforeAnyAnswerGivesThePuzzleUp() {
    FakeHost host = new FakeHost();
    analyseWithLine(host);
    GrillMeController controller = controller(host);
    controller.start(GrillPicker.Side.WHITE);
    controller.followUp();
    assertTrue(controller.revealed(), "it shows the engine's move, so no points");
    assertTrue(controller.followingUp());
  }

  @Test
  void theFollowUpStopsWhenThePlayerLooksElsewhere() {
    FakeHost host = new FakeHost();
    analyseWithLine(host);
    GrillMeController controller = controller(host);
    controller.start(GrillPicker.Side.WHITE);
    int[] q4 = Board.convertNameToCoordinates("Q4", 19);
    controller.boardClicked(q4[0], q4[1]);
    controller.followUp();
    controller.tick();
    host.current = host.root;
    now += GrillMeController.FOLLOW_UP_STEP_MILLIS;
    controller.tick();
    assertFalse(controller.followingUp());
    assertEquals(1, controller.marks().sequence().size());
  }
}
