package featurecat.lizzie.gui;

import featurecat.lizzie.phoneapp.JsNode;
import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.training.GrillGrade;
import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.json.JSONArray;
import org.json.JSONObject;
import org.teavm.jso.JSObject;
import org.teavm.jso.canvas.CanvasRenderingContext2D;

/** The page's game and its board, as the desktop's training code sees them. */
public final class PhoneBoard implements GrillMeHost {
  /** What the page does for the training code. */
  public interface Page extends JSObject {
    JsNode root();

    JsNode current();

    void show(JsNode node);

    /** Plays a stone for the side to move; the node shown afterwards. */
    JsNode play(int point);

    void remove(JsNode node);

    /** The moves of the problem list: [{number, black, move, winrate, points}]. */
    String problems();

    void keepAnalysing();

    /** Analyses the game with so many visits a move or more, or asks how many when it is 0. */
    void analyse(int visits);

    boolean analysing();

    /** Hides what gives the answer away, except the hints when they are wanted. */
    void hide(boolean hidden, boolean hints);

    void refresh();

    /** The name of a player of the game, or "". */
    String player(boolean black);

    /** The panel came, went or has another title. */
    void relayout();
  }

  private final Page page;
  private BoardMarks marks;
  private boolean hidden;
  private boolean hints;

  PhoneBoard(Page page) {
    this.page = page;
  }

  /** The game on the board is another one, or its board has another size. */
  static void size(int size) {
    Board.boardWidth = size;
    Board.boardHeight = size;
  }

  @Override
  public BoardHistoryNode root() {
    return BoardHistoryNode.of(page.root());
  }

  @Override
  public BoardHistoryNode current() {
    return BoardHistoryNode.of(page.current());
  }

  @Override
  public void show(BoardHistoryNode node) {
    if (node != null && node != current()) page.show(node.js());
  }

  @Override
  public BoardHistoryNode play(int x, int y) {
    return BoardHistoryNode.of(page.play(y * Board.boardWidth + x));
  }

  @Override
  public boolean occupied(int x, int y) {
    return !current().getData().stones[x * Board.boardHeight + y].isEmpty();
  }

  @Override
  public void remove(BoardHistoryNode variation) {
    page.remove(variation.js());
  }

  /** The page says which point was tapped, not where on the screen. */
  @Override
  public Optional<int[]> boardPoint(int x, int y) {
    return Optional.of(new int[] {x, y});
  }

  @Override
  public int boardWidth() {
    return Board.boardWidth;
  }

  @Override
  public int boardHeight() {
    return Board.boardHeight;
  }

  @Override
  public ProblemListSnapshot problems() {
    List<ProblemMoveEntry> black = new ArrayList<>();
    List<ProblemMoveEntry> white = new ArrayList<>();
    JSONArray moves = new JSONArray(page.problems());
    for (int i = 0; i < moves.length(); i++) {
      JSONObject move = moves.getJSONObject(i);
      boolean isBlack = move.getBoolean("black");
      double points = move.optDouble("points", Double.NaN);
      (isBlack ? black : white)
          .add(
              new ProblemMoveEntry(
                  isBlack,
                  move.getInt("number"),
                  move.getString("move"),
                  move.getDouble("winrate"),
                  points,
                  Double.isFinite(points),
                  0,
                  false,
                  0));
    }
    return new ProblemListSnapshot(
        null, black, white, moves.length(), moves.length(), page.analysing());
  }

  @Override
  public String playerName(boolean black) {
    return page.player(black);
  }

  @Override
  public boolean engineReady() {
    return true;
  }

  @Override
  public void keepAnalysing() {
    page.keepAnalysing();
  }

  @Override
  public void hideAnalysis() {
    hidden = true;
    page.hide(true, hints);
  }

  @Override
  public void showHints(boolean shown) {
    hints = shown;
    if (hidden) page.hide(true, shown);
  }

  @Override
  public void restoreAnalysis() {
    hidden = false;
    page.hide(false, false);
  }

  @Override
  public void setMarks(BoardMarks marks) {
    this.marks = marks;
  }

  /** Draws the marks of the tool on show over the page's board, whose lines start at left, top. */
  void paintMarks(CanvasRenderingContext2D context, double left, double top, double square) {
    if (marks != null) paint(marks, context, left, top, square);
  }

  static void paint(
      BoardMarks marks, CanvasRenderingContext2D context, double left, double top, double square) {
    context.save();
    int gap = Math.max(1, (int) Math.round(square));
    double scale = square / gap;
    Graphics2D g = new Graphics2D(() -> context, scale);
    g.translate(left / scale, top / scale);
    marks.paint(g, 0, 0, gap, gap);
    g.dispose();
    context.restore();
  }

  @Override
  public void refreshBoard() {
    page.refresh();
  }

  @Override
  public void relayout() {
    page.relayout();
  }

  @Override
  public boolean coachActive() {
    return false;
  }

  @Override
  public void answered(BoardHistoryNode position, GrillGrade grade, long millis) {
    PhoneStudy.answers()
        .add(GrillRecord.of(StudyDesk.key(this, position), position, grade, millis));
  }

  @Override
  public void analyseGame() {
    page.analyse(0);
  }

  void analyseGame(int visits) {
    page.analyse(visits);
  }
}
