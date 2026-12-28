package featurecat.lizzie.gui;

import featurecat.lizzie.analysis.MoveData;
import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.training.GameTreePosition;
import featurecat.lizzie.training.GrillCheck;
import featurecat.lizzie.training.GrillFight;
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
    /** In a fight: the engine's reply is played and its search shows whether the fight goes on. */
    REPLYING,
    /** The round is over: the results. */
    SUMMARY
  }

  /** At most this many moves of the engine's line are played out by {@link #followUp}. */
  static final int FOLLOW_UP_MOVES = 10;

  /** The time between two moves of the follow-up. */
  static final long FOLLOW_UP_STEP_MILLIS = 650;

  /** In a fight, the engine replies this long after a good answer, so its verdict can be seen. */
  static final long FIGHT_PAUSE_MILLIS = 1400;

  /** Without an engine the round says so after this long; one may be about to be switched. */
  static final long ENGINE_OFF_MILLIS = 2_000;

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

  /** When the puzzle was shown, and how long the player thought about the first answer. */
  private long askedAt;

  private long thoughtFor;
  private boolean firstAnswer;

  private long answeredAt;
  private long gainedAt;
  private int marksVersion;
  private boolean marksShown;
  private boolean revealed;
  private boolean hints;
  private List<int[]> followLine = List.of();
  private int followShown;
  private boolean following;
  private long followAt;
  private BoardHistoryNode followNode;

  /** The fight's position when the player is past its first move, else null (the puzzle). */
  private BoardHistoryNode stepNode;

  private GrillPuzzle stepPuzzle;
  private int fightMove = 1;
  private boolean stepHinted;
  private String pendingReply;
  private long fightPauseAt = -1;
  private BoardHistoryNode replyNode;
  private int[] replyPoint;
  private String replyMove;

  /** The fight's ground, which says whether the engine's next move is still part of it. */
  private GrillFight.Area fightArea;

  /** Whether the fight was played out to where the engine's moves leave it. */
  private boolean fightOver;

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
        || phase == Phase.NO_ENGINE
        || phase == Phase.REPLYING;
  }

  /** Which move of the fight the player is on: 1 for the puzzle's own move. */
  int fightMove() {
    return fightMove;
  }

  /** The engine's last reply in the fight, as "Q16", or null on the puzzle's own move. */
  String replyMove() {
    return replyMove;
  }

  /** Whether the engine is about to reply to a good answer, so the fight goes on. */
  boolean fightGoesOn() {
    return phase == Phase.JUDGED && pendingReply != null;
  }

  /** The point of the engine's coming reply while {@link #fightGoesOn}, else null. */
  int[] pendingReplyPoint() {
    if (!fightGoesOn()) {
      return null;
    }
    int[] point = Board.convertNameToCoordinates(pendingReply, host.boardHeight());
    return onBoard(point) ? point : null;
  }

  /**
   * Whether the player has just played a fight out to its end (more than its first move, every move
   * found), and the board numbers the whole fight.
   */
  boolean fightWon() {
    return fightOver && fightMove > 1 && phase == Phase.JUDGED;
  }

  /** What the player answers now: the blunder's puzzle, or the fight's next move. */
  GrillPuzzle puzzle() {
    if (stepPuzzle != null) {
      return stepPuzzle;
    }
    return session == null || session.current() == null ? null : session.current().puzzle();
  }

  /** The position the player answers in now. */
  private BoardHistoryNode positionNode() {
    return stepNode != null ? stepNode : puzzleNode;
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

  /** Rows of the board, for placing things over it. */
  int boardRows() {
    return host.boardHeight();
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
    if (host.gameOnBoard()) {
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

  /** Starts a round on mistakes another tool picked. */
  boolean start(List<GrillPuzzle> puzzles) {
    boolean black = puzzles.stream().anyMatch(GrillPuzzle::black);
    boolean white = puzzles.stream().anyMatch(puzzle -> !puzzle.black());
    GrillPicker.Side side =
        black && white
            ? GrillPicker.Side.BOTH
            : black ? GrillPicker.Side.BLACK : GrillPicker.Side.WHITE;
    return start(side, GrillPicker.pick(puzzles, side));
  }

  /** Starts a round on the puzzles of the last one not solved at the first try. */
  boolean retryMissed() {
    if (session == null) {
      return false;
    }
    if (start(session.side(), session.notSolvedFirstTry())) {
      return true;
    }
    session = null; // another game was opened since: its own blunders are up for choice
    phase = Phase.SETUP;
    return false;
  }

  private boolean start(GrillPicker.Side side, List<GrillPuzzle> puzzles) {
    BoardHistoryNode game = host.root();
    List<GrillPuzzle> there =
        puzzles.stream().filter(puzzle -> positionBefore(game, puzzle) != null).toList();
    if (there.isEmpty() || host.gameOnBoard()) {
      return false;
    }
    boolean wasOpen = isOpen();
    session = new GrillSession(side, there);
    root = game;
    host.hideAnalysis();
    host.showHints(hints);
    host.setMarks(marks);
    marksShown = true;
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
    BoardHistoryNode node = positionNode();
    if (phase != Phase.ANSWERING || session == null || node == null) {
      return;
    }
    if (host.current() != node) {
      host.show(node);
      return;
    }
    if (host.occupied(x, y)) {
      return;
    }
    List<BoardHistoryNode> existing = new ArrayList<>(node.getVariations());
    BoardHistoryNode after = host.play(x, y);
    if (after == null
        || after.previous().orElse(null) != node
        || !isMoveAt(after.getData(), x, y)) {
      host.show(node); // an illegal move, such as a ko or suicide
      return;
    }
    if (!existing.contains(after) && !insideAdded(node)) {
      added.add(after);
    }
    answerNode = after;
    answerPoint = new int[] {x, y};
    answerMove = Board.convertCoordinatesToName(x, y);
    before = position(node.getData());
    if (firstAnswer) {
      thoughtFor = clock.getAsLong() - askedAt;
    }
    GrillPuzzle puzzle = puzzle();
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
    if (isOpen() && host.gameOnBoard()) {
      close();
      return;
    }
    if (!ownsBoard()) {
      return;
    }
    if (host.root() != root || !GameTreePosition.isAttached(puzzleNode, root)) {
      close();
      return;
    }
    if (following) {
      stepFollowUp(clock.getAsLong());
    }
    if (fightGoesOn() && clock.getAsLong() - fightPauseAt >= FIGHT_PAUSE_MILLIS) {
      reply();
    }
    if (phase == Phase.REPLYING && host.current() == replyNode) {
      GrillCheck.State state = searched(replyNode);
      if (state == GrillCheck.State.READY) {
        afterReply();
      } else if (state == GrillCheck.State.NO_ENGINE) {
        phase = Phase.JUDGED; // the fight ends where it stands
      }
    }
    if (phase == Phase.CHECKING && host.current() == answerNode) {
      GrillCheck.State state = searched(answerNode);
      if (state == GrillCheck.State.READY) {
        GrillJudge.Position after = position(answerNode.getData());
        judged(GrillJudge.fromSearchAfter(before, puzzle(), answerMove, after));
      } else if (state == GrillCheck.State.NO_ENGINE) {
        phase = Phase.NO_ENGINE;
      }
    }
    boolean elsewhere = away() && host.current() != followNode;
    if (elsewhere == marksShown) {
      marksShown = !elsewhere; // they belong to the round's position, not to others of the game
      host.setMarks(marksShown ? marks : null);
      marksVersion = -1;
    }
    if (marks.version() != marksVersion) {
      marksVersion = marks.version();
      host.refreshBoard();
    }
  }

  /** How far the search of {@code node} is, which the round waits for. */
  private GrillCheck.State searched(BoardHistoryNode node) {
    int now = node.getData().getPlayouts();
    long time = clock.getAsLong();
    if (now > visits) {
      visits = now;
      gainedAt = time;
    }
    GrillCheck.State state = GrillCheck.state(visits, target, time - answeredAt, time - gainedAt);
    boolean hopeless =
        state == GrillCheck.State.WAITING
            && time - answeredAt >= ENGINE_OFF_MILLIS
            && host.engineOff();
    return hopeless ? GrillCheck.State.NO_ENGINE : state;
  }

  private void judged(GrillGrade value) {
    grade = value;
    if (firstAnswer && fightMove <= 1) {
      firstAnswer = false;
      host.answered(puzzleNode, value, thoughtFor);
    }
    award = fightMove > 1 ? session.fightMove(value, stepHinted) : session.answer(value);
    phase = Phase.JUDGED;
    marks.showArea(null);
    marks.showAnswer(answerPoint, GrillMeStyle.verdictColor(value.verdict(), value.gameMove()));
    if (value.verdict().solved() && !value.playedBest()) {
      showBestOnBoard();
    }
    if (value.verdict().solved() && !value.gameMove() && answerPoint != null) {
      fightArea =
          (fightMove == 1 ? seedFightArea() : fightArea).with(answerPoint, stones(answerNode));
    }
    pendingReply = fightReply(value);
    fightPauseAt = pendingReply == null ? -1 : clock.getAsLong();
    if (pendingReply == null && fightMove > 1 && value.verdict().solved()) {
      endFight(answerNode); // the engine turns elsewhere after this answer
    }
    host.refreshBoard();
  }

  /**
   * Where the fight starts: the game's blunder, the engine's move instead of it, and the groups
   * either touches.
   */
  private GrillFight.Area seedFightArea() {
    GrillFight.Stones stones = stones(puzzleNode);
    GrillFight.Area area = GrillFight.Area.empty(host.boardWidth(), host.boardHeight());
    GrillPuzzle puzzle = session.current().puzzle();
    area = area.with(Board.convertNameToCoordinates(puzzle.gameMove(), host.boardHeight()), stones);
    String best = bestMove();
    if (best != null) {
      area = area.with(Board.convertNameToCoordinates(best, host.boardHeight()), stones);
    }
    return area;
  }

  /** The stones of a position, for which groups the fight's moves touch. */
  private GrillFight.Stones stones(BoardHistoryNode node) {
    int width = host.boardWidth();
    int height = host.boardHeight();
    byte[] cells = new byte[width * height];
    featurecat.lizzie.rules.Stone[] stones = node == null ? null : node.getData().stones;
    if (stones != null) {
      for (int i = 0; i < cells.length && i < stones.length; i++) {
        featurecat.lizzie.rules.Stone stone = stones[i];
        cells[i] = (byte) (stone == null ? 0 : stone.isBlack() ? 1 : stone.isWhite() ? 2 : 0);
      }
    }
    return new GrillFight.Stones(width, height, cells);
  }

  /** The engine's line as board points; a pass or an unknown move is null. */
  private List<int[]> points(List<String> line) {
    List<int[]> points = new ArrayList<>();
    for (String move : line) {
      int[] point = Board.convertNameToCoordinates(move, host.boardHeight());
      points.add(onBoard(point) ? point : null);
    }
    return points;
  }

  /**
   * The fight is played out up to {@code last}: the board numbers every move of it from the
   * puzzle's position on, the way the engine shows a whole variation.
   */
  private void endFight(BoardHistoryNode last) {
    fightOver = true;
    List<int[]> moves = new ArrayList<>();
    for (BoardHistoryNode node = last;
        node != null && node != puzzleNode;
        node = node.previous().orElse(null)) {
      node.getData().lastMove.ifPresent(point -> moves.add(0, point));
    }
    marks.clear();
    marks.showSequence(moves, session.current().puzzle().black(), point -> stands(last, point));
  }

  /** Whether a stone is on {@code point} in {@code node}'s position: a line may take stones. */
  private boolean stands(BoardHistoryNode node, int[] point) {
    featurecat.lizzie.rules.Stone[] stones = node.getData().stones;
    int index = point[0] * host.boardHeight() + point[1];
    return index < stones.length && stones[index] != null && !stones[index].isEmpty();
  }

  /**
   * The engine's reply when the fight goes on after this answer: a good answer, a fight not yet at
   * its last move, and a reply that belongs to the fight. Null when the puzzle ends here.
   */
  private String fightReply(GrillGrade value) {
    if (!value.verdict().solved()
        || value.gameMove()
        || revealed
        || fightMove >= GrillFight.MAX_MOVES
        || answerNode == null) {
      return null;
    }
    BoardHistoryNode node = positionNode();
    GrillFight.Position after =
        answerNode.getData().getPlayouts() > 0
            ? GrillFight.Position.of(position(answerNode.getData()))
            : null;
    String reply = GrillFight.reply(after, lineOf(node, answerMove)).orElse(null);
    if (reply == null) {
      return null;
    }
    int[] point = Board.convertNameToCoordinates(reply, host.boardHeight());
    List<String> line = lineOf(answerNode, reply);
    if (line.isEmpty()) {
      List<String> answerLine = lineOf(node, answerMove);
      line = answerLine.size() >= 2 ? answerLine.subList(1, answerLine.size()) : List.of(reply);
    }
    return onBoard(point) && GrillFight.belongs(fightArea, points(line)) ? reply : null;
  }

  /** Plays the engine's reply in the fight; its search then shows whether the fight goes on. */
  void reply() {
    if (!fightGoesOn() || host.current() != answerNode) {
      return; // waits while the player looks at another position
    }
    int[] point = Board.convertNameToCoordinates(pendingReply, host.boardHeight());
    String move = pendingReply;
    pendingReply = null;
    fightPauseAt = -1;
    if (!onBoard(point) || host.occupied(point[0], point[1])) {
      return;
    }
    List<BoardHistoryNode> existing = new ArrayList<>(answerNode.getVariations());
    BoardHistoryNode after = host.play(point[0], point[1]);
    if (after == null
        || after.previous().orElse(null) != answerNode
        || !isMoveAt(after.getData(), point[0], point[1])) {
      host.show(answerNode);
      return;
    }
    if (!existing.contains(after) && !insideAdded(answerNode)) {
      added.add(after);
    }
    stopFollowUp();
    replyNode = after;
    replyPoint = point;
    replyMove = move;
    fightArea = fightArea.with(point, stones(after));
    phase = Phase.REPLYING;
    target = GrillCheck.targetVisits(before == null ? 0 : before.visits());
    visits = 0;
    answeredAt = clock.getAsLong();
    gainedAt = answeredAt;
    marks.clear();
    host.keepAnalysing();
    host.refreshBoard();
  }

  /**
   * The reply's position is searched: the player's next move, while the engine's best move there
   * still belongs to the fight, or the end of the fight.
   */
  private void afterReply() {
    GrillJudge.Position at = position(replyNode.getData());
    GrillFight.Position searched = GrillFight.Position.of(at);
    List<Boolean> belongs = new ArrayList<>();
    for (GrillFight.Candidate candidate : searched.candidates()) {
      List<String> line = lineOf(replyNode, candidate.move());
      belongs.add(
          GrillFight.belongs(fightArea, points(line.isEmpty() ? List.of(candidate.move()) : line)));
    }
    boolean goesOn =
        fightMove < GrillFight.MAX_MOVES
            && !belongs.isEmpty()
            && belongs.get(0)
            && GrillFight.urgent(searched.candidates(), belongs, searched.hasScore());
    Optional<GrillPuzzle> next =
        goesOn
            ? GrillFight.nextMove(
                searched, replyNode.getData().moveNumber + 1, session.current().puzzle().black())
            : Optional.empty();
    if (next.isEmpty()) {
      phase = Phase.JUDGED; // the fight is settled: the board shows the engine's reply
      endFight(replyNode);
      host.refreshBoard();
      return;
    }
    fightMove++;
    stepNode = replyNode;
    stepPuzzle = next.get();
    stepHinted = false;
    replyNode = null;
    answerNode = null;
    answerPoint = null;
    answerMove = null;
    grade = null;
    award = null;
    marks.clear();
    phase = Phase.ANSWERING;
    host.refreshBoard();
  }

  /** The engine's line from {@code node} that starts with {@code move}, or an empty list. */
  private static List<String> lineOf(BoardHistoryNode node, String move) {
    List<String> line = new ArrayList<>();
    List<MoveData> moves = node == null ? null : node.getData().bestMoves;
    if (moves == null || move == null) {
      return line;
    }
    try {
      for (MoveData data : new ArrayList<>(moves)) {
        if (data != null
            && data.coordinate != null
            && data.coordinate.trim().equalsIgnoreCase(move.trim())
            && data.variation != null) {
          line.addAll(data.variation);
          break;
        }
      }
    } catch (RuntimeException concurrentUpdate) {
      line.clear(); // the engine replaced the list meanwhile
    }
    return line;
  }

  private boolean onBoard(int[] point) {
    return point != null
        && point.length >= 2
        && point[0] >= 0
        && point[1] >= 0
        && point[0] < host.boardWidth()
        && point[1] < host.boardHeight();
  }

  /** Whether the board shows a position other than the one the round is at. */
  boolean away() {
    BoardHistoryNode expected = restingNode();
    return expected != null && host.current() != expected;
  }

  /** The position the round is at, which the board shows unless the player looks elsewhere. */
  private BoardHistoryNode restingNode() {
    switch (phase) {
      case ANSWERING:
        return positionNode();
      case REPLYING:
        return replyNode;
      case JUDGED:
        if (replyNode != null) {
          return replyNode; // the fight ended on the engine's reply
        }
        return answerNode != null ? answerNode : positionNode();
      case CHECKING:
      case NO_ENGINE:
        return answerNode != null ? answerNode : positionNode();
      default:
        return null;
    }
  }

  void backToPuzzle() {
    stopFollowUp();
    BoardHistoryNode expected = restingNode();
    if (expected != null) {
      host.show(expected);
    }
  }

  /** Another try at the same puzzle; only the first try scores. */
  void retry() {
    if (phase != Phase.JUDGED && phase != Phase.NO_ENGINE) {
      return;
    }
    stopFollowUp();
    resetFight();
    host.show(puzzleNode);
    answerNode = null;
    answerPoint = null;
    grade = null;
    award = null;
    marks.clear();
    showGameMove();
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
    if (fightMove > 1) {
      stepHinted = true;
    } else {
      session.hint();
    }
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
    BoardHistoryNode node = positionNode();
    return node != null
        && node.getData().getPlayouts() > 0
        && GrillVerdict.decided(position(node.getData()).bestWinrate());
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
    if (fightMove > 1 && phase == Phase.ANSWERING) {
      session.loseFight();
    }
    session.reveal();
    revealed = true;
    firstAnswer = false; // an answer given after this was read off the board
    pendingReply = null;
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
    BoardHistoryNode node = positionNode();
    if (node == null) {
      return null;
    }
    return position(node.getData()).best().map(GrillJudge.Candidate::move).orElse(null);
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

  /** Whether the hints of the engine (winrate, graph, candidates) show during the round. */
  boolean hints() {
    return hints;
  }

  /** Shows or hides the engine's hints, now and for later rounds. */
  void setHints(boolean value) {
    hints = value;
    if (ownsBoard()) {
      host.showHints(value);
      host.refreshBoard();
    }
  }

  /**
   * The engine's line from the puzzle position, starting with its move, as "Q16" names: what
   * happens after the best move. At most {@link #FOLLOW_UP_MOVES} moves; empty when unknown.
   */
  List<String> followUpMoves() {
    String best = bestMove();
    if (best == null || best.equalsIgnoreCase("pass") || positionNode() == null) {
      return List.of();
    }
    List<String> line = lineOf(positionNode(), best);
    if (line.isEmpty() || !line.get(0).trim().equalsIgnoreCase(best)) {
      line.add(0, best);
    }
    List<String> names = new ArrayList<>();
    for (String move : line) {
      String name = move == null ? "" : move.trim();
      int[] point = Board.convertNameToCoordinates(name, host.boardHeight());
      if (name.isEmpty()
          || name.equalsIgnoreCase("pass")
          || point == null
          || point.length < 2
          || point[0] < 0
          || point[1] < 0
          || point[0] >= host.boardWidth()
          || point[1] >= host.boardHeight()
          || names.size() >= FOLLOW_UP_MOVES) {
        break;
      }
      names.add(name);
    }
    return names;
  }

  /** Whether {@link #followUp} has a line to play. */
  boolean followUpKnown() {
    return ownsBoard()
        && phase != Phase.CHECKING
        && phase != Phase.REPLYING
        && !fightGoesOn()
        && !followUpMoves().isEmpty();
  }

  /** Whether the follow-up is being played out on the board. */
  boolean followingUp() {
    return following;
  }

  /**
   * Plays out the engine's line from the puzzle position, one move at a time with numbers on the
   * stones. It shows the engine's move, so before any answer it gives the puzzle up.
   */
  void followUp() {
    if (!ownsBoard() || session == null || phase == Phase.CHECKING || phase == Phase.REPLYING) {
      return;
    }
    List<int[]> line = new ArrayList<>();
    for (String move : followUpMoves()) {
      line.add(Board.convertNameToCoordinates(move, host.boardHeight()));
    }
    if (line.isEmpty()) {
      return;
    }
    if (!revealed && (grade == null || !grade.playedBest())) {
      reveal();
    }
    followLine = line;
    followShown = 0;
    following = true;
    followAt = clock.getAsLong() - FOLLOW_UP_STEP_MILLIS;
    followNode = positionNode();
    host.show(followNode);
    marks.showSequence(List.of(), puzzle().black());
    host.refreshBoard();
  }

  private void stepFollowUp(long time) {
    if (time - followAt < FOLLOW_UP_STEP_MILLIS) {
      return;
    }
    if (host.current() != followNode || followShown >= followLine.size()) {
      following = false;
      return;
    }
    int[] point = followLine.get(followShown);
    if (host.occupied(point[0], point[1])) {
      following = false;
      return;
    }
    List<BoardHistoryNode> existing = new ArrayList<>(followNode.getVariations());
    BoardHistoryNode after = host.play(point[0], point[1]);
    if (after == null
        || after.previous().orElse(null) != followNode
        || !isMoveAt(after.getData(), point[0], point[1])) {
      host.show(followNode); // the line no longer fits the board
      following = false;
      return;
    }
    if (!existing.contains(after) && !insideAdded(followNode)) {
      added.add(after);
    }
    followNode = after;
    followShown++;
    followAt = time;
    marks.showSequence(
        followLine.subList(0, followShown), puzzle().black(), stone -> stands(after, stone));
    if (followShown >= followLine.size()) {
      following = false;
    }
    host.refreshBoard();
  }

  /** Whether {@code node} lies in a variation Grill Me added, which goes with it at the end. */
  private boolean insideAdded(BoardHistoryNode node) {
    for (BoardHistoryNode at = node; at != null; at = at.previous().orElse(null)) {
      if (added.contains(at)) {
        return true;
      }
    }
    return false;
  }

  private void stopFollowUp() {
    following = false;
    followLine = List.of();
    followShown = 0;
    followNode = null;
    marks.showSequence(null, true);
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
    if (fightMove > 1 && phase == Phase.ANSWERING) {
      session.loseFight();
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
    stopFollowUp();
    boolean ran = ownsBoard();
    boolean played = host.gameOnBoard(); // a game goes on from the position on the board
    if (ran
        && !played
        && puzzleNode != null
        && GameTreePosition.isAttached(puzzleNode, host.root())) {
      host.show(puzzleNode);
    }
    for (BoardHistoryNode variation : added) {
      if (!played && GameTreePosition.isAttached(variation, host.root())) {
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
    resetFight();
  }

  private void resetFight() {
    stepNode = null;
    stepPuzzle = null;
    fightMove = 1;
    stepHinted = false;
    pendingReply = null;
    fightPauseAt = -1;
    replyNode = null;
    replyPoint = null;
    replyMove = null;
    fightArea = null;
    fightOver = false;
  }

  private void showGameMove() {
    GrillPuzzle puzzle = session == null ? null : session.current().puzzle();
    int[] game =
        puzzle == null
            ? null
            : Board.convertNameToCoordinates(puzzle.gameMove(), host.boardHeight());
    if (game != null && game.length >= 2 && game[0] >= 0) {
      marks.showGameMove(game);
    }
  }

  private void showPuzzle() {
    while (session != null && !session.finished()) {
      GrillPuzzle puzzle = session.current().puzzle();
      BoardHistoryNode node = positionBefore(root, puzzle);
      if (node != null) {
        stopFollowUp();
        resetFight();
        puzzleNode = node;
        answerNode = null;
        answerPoint = null;
        grade = null;
        award = null;
        revealed = false;
        marks.clear();
        showGameMove();
        phase = Phase.ANSWERING;
        askedAt = clock.getAsLong();
        firstAnswer = true;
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
