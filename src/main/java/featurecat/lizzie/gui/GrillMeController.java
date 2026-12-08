package featurecat.lizzie.gui;

import featurecat.lizzie.analysis.MoveData;
import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.training.GameTreePosition;
import featurecat.lizzie.training.GrillCheck;
import featurecat.lizzie.training.GrillGrade;
import featurecat.lizzie.training.GrillJudge;
import featurecat.lizzie.training.GrillPicker;
import featurecat.lizzie.training.GrillPuzzle;
import featurecat.lizzie.training.GrillSession;
import featurecat.lizzie.training.GrillVerdict;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.LongSupplier;

/**
 * Runs a Grill Me round on the main board: shows each blunder's position with the game's move
 * crossed out, takes the player's answer from a board click, waits for the engine where the answer
 * needs its own search, and records the judgement. Everything here runs on the event thread; the
 * panel calls {@link #tick} on a timer while a round runs.
 */
final class GrillMeController {
  enum Phase {
    /** Not open. */
    CLOSED,
    /** Open, choosing whose blunders to try. */
    SETUP,
    /** The puzzle position is shown and waits for a move. */
    ANSWERING,
    /** The answer is played; the engine searches the position after it. */
    CHECKING,
    /** The answer was judged, or the engine's move shown. */
    JUDGED,
    /** The engine did not search the answer. */
    NO_ENGINE,
    /** The round is over: the results. */
    SUMMARY
  }

  private final GrillMeHost host;
  private final LongSupplier clock;
  private final GrillBoardMarks marks = new GrillBoardMarks();
  private final List<BoardHistoryNode> added = new ArrayList<>();
  private Phase phase = Phase.CLOSED;
  private GrillSession session;
  private BoardHistoryNode root;
  private BoardHistoryNode puzzleNode;
  private BoardHistoryNode answerNode;
  private String answerMove;
  private int[] answerPoint;
  private GrillJudge.Position before;
  private GrillGrade grade;
  private GrillSession.Award award;
  private int target;
  private int visits;
  private long answeredAt;
  private long gainedAt;
  private int marksVersion;
  private boolean revealed;

  GrillMeController(GrillMeHost host) {
    this(host, System::currentTimeMillis);
  }

  GrillMeController(GrillMeHost host, LongSupplier clock) {
    this.host = host;
    this.clock = clock;
  }

  Phase phase() {
    return phase;
  }

  boolean isOpen() {
    return phase != Phase.CLOSED;
  }

  /** Whether a round is on the board, so board clicks are answers. */
  boolean ownsBoard() {
    return phase == Phase.ANSWERING
        || phase == Phase.CHECKING
        || phase == Phase.JUDGED
        || phase == Phase.NO_ENGINE;
  }

  GrillSession session() {
    return session;
  }

  GrillGrade grade() {
    return grade;
  }

  GrillSession.Award award() {
    return award;
  }

  boolean revealed() {
    return revealed;
  }

  GrillBoardMarks marks() {
    return marks;
  }

  /** Visits of the search of the answer so far, and the target. */
  int visits() {
    return visits;
  }

  int target() {
    return target;
  }

  String playerName(boolean black) {
    return host.playerName(black);
  }

  /** The game's blunders, ready to be picked from. */
  List<GrillPuzzle> blunders() {
    ProblemListSnapshot snapshot = host.problems();
    List<GrillPuzzle> puzzles = new ArrayList<>();
    if (snapshot == null) {
      return puzzles;
    }
    for (List<ProblemMoveEntry> side : List.of(snapshot.blackEntries, snapshot.whiteEntries)) {
      for (ProblemMoveEntry entry : side) {
        puzzles.add(
            new GrillPuzzle(
                entry.moveNumber,
                entry.isBlack,
                entry.coords,
                entry.winrateLossAbs,
                entry.hasScoreLoss ? entry.scoreLossAbs : Double.NaN));
      }
    }
    return puzzles;
  }

  /** Whether the game was analysed at all, so an empty list means "no blunders". */
  boolean gameAnalysed() {
    ProblemListSnapshot snapshot = host.problems();
    return snapshot != null && snapshot.analyzedMoves > 0;
  }

  boolean analysisRunning() {
    ProblemListSnapshot snapshot = host.problems();
    return snapshot != null && snapshot.analysisRunning;
  }

  /** Analyses the whole game, so that its blunders can be listed. */
  void analyseGame() {
    host.analyseGame();
  }

  /** Opens the panel on the choice of player. */
  boolean open() {
    if (host.coachActive()) {
      return false;
    }
    if (phase == Phase.CLOSED) {
      phase = Phase.SETUP;
      host.relayout();
    }
    return true;
  }

  /** Starts a round on {@code side}'s blunders; false when there are none. */
  boolean start(GrillPicker.Side side) {
    return start(side, GrillPicker.pick(blunders(), side));
  }

  /** Starts a round on the puzzles of the last one not solved at the first try. */
  boolean retryMissed() {
    if (session == null) {
      return false;
    }
    return start(session.side(), session.notSolvedFirstTry());
  }

  private boolean start(GrillPicker.Side side, List<GrillPuzzle> puzzles) {
    if (puzzles.isEmpty() || host.coachActive()) {
      return false;
    }
    boolean wasOpen = isOpen();
    session = new GrillSession(side, puzzles);
    root = host.root();
    host.hideAnalysis();
    host.setMarks(marks);
    phase = Phase.ANSWERING;
    if (!wasOpen) {
      host.relayout();
    }
    showPuzzle();
    return true;
  }

  /** A click on the board while a round runs; true when Grill Me took it. */
  boolean boardClicked(int screenX, int screenY) {
    if (!ownsBoard()) {
      return false;
    }
    if (phase != Phase.ANSWERING) {
      return true;
    }
    Optional<int[]> point = host.boardPoint(screenX, screenY);
    if (point.isEmpty()) {
      return true;
    }
    answer(point.get()[0], point.get()[1]);
    return true;
  }

  /** Plays the answer at board point x, y. */
  void answer(int x, int y) {
    if (phase != Phase.ANSWERING || session == null || puzzleNode == null) {
      return;
    }
    if (host.current() != puzzleNode) {
      host.show(puzzleNode);
      return;
    }
    if (host.occupied(x, y)) {
      return;
    }
    List<BoardHistoryNode> existing = new ArrayList<>(puzzleNode.getVariations());
    BoardHistoryNode after = host.play(x, y);
    if (after == null
        || after.previous().orElse(null) != puzzleNode
        || !isMoveAt(after.getData(), x, y)) {
      host.show(puzzleNode); // an illegal move, such as a ko or suicide
      return;
    }
    if (!existing.contains(after)) {
      added.add(after);
    }
    answerNode = after;
    answerPoint = new int[] {x, y};
    answerMove = Board.convertCoordinatesToName(x, y);
    before = position(puzzleNode.getData());
    GrillPuzzle puzzle = session.current().puzzle();
    Optional<GrillGrade> direct = GrillJudge.fromSearchBefore(before, puzzle, answerMove);
    if (direct.isPresent()) {
      judged(direct.get());
      return;
    }
    phase = Phase.CHECKING;
    target = GrillCheck.targetVisits(before.visits());
    visits = 0;
    answeredAt = clock.getAsLong();
    gainedAt = answeredAt;
    marks.showAnswer(answerPoint, GrillMeStyle.CHECKING);
    host.keepAnalysing();
    host.refreshBoard();
  }

  /** Called on a timer: follows the engine's search and notices when the board was changed. */
  void tick() {
    if (!ownsBoard()) {
      return;
    }
    if (host.coachActive()
        || host.root() != root
        || !GameTreePosition.isAttached(puzzleNode, root)) {
      close();
      return;
    }
    if (phase == Phase.CHECKING && host.current() == answerNode) {
      int now = answerNode.getData().getPlayouts();
      long time = clock.getAsLong();
      if (now > visits) {
        visits = now;
        gainedAt = time;
      }
      GrillCheck.State state = GrillCheck.state(visits, target, time - answeredAt, time - gainedAt);
      if (state == GrillCheck.State.READY) {
        GrillJudge.Position after = position(answerNode.getData());
        judged(GrillJudge.fromSearchAfter(before, session.current().puzzle(), answerMove, after));
      } else if (state == GrillCheck.State.NO_ENGINE) {
        phase = Phase.NO_ENGINE;
      }
    }
    if (marks.version() != marksVersion) {
      marksVersion = marks.version();
      host.refreshBoard();
    }
  }

  private void judged(GrillGrade value) {
    grade = value;
    award = session.answer(value);
    phase = Phase.JUDGED;
    marks.showArea(null);
    marks.showAnswer(answerPoint, GrillMeStyle.verdictColor(value.verdict(), value.gameMove()));
    if (value.verdict().solved() && !value.playedBest()) {
      showBestOnBoard();
    }
    host.refreshBoard();
  }

  /** Whether the board shows a position other than the one the round is at. */
  boolean away() {
    BoardHistoryNode expected =
        phase == Phase.ANSWERING
            ? puzzleNode
            : phase == Phase.CHECKING || phase == Phase.JUDGED || phase == Phase.NO_ENGINE
                ? (answerNode != null ? answerNode : puzzleNode)
                : null;
    return expected != null && host.current() != expected;
  }

  void backToPuzzle() {
    if (phase == Phase.ANSWERING) {
      host.show(puzzleNode);
    } else if (ownsBoard()) {
      host.show(answerNode != null ? answerNode : puzzleNode);
    }
  }

  /** Another try at the same puzzle; only the first try scores. */
  void retry() {
    if (phase != Phase.JUDGED && phase != Phase.NO_ENGINE) {
      return;
    }
    host.show(puzzleNode);
    answerNode = null;
    answerPoint = null;
    grade = null;
    award = null;
    marks.clearAnswer();
    if (revealed) {
      showBestOnBoard();
    } else if (session.current() != null && session.current().hinted()) {
      showHintArea();
    }
    phase = Phase.ANSWERING;
    host.refreshBoard();
  }

  /** Checks the answer again after the engine was started. */
  void checkAgain() {
    if (phase != Phase.NO_ENGINE) {
      return;
    }
    host.show(answerNode);
    host.keepAnalysing();
    phase = Phase.CHECKING;
    answeredAt = clock.getAsLong();
    gainedAt = answeredAt;
  }

  /** Marks the area of the engine's move; the first try then earns half the points. */
  void hint() {
    if (phase != Phase.ANSWERING || session == null) {
      return;
    }
    int[] best = bestPoint();
    if (best == null) {
      return;
    }
    session.hint();
    showHintArea();
    host.refreshBoard();
  }

  private void showHintArea() {
    int[] best = bestPoint();
    if (best != null) {
      int area = CoachBoardMarks.areaOf(best[0], best[1], host.boardWidth(), host.boardHeight());
      marks.showArea(CoachBoardMarks.areaBounds(area, host.boardWidth(), host.boardHeight()));
    }
  }

  /** The board image of the current theme, or null. */
  java.awt.image.BufferedImage boardTexture() {
    return host.boardTexture();
  }

  /** Whether the puzzle position is decided, so losses there read in points. */
  boolean decided() {
    return puzzleNode != null
        && puzzleNode.getData().getPlayouts() > 0
        && GrillVerdict.decided(position(puzzleNode.getData()).bestWinrate());
  }

  /** Whether the engine's move in the puzzle position is known, for a hint or to show it. */
  boolean bestKnown() {
    return bestPoint() != null;
  }

  /** Shows the engine's move. Before any answer this gives the puzzle up. */
  void reveal() {
    if (!ownsBoard() || session == null) {
      return;
    }
    session.reveal();
    revealed = true;
    if (phase == Phase.ANSWERING || phase == Phase.NO_ENGINE) {
      phase = Phase.JUDGED;
    }
    marks.showArea(null);
    showBestOnBoard();
    host.refreshBoard();
  }

  /** The engine's move in the puzzle position, as "Q16", or null. */
  String bestMove() {
    if (grade != null && grade.bestMove() != null) {
      return grade.bestMove();
    }
    if (puzzleNode == null) {
      return null;
    }
    return position(puzzleNode.getData()).best().map(GrillJudge.Candidate::move).orElse(null);
  }

  private int[] bestPoint() {
    String move = bestMove();
    if (move == null || move.equalsIgnoreCase("pass")) {
      return null;
    }
    int[] point = Board.convertNameToCoordinates(move, host.boardHeight());
    return point != null && point.length >= 2 && point[0] >= 0 && point[1] >= 0 ? point : null;
  }

  private void showBestOnBoard() {
    int[] best = bestPoint();
    if (best != null) {
      marks.showBest(best);
    }
  }

  void next() {
    if (session == null || !ownsBoard()) {
      return;
    }
    if (session.next()) {
      showPuzzle();
    } else {
      finish();
    }
  }

  void skip() {
    if (session == null || !ownsBoard()) {
      return;
    }
    session.skip();
    if (session.finished()) {
      finish();
    } else {
      showPuzzle();
    }
  }

  /** Ends the round and shows the results. */
  void finish() {
    if (session == null) {
      return;
    }
    session.finish();
    cleanUp();
    phase = Phase.SUMMARY;
  }

  /** Leaves Grill Me: the board and the analysis display are put back. */
  void close() {
    if (phase == Phase.CLOSED) {
      return;
    }
    cleanUp();
    phase = Phase.CLOSED;
    session = null;
    host.relayout();
  }

  private void cleanUp() {
    boolean ran = ownsBoard();
    if (ran && puzzleNode != null && GameTreePosition.isAttached(puzzleNode, host.root())) {
      host.show(puzzleNode);
    }
    for (BoardHistoryNode variation : added) {
      if (GameTreePosition.isAttached(variation, host.root())) {
        host.remove(variation);
      }
    }
    added.clear();
    marks.clear();
    if (ran) {
      host.setMarks(null);
      host.restoreAnalysis();
      host.refreshBoard();
    }
    answerNode = null;
    puzzleNode = null;
  }

  private void showPuzzle() {
    while (session != null && !session.finished()) {
      GrillPuzzle puzzle = session.current().puzzle();
      BoardHistoryNode node = positionBefore(root, puzzle);
      if (node != null) {
        puzzleNode = node;
        answerNode = null;
        answerPoint = null;
        grade = null;
        award = null;
        revealed = false;
        marks.clear();
        int[] game = Board.convertNameToCoordinates(puzzle.gameMove(), host.boardHeight());
        if (game != null && game.length >= 2 && game[0] >= 0) {
          marks.showGameMove(game);
        }
        phase = Phase.ANSWERING;
        host.show(node);
        host.keepAnalysing();
        host.refreshBoard();
        return;
      }
      session.skip(); // the game's moves changed since the list was made
    }
    finish();
  }

  /** The main-line position before the puzzle's blunder, or null when the game no longer has it. */
  static BoardHistoryNode positionBefore(BoardHistoryNode root, GrillPuzzle puzzle) {
    BoardHistoryNode node = root;
    while (node != null) {
      Optional<BoardHistoryNode> next = node.next();
      if (next.isEmpty()) {
        return null;
      }
      BoardData data = next.get().getData();
      if (data.moveNumber == puzzle.moveNumber()) {
        boolean sameMove =
            data.isMoveNode()
                && data.lastMove.isPresent()
                && Board.convertCoordinatesToName(data.lastMove.get()[0], data.lastMove.get()[1])
                    .equalsIgnoreCase(puzzle.gameMove());
        return sameMove ? node : null;
      }
      if (data.moveNumber > puzzle.moveNumber()) {
        return null;
      }
      node = next.get();
    }
    return null;
  }

  private static boolean isMoveAt(BoardData data, int x, int y) {
    return data.isMoveNode()
        && data.lastMove.isPresent()
        && data.lastMove.get()[0] == x
        && data.lastMove.get()[1] == y;
  }

  /** The engine's analysis of a position, from the side of the player to move. */
  static GrillJudge.Position position(BoardData data) {
    List<GrillJudge.Candidate> candidates = new ArrayList<>();
    List<MoveData> moves = data.bestMoves;
    if (moves != null) {
      try {
        for (MoveData move : new ArrayList<>(moves)) {
          if (move != null && move.coordinate != null && move.playouts > 0) {
            candidates.add(
                new GrillJudge.Candidate(
                    move.coordinate.trim(),
                    move.playouts,
                    move.winrate,
                    lead(move.scoreMean, move.scoreMeanIsBlackPerspective, data.blackToPlay)));
          }
        }
      } catch (RuntimeException concurrentUpdate) {
        candidates.clear(); // the engine replaced the list meanwhile; judge by the root alone
      }
    }
    return new GrillJudge.Position(
        data.getPlayouts(),
        data.winrate,
        lead(data.scoreMean, data.scoreMeanIsBlackPerspective, data.blackToPlay),
        data.isKataData,
        candidates);
  }

  private static double lead(double scoreMean, boolean blackPerspective, boolean blackToPlay) {
    return blackPerspective && !blackToPlay ? -scoreMean : scoreMean;
  }
}
