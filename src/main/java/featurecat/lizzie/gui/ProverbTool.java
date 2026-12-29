package featurecat.lizzie.gui;

import featurecat.lizzie.proverbs.Proverb;
import featurecat.lizzie.proverbs.ProverbBook;
import featurecat.lizzie.proverbs.Shape;
import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.study.GameMoves;
import featurecat.lizzie.study.LocalLine;
import featurecat.lizzie.study.StudyMove;
import featurecat.lizzie.study.StudyQuery;
import java.awt.BorderLayout;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.Timer;

/**
 * "Proverbs": the old sayings the player's mistakes went against, each with the moves it is about.
 * The second page counts them over all games looked at, the most frequent first.
 */
final class ProverbTool implements StudyTool {
  /** Moves are read again at most this often while an analysis runs. */
  private static final int LOOK_MILLIS = 700;

  /** More than this at once is a list, not advice. */
  static final int MOST = 5;

  /** So much of what follows a mistake is played on the board. */
  private static final int ANSWER = 6;

  private static final int BEAT = 420;

  /** A saying and the mistakes it fits, the biggest first. */
  record Found(Proverb proverb, List<GameMoves.Played> moves) {
    double lost() {
      return moves.get(0).move().pointsLost();
    }
  }

  private final StudyDesk desk;
  private final StudyMarks marks;
  private final StudyNotice notice;
  private final JPanel view = new JPanel(new BorderLayout());
  private final StudyStoneButton blackStone;
  private final StudyStoneButton whiteStone;
  private final StudyButton gameTab;
  private final StudyButton allTab;
  private final StudyColumn list = new StudyColumn(StudyUi.PAD);
  private final Timer lookLater;

  private BoardHistoryNode root;
  private List<Found> found = List.of();
  private String seen = "";
  private boolean all;
  private boolean open;
  private StudyMoveRow chosen;

  /** What the open row is about. */
  private GameMoves.Played reading;

  /** The game noted last, and its name then: it may go on under another one. */
  private BoardHistoryNode notedRoot;

  private String noted;

  ProverbTool(StudyDesk desk) {
    this.desk = desk;
    this.marks = new StudyMarks(desk, this);
    this.notice = new StudyNotice(desk);
    blackStone = new StudyStoneButton(true, StudyTexts.get("Study.black"), () -> side(true));
    whiteStone = new StudyStoneButton(false, StudyTexts.get("Study.white"), () -> side(false));
    gameTab = StudyButton.choice(StudyTexts.get("Study.proverbs.game"), () -> showAll(false));
    allTab = StudyButton.choice(StudyTexts.get("Study.proverbs.all"), () -> showAll(true));
    lookLater = new Timer(LOOK_MILLIS, event -> look());
    lookLater.setRepeats(false);
    view.setOpaque(false);
    StudyColumn head = new StudyColumn(StudyUi.PAD);
    StudyRow sides = StudyRow.natural(4, blackStone, whiteStone);
    StudyRow tabs = StudyRow.equal(6, gameTab, allTab);
    if (desk.isLow()) {
      JPanel beside = new JPanel(new BorderLayout(16, 0));
      beside.setOpaque(false);
      beside.add(sides, BorderLayout.WEST);
      beside.add(tabs, BorderLayout.CENTER);
      head.put(beside, 0);
    } else {
      head.put(sides, 0);
      head.put(tabs, 10);
    }
    head.put(notice.view(), 18);
    head.setBorder(BorderFactory.createEmptyBorder(0, 0, 4, 0));
    view.add(head, BorderLayout.NORTH);
    list.setBorder(BorderFactory.createEmptyBorder(0, 0, 20, 0));
    view.add(list.scrolling(), BorderLayout.CENTER);
  }

  @Override
  public String title() {
    return StudyTexts.get("Study.proverbs");
  }

  @Override
  public JComponent view() {
    return view;
  }

  @Override
  public void opened() {
    open = true;
    restart();
  }

  @Override
  public void closed() {
    open = false;
    lookLater.stop();
    choose(null, null);
  }

  @Override
  public void boardChanged() {
    marks.update();
    if (open && !lookLater.isRunning()) lookLater.start();
  }

  private boolean black() {
    return !"white".equals(desk.settings().text(HowHardTool.SIDE_KEY, "black"));
  }

  void side(boolean black) {
    if (black == black()) return;
    desk.settings().put(HowHardTool.SIDE_KEY, black ? "black" : "white");
    restart();
  }

  void showAll(boolean value) {
    if (value == all) return;
    all = value;
    restart();
  }

  private void restart() {
    choose(null, null);
    seen = "";
    found = List.of();
    list.clear();
    blackStone.setChosen(black());
    whiteStone.setChosen(!black());
    gameTab.chosen(!all);
    allTab.chosen(all);
    look();
  }

  // Reading the game

  /** Reads the game's analysis again and shows what is new. */
  void look() {
    if (!open || desk.boardTaken()) return;
    root = desk.game().root();
    List<GameMoves.Played> moves =
        root == null ? List.of() : GameMoves.of(root, black(), desk::query);
    ProblemListSnapshot problems = desk.game().problems();
    boolean running = problems != null && problems.analysisRunning;
    List<GameMoves.Played> mistakes = GameMoves.mistakes(moves);
    boolean partial = !running && root != null && GameMoves.isPartial(root, black(), moves);
    StringBuilder state = new StringBuilder().append(running).append(moves.isEmpty());
    state.append(partial);
    for (GameMoves.Played p : mistakes) {
      state.append(' ').append(p.move().number()).append(p.move().played()).append(p.move().best());
    }
    if (state.toString().equals(seen)) return;
    seen = state.toString();
    found = moves.isEmpty() ? List.of() : find(mistakes);
    if (!running && !partial && !moves.isEmpty()) note();
    if (all) showBook();
    else if (reading != null && marks.isShown() && shown(reading) == null) {
      seen = ""; // the search there forgives the move: its row stays while it is read
    } else showGame(running, partial || moves.isEmpty());
  }

  private void note() {
    Map<Proverb, Found> kinds = new EnumMap<>(Proverb.class);
    for (Found f : found) kinds.put(f.proverb(), f);
    String name = name();
    // A game that went on since is still the same one, and each side has a name of its own.
    boolean on = root == notedRoot && noted.charAt(0) == name.charAt(0);
    desk.proverbs().note(name.substring(1), kinds.keySet(), on ? noted.substring(1) : null);
    notedRoot = root;
    noted = name;
  }

  /**
   * The side, and a name of the game and the player: the same whenever it is opened again, however
   * much of it is analysed.
   */
  private String name() {
    String side = black() ? "B" : "W";
    StringBuilder name = new StringBuilder(side);
    int moves = 0;
    for (BoardHistoryNode at = root; at.next().isPresent() && moves < 40; at = at.next().get()) {
      BoardData after = at.next().get().getData();
      if (at.getData().blackToPlay != black() || after.lastMove.isEmpty()) continue;
      int[] point = after.lastMove.get();
      name.append(after.moveNumber).append(Board.convertCoordinatesToName(point[0], point[1]));
      moves++;
    }
    return side + Long.toString(hash(name), 36);
  }

  private static long hash(CharSequence text) { // FNV-1a
    long hash = 0xcbf29ce484222325L;
    for (int i = 0; i < text.length(); i++) hash = (hash ^ text.charAt(i)) * 0x100000001b3L;
    return hash;
  }

  /** The saying each mistake went against; the ones that cost most first. */
  static List<Found> find(List<GameMoves.Played> mistakes) {
    Map<Proverb, List<GameMoves.Played>> by = new EnumMap<>(Proverb.class);
    for (GameMoves.Played mistake : mistakes) {
      Proverb proverb = of(mistake);
      if (proverb != null) by.computeIfAbsent(proverb, k -> new ArrayList<>()).add(mistake);
    }
    Comparator<GameMoves.Played> biggest = Comparator.comparingDouble(p -> -p.move().pointsLost());
    return by.entrySet().stream()
        .map(e -> new Found(e.getKey(), e.getValue().stream().sorted(biggest).toList()))
        .sorted(Comparator.comparingDouble(f -> -f.lost()))
        .toList();
  }

  /** The proverb a mistake of the game went against, or null. */
  static Proverb of(GameMoves.Played mistake) {
    BoardHistoryNode after = mistake.before().next().orElse(null);
    return Proverb.of(Shape.of(mistake.move(), after == null ? null : GameMoves.best(after)));
  }

  /** The proverb in the user's language. */
  static String words(Proverb proverb) {
    return StudyTexts.get("Study.proverb." + proverb.name().toLowerCase(Locale.ROOT));
  }

  // The pages

  /** The moves of a saying that have a row, the biggest mistakes. */
  private static List<GameMoves.Played> most(Found found) {
    return found.moves().subList(0, Math.min(3, found.moves().size()));
  }

  /** The move of the game that {@code played} is, as it is in the list now, or null. */
  private GameMoves.Played shown(GameMoves.Played played) {
    for (Found f : found.subList(0, Math.min(MOST, found.size()))) {
      for (GameMoves.Played p : most(f)) if (p.before() == played.before()) return p;
    }
    return null;
  }

  /**
   * @param unread less than half of the moves are analysed
   */
  private void showGame(boolean running, boolean unread) {
    GameMoves.Played read = reading;
    GameMoves.Played still = read == null ? null : shown(read);
    if (still == null) choose(null, null);
    list.clear();
    if (unread && !running) {
      notice.show(
          StudyTexts.get("Study.noAnalysis"),
          StudyTexts.get("Study.analyse"),
          () -> {
            desk.game().analyseGame();
            boardChanged();
          });
    } else if (found.isEmpty()) {
      notice.show(StudyTexts.get(running ? "Study.analysing" : "Study.proverbs.none"));
    } else notice.hide();
    for (Found f : found.subList(0, Math.min(MOST, found.size()))) {
      list.put(saying(f.proverb()), 26);
      boolean first = true;
      for (GameMoves.Played p : most(f)) {
        StudyMoveRow row = row(p);
        list.put(row, first ? 6 : 0);
        first = false;
        if (p == still) keepOpen(row, p, read);
      }
    }
    StudyPanel.refresh(list);
  }

  private static StudyText saying(Proverb proverb) {
    return new StudyText(words(proverb), StudyUi.LARGE, true, StudyUi.TEXT);
  }

  private StudyMoveRow row(GameMoves.Played played) {
    StudyMove move = played.move();
    StudyMoveRow[] row = new StudyMoveRow[1];
    row[0] =
        new StudyMoveRow(
            move.number(), StudyUi.points(-move.pointsLost()), () -> choose(row[0], played));
    row[0].setWord(
        StudyTexts.get("Study.proverbs.instead", move.played(), move.best()), StudyUi.MUTED);
    row[0].write(false);
    return row[0];
  }

  /** Puts {@code row} in the place of the open one, which was made anew. */
  private void keepOpen(StudyMoveRow row, GameMoves.Played played, GameMoves.Played before) {
    chosen = row;
    reading = played;
    row.setOpen(true);
    if (!marks.isShown() || played.move().best().equals(before.move().best())) return;
    marks.show(played.before(), null, played.move().best(), () -> showAnswer(played));
  }

  private void choose(StudyMoveRow row, GameMoves.Played played) {
    if (chosen != null) chosen.setOpen(false);
    chosen = row == chosen ? null : row;
    reading = chosen == null ? null : played;
    if (chosen == null) {
      marks.clear();
      return;
    }
    chosen.setOpen(true);
    marks.show(played.before(), null, played.move().best(), () -> showAnswer(played));
  }

  /** Plays the mistake and the answer to it over the board. */
  private void showAnswer(GameMoves.Played played) {
    int width = desk.game().boardWidth();
    int height = desk.game().boardHeight();
    List<String> line = new ArrayList<>();
    line.add(played.move().played());
    played.before().next().ifPresent(after -> line.addAll(GameMoves.line(after)));
    List<Integer> points =
        LocalLine.of(line, width, height, ANSWER).stream()
            .map(move -> StudyQuery.point(move, width, height))
            .toList();
    if (points.isEmpty()) return;
    desk.drawing()
        .clear()
        .line(points, played.move().black(), 1, 0, BEAT)
        .ring(points.get(0), StudyUi.MARK, 0)
        .play(desk.boardArea());
  }

  private static String games(int count) {
    return count == 1
        ? StudyTexts.get("Study.proverbs.game.one")
        : StudyTexts.get("Study.proverbs.games", count);
  }

  private void showBook() {
    choose(null, null);
    list.clear();
    ProverbBook book = desk.proverbs();
    List<ProverbBook.Count> counts = book.counts();
    if (counts.isEmpty()) {
      notice.show(StudyTexts.get("Study.proverbs.nothing"));
    } else {
      notice.show(StudyTexts.get("Study.proverbs.over", games(book.games())));
    }
    for (ProverbBook.Count count : counts) {
      list.put(saying(count.proverb()), 20);
      list.put(StudyText.muted(games(count.games())), 2);
    }
    StudyPanel.refresh(list);
  }

  // For tests

  List<Found> found() {
    return found;
  }

  StudyNotice notice() {
    return notice;
  }

  StudyColumn list() {
    return list;
  }

  void open(int found, int move) {
    GameMoves.Played played = this.found.get(found).moves().get(move);
    for (java.awt.Component part : list.getComponents()) {
      if (part instanceof StudyMoveRow row
          && row.word() != null
          && row.number().equals(String.valueOf(played.move().number()))) {
        choose(row, played);
        return;
      }
    }
  }
}
