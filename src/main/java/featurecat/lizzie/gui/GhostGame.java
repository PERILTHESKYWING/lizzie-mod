package featurecat.lizzie.gui;

import featurecat.lizzie.ghost.Ghost;
import featurecat.lizzie.ghost.GhostStudy;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.study.GameMoves;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyQuery;
import java.awt.BorderLayout;
import java.awt.Color;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

/**
 * The game on the board held against a ghost: the mistakes the player makes every time, the moves
 * that beat their usual ones, and the ones they normally do better.
 */
final class GhostGame {
  /** The kinds of moves counted at the top, which have rows. */
  static final List<GhostStudy.Kind> COUNTED =
      List.of(GhostStudy.Kind.HABIT, GhostStudy.Kind.BETTER, GhostStudy.Kind.WORSE);

  /** A row of the list and the move it stands for. */
  private record Item(GameMoves.Played played, GhostStudy.Compared compared, StudyMoveRow row) {}

  private final StudyDesk desk;
  private final GhostStudy study;
  private final StudyMarks marks;
  private final StudyNotice notice;
  private final JPanel view = new JPanel(new BorderLayout());
  private final StudyStoneButton blackStone;
  private final StudyStoneButton whiteStone;
  private final StudyRow sides;
  private final StudyTally tally;
  private final StudyText same = StudyText.body("");
  private final StudyColumn list = new StudyColumn(StudyUi.PAD - 8);
  private StudyEngine.Job job = new StudyEngine.Job();
  private Ghost ghost;
  private BoardHistoryNode root;
  private String seen = "";
  private final Map<Integer, Item> items = new TreeMap<>();

  /** The moves held against the ghost so far. */
  private Set<String> held = Set.of();

  private int compared;
  private int expected;
  private GhostStudy.Kind only;
  private Item chosen;

  /**
   * @param tool whose marks on the board these are
   */
  GhostGame(StudyDesk desk, StudyTool tool) {
    this.desk = desk;
    this.study = new GhostStudy(desk.engine(), desk.lens());
    this.marks = new StudyMarks(desk, tool);
    this.notice = new StudyNotice(desk);
    this.tally = new StudyTally(this::filter, desk.isLow());
    blackStone = new StudyStoneButton(true, StudyTexts.get("Study.black"), () -> side(true));
    whiteStone = new StudyStoneButton(false, StudyTexts.get("Study.white"), () -> side(false));
    sides = StudyRow.natural(4, blackStone, whiteStone);
    view.setOpaque(false);
    StudyColumn head = new StudyColumn(StudyUi.PAD);
    head.put(sides, 0);
    head.put(tally, 16);
    head.put(same, 14);
    head.put(notice.view(), 16);
    head.setBorder(BorderFactory.createEmptyBorder(0, 0, 10, 0));
    view.add(head, BorderLayout.NORTH);
    view.add(list.scrolling(), BorderLayout.CENTER);
  }

  JComponent view() {
    return view;
  }

  private boolean black() {
    return !"white".equals(desk.settings().text(HowHardTool.SIDE_KEY, "black"));
  }

  void side(boolean black) {
    if (black == black()) return;
    desk.settings().put(HowHardTool.SIDE_KEY, black ? "black" : "white");
    hold(ghost, root);
  }

  /** Holds the game from {@code root} against {@code ghost}, all of it anew. */
  void hold(Ghost ghost, BoardHistoryNode root) {
    stop();
    this.ghost = ghost;
    this.root = root;
    job = new StudyEngine.Job();
    list.clear();
    seen = "";
    only = null;
    notice.hide();
    blackStone.setChosen(black());
    whiteStone.setChosen(!black());
    count();
    look();
    StudyPanel.refresh(view);
  }

  void stop() {
    job.cancel();
    forget();
    ghost = null;
  }

  void boardChanged() {
    marks.update();
  }

  private void forget() {
    choose(null);
    items.clear();
    held = Set.of();
    compared = 0;
    counted = 0;
    expected = 0;
  }

  /** Reads the game's analysis; once it is complete every move is held against the ghost. */
  void look() {
    if (ghost == null || desk.boardTaken()) return;
    boolean empty = root == null || root.next().isEmpty();
    if (empty) return;
    List<GameMoves.Played> moves = GameMoves.of(root, black(), desk::query);
    ProblemListSnapshot problems = desk.game().problems();
    boolean running = problems != null && problems.analysisRunning;
    Set<String> now = new LinkedHashSet<>();
    for (GameMoves.Played p : moves) now.add(name(p));
    String state = running + " " + now;
    if (state.equals(seen) || job.isCancelled()) return; // cancelled: the notice says what failed
    seen = state;
    if (running) {
      notice.show(StudyTexts.get("Study.analysing"));
      return;
    }
    if (moves.isEmpty() || GameMoves.isPartial(root, black(), moves)) {
      notice.show(
          StudyTexts.get("Study.noAnalysis"),
          StudyTexts.get("Study.analyse"),
          () -> {
            desk.game().analyseGame();
            look();
          });
      return;
    }
    notice.hide();
    Set<String> before = held;
    if (!now.containsAll(before)) { // moves were taken back or changed
      job.cancel();
      job = new StudyEngine.Job();
      forget();
      layOut();
      before = Set.of();
    }
    held = now;
    expected = moves.size();
    count();
    StudyEngine.Job own = job;
    for (GameMoves.Played played : moves) {
      if (before.contains(name(played))) continue;
      later(
          study.compare(ghost, played.move(), own),
          answer -> {
            if (own != job || ghost == null) return;
            add(played, answer);
          });
    }
  }

  private static String name(GameMoves.Played played) {
    return played.move().number() + played.move().played();
  }

  /** How many moves so far were the ghost's. */
  private int counted;

  private void add(GameMoves.Played played, GhostStudy.Compared answer) {
    compared++;
    if (answer.kind() == GhostStudy.Kind.SAME || answer.kind() == GhostStudy.Kind.HABIT) counted++;
    if (COUNTED.contains(answer.kind())) {
      int number = played.move().number();
      StudyMoveRow row =
          new StudyMoveRow(
              number, StudyUi.points(answer.points()), () -> toggle(items.get(number)));
      row.setWord(word(answer.kind(), ghost.own()), color(answer.kind()));
      row.setDetail(why(answer, ghost.own()));
      row.write(true);
      items.put(number, new Item(played, answer, row));
      layOut();
    }
    count();
  }

  private void layOut() {
    list.clear();
    for (Item item : items.values()) {
      if (only == null || item.compared().kind() == only) list.put(item.row(), 2);
    }
    StudyPanel.refresh(list);
  }

  private void count() {
    boolean game = ghost != null && expected > 0;
    sides.setVisible(ghost != null && root != null && root.next().isPresent());
    tally.setVisible(game);
    same.setVisible(game);
    if (!game) return;
    tally.show(
        COUNTED.stream()
            .map(
                kind ->
                    new StudyTally.Count(
                        (int)
                            items.values().stream()
                                .filter(item -> item.compared().kind() == kind)
                                .count(),
                        count(kind, ghost.own()),
                        color(kind),
                        null))
            .toList());
    tally.choose(only == null ? -1 : COUNTED.indexOf(only));
    same.setText(
        StudyTexts.get(
            ghost.own() ? "Study.ghost.same" : "Study.ghost.same.other", counted, compared));
    StudyPanel.refresh(same);
  }

  /** A click on a count shows only those moves; another click shows all again. */
  void filter(int count) {
    GhostStudy.Kind picked = COUNTED.get(count);
    only = only == picked ? null : picked;
    if (chosen != null && only != null && chosen.compared().kind() != only) choose(null);
    layOut();
    count();
  }

  private <T> void later(CompletableFuture<T> question, Consumer<T> answered) {
    StudyEngine.Job now = job;
    question.whenComplete(
        (answer, failure) ->
            SwingUtilities.invokeLater(
                () -> {
                  if (ghost == null) return;
                  if (failure == null) {
                    answered.accept(answer);
                  } else if (now == job && !now.isCancelled()) {
                    job.cancel();
                    notice.failed(failure, () -> hold(ghost, root));
                  }
                }));
  }

  // One move

  private void toggle(Item item) {
    choose(item == chosen ? null : item);
  }

  /** Opens the row of move {@code number}. */
  void open(int number) {
    choose(items.get(number));
  }

  private void choose(Item item) {
    if (chosen != null) chosen.row().setOpen(false);
    chosen = item;
    desk.drawing().clear();
    if (item == null) {
      marks.clear();
      return;
    }
    item.row().setOpen(true);
    GhostStudy.Compared move = item.compared();
    boolean good = move.kind() == GhostStudy.Kind.BETTER;
    marks.show(
        item.played().before(),
        good ? null : move.move().played(),
        move.kind() == GhostStudy.Kind.HABIT ? move.move().best() : null,
        () -> showGhost(move));
  }

  /** The ghost's move as a stone seen through, and a ring around the better one of the two. */
  private void showGhost(GhostStudy.Compared move) {
    if (move.kind() == GhostStudy.Kind.HABIT) return;
    boolean good = move.kind() == GhostStudy.Kind.BETTER;
    boolean black = move.move().black();
    int ghosts = point(move.guess().favourite());
    int mine = point(move.move().played());
    StudyBoard board = desk.drawing().clear();
    if (good) board.stone(mine, black, "", 0);
    String lost = good ? "\u2212" + Math.round(move.points()) : "";
    board
        .ring(good ? mine : ghosts, StudyUi.GREEN, 140)
        .ghost(ghosts, black, lost, good ? 280 : 0)
        .play(desk.boardArea());
  }

  private int point(String move) {
    return StudyQuery.point(move, desk.game().boardWidth(), desk.game().boardHeight());
  }

  private static String why(GhostStudy.Compared move, boolean own) {
    String played = move.move().played();
    String favourite = move.guess().favourite();
    String points = String.format(java.util.Locale.ROOT, "%.1f", Math.abs(move.points()));
    return switch (move.kind()) {
      case HABIT -> {
        int before = move.guess().known().times();
        String line =
            StudyTexts.get(
                own ? "Study.ghost.habit.usual" : "Study.ghost.habit.why",
                played,
                move.move().best());
        yield before < 2
            ? line
            : StudyTexts.join(line, StudyTexts.get("Study.ghost.before", before));
      }
      case BETTER -> StudyTexts.get("Study.ghost.better.why", played, favourite, points);
      default -> StudyTexts.get("Study.ghost.worse.why", played, favourite, points);
    };
  }

  /** What a row says; only the player's own ghost knows what is usual. */
  private static String word(GhostStudy.Kind kind, boolean own) {
    if (!own) return count(kind, false);
    return StudyTexts.get(
        switch (kind) {
          case HABIT -> "Study.ghost.habit";
          case BETTER -> "Study.ghost.better.usual";
          default -> "Study.ghost.worse.usual";
        });
  }

  private static String count(GhostStudy.Kind kind, boolean own) {
    return StudyTexts.get(
        switch (kind) {
          case HABIT -> own ? "Study.ghost.habits" : "Study.ghost.both";
          case BETTER -> own ? "Study.ghost.better" : "Study.ghost.you";
          default -> own ? "Study.ghost.worse" : "Study.ghost.it";
        });
  }

  private static Color color(GhostStudy.Kind kind) {
    return switch (kind) {
      case HABIT -> StudyUi.RED;
      case BETTER -> StudyUi.GREEN;
      default -> StudyUi.QUIET;
    };
  }

  // For tests

  List<StudyMoveRow> rows() {
    return items.values().stream().map(Item::row).toList();
  }

  StudyColumn list() {
    return list;
  }

  StudyTally tally() {
    return tally;
  }

  String same() {
    return same.isVisible() ? same.text() : "";
  }

  StudyNotice notice() {
    return notice;
  }
}
