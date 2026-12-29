package featurecat.lizzie.gui;

import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.study.Difficulty;
import featurecat.lizzie.study.GameMoves;
import featurecat.lizzie.study.GameStudy;
import featurecat.lizzie.study.PointLoss;
import featurecat.lizzie.study.Region;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyMove;
import featurecat.lizzie.study.StudyRank;
import java.awt.BorderLayout;
import java.awt.Color;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * "How hard was it?": each mistake of the game in one word, by how many players of the user's rank
 * find the right move, and the finds that beat what the rank plays. The second page compares the
 * game with the next rank: the moves that player would have done better.
 */
final class HowHardTool implements StudyTool {
  static final String SIDE_KEY = "study-side";

  private static final Color SLIP = StudyUi.RED;
  private static final Color STRETCH = StudyUi.GREEN;
  private static final Color BEYOND = StudyUi.QUIET;

  /** Moves are read again at most this often while an analysis runs. */
  private static final int LOOK_MILLIS = 700;

  private static final int BEAT_MILLIS = 70;

  /** The kinds of mistakes counted at the top. */
  private static final List<Difficulty> COUNTED =
      List.of(Difficulty.SLIP, Difficulty.STRETCH, Difficulty.BEYOND);

  enum Page {
    MISTAKES,
    NEXT_RANK
  }

  /** A row of the list and the move it stands for. */
  private static final class Item {
    final StudyMoveRow row;
    GameMoves.Played played;
    GameStudy.Label label;
    GameStudy.Find find;
    GameStudy.Step step;
    boolean finderAsked;
    List<Region> areas;

    Item(GameMoves.Played played, StudyMoveRow row) {
      this.played = played;
      this.row = row;
    }
  }

  private final StudyDesk desk;
  private final GameStudy study;
  private final PointLoss losses;
  private final JPanel view = new JPanel(new BorderLayout());
  private final StudyStoneButton blackStone;
  private final StudyStoneButton whiteStone;
  private final StudyRankPicker rank;
  private final StudyButton mistakesTab;
  private final StudyButton nextTab;
  private final StudyTally tally;
  private final StudyNotice notice;
  private final StudyColumn list = new StudyColumn();
  private final StudyButton grill;
  private final StudyMarks marks;
  private final StudyMotion beat = new StudyMotion();
  private final Timer lookLater;

  private Page page = Page.MISTAKES;
  private StudyEngine.Job job = new StudyEngine.Job();
  private List<GameMoves.Played> moves = List.of();
  private final Map<Integer, Item> items = new TreeMap<>();
  private BoardHistoryNode root;
  private String seen = "";
  private Item chosen;

  /** The one kind of mistake on show, or null for all. */
  private Difficulty only;

  private boolean open;
  private boolean findsAsked;
  private boolean stepsDone;

  HowHardTool(StudyDesk desk) {
    this.desk = desk;
    this.study = new GameStudy(desk.engine(), desk.lens());
    this.losses = new PointLoss(desk.engine());
    this.notice = new StudyNotice(desk);
    this.tally = new StudyTally(this::filter, desk.isLow());
    this.marks = new StudyMarks(desk, this);
    blackStone = new StudyStoneButton(true, StudyTexts.get("Study.black"), () -> side(true));
    whiteStone = new StudyStoneButton(false, StudyTexts.get("Study.white"), () -> side(false));
    rank = new StudyRankPicker(desk.settings().rank(), this::rankChanged);
    mistakesTab =
        StudyButton.choice(StudyTexts.get("Study.mistakes"), () -> showPage(Page.MISTAKES));
    nextTab = StudyButton.choice("", () -> showPage(Page.NEXT_RANK));
    grill = StudyButton.main("", this::grill);
    lookLater = new Timer(LOOK_MILLIS, event -> look());
    lookLater.setRepeats(false);
    build();
  }

  private void build() {
    view.setOpaque(false);
    StudyColumn head = new StudyColumn(StudyUi.PAD);
    JPanel who = new JPanel(new BorderLayout());
    who.setOpaque(false);
    who.add(StudyRow.natural(4, blackStone, whiteStone), BorderLayout.WEST);
    who.add(rank, BorderLayout.EAST);
    head.put(who, 0);
    head.put(StudyRow.equal(6, mistakesTab, nextTab), 10);
    head.put(tally, desk.isLow() ? 12 : 18);
    head.put(notice.view(), 18);
    head.setBorder(BorderFactory.createEmptyBorder(0, 0, desk.isLow() ? 4 : 10, 0));
    view.add(head, BorderLayout.NORTH);
    StudyColumn inset = new StudyColumn(StudyUi.PAD - 8);
    inset.put(list, 0);
    JScrollPane scroll = inset.scrolling();
    view.add(scroll, BorderLayout.CENTER);
    StudyColumn foot = new StudyColumn(StudyUi.PAD);
    foot.put(grill, 12);
    foot.setBorder(BorderFactory.createEmptyBorder(0, 0, 16, 0));
    view.add(foot, BorderLayout.SOUTH);
    grill.setVisible(false);
  }

  @Override
  public String title() {
    return StudyTexts.get("Study.howHard");
  }

  @Override
  public JComponent view() {
    return view;
  }

  @Override
  public void opened() {
    open = true;
    rank.show(desk.settings().rank());
    restart();
  }

  @Override
  public void closed() {
    open = false;
    lookLater.stop();
    beat.stop();
    job.cancel();
    marks.clear();
  }

  @Override
  public void boardChanged() {
    marks.update();
    if (open && !lookLater.isRunning()) lookLater.start();
  }

  // The choices

  boolean black() {
    return !"white".equals(desk.settings().text(SIDE_KEY, "black"));
  }

  void side(boolean black) {
    if (black == black()) return;
    desk.settings().put(SIDE_KEY, black ? "black" : "white");
    restart();
  }

  private void rankChanged(StudyRank value) {
    desk.settings().setRank(value);
    restart();
  }

  void showPage(Page next) {
    if (page == next) return;
    page = next;
    restart();
  }

  Page page() {
    return page;
  }

  /** Forgets every answer and asks again, for another side, rank, page or game. */
  private void restart() {
    job.cancel();
    job = new StudyEngine.Job();
    beat.stop();
    items.clear();
    list.clear();
    choose(null);
    seen = "";
    only = null;
    findsAsked = false;
    stepsDone = false;
    notice.hide();
    boolean black = black();
    blackStone.setChosen(black);
    whiteStone.setChosen(!black);
    mistakesTab.chosen(page == Page.MISTAKES);
    nextTab.chosen(page == Page.NEXT_RANK);
    nextTab.setText(StudyTexts.get("Study.nextRank", nextRank().label()));
    nextTab.setEnabled(!rank.rank().isStrongest());
    if (rank.rank().isStrongest() && page == Page.NEXT_RANK) {
      page = Page.MISTAKES;
      restart();
      return;
    }
    count();
    look();
  }

  private StudyRank nextRank() {
    return rank.rank().plus(1);
  }

  // Reading the game

  /** Reads the game's analysis; new or changed mistakes get a row and a question. */
  void look() {
    if (!open || desk.boardTaken()) return;
    BoardHistoryNode now = desk.game().root();
    if (now != root) {
      root = now;
      restart();
      return;
    }
    if (job.isCancelled()) return; // KataGo failed: the notice says so until its button is pressed
    moves = root == null ? List.of() : GameMoves.of(root, black(), desk::query);
    ProblemListSnapshot problems = desk.game().problems();
    boolean running = problems != null && problems.analysisRunning;
    List<GameMoves.Played> mistakes = GameMoves.mistakes(moves);
    boolean partial = !running && root != null && GameMoves.isPartial(root, black(), moves);
    if (moves.isEmpty() || partial && (mistakes.isEmpty() || page == Page.NEXT_RANK)) {
      if (running) notice.show(StudyTexts.get("Study.analysing"));
      else offerAnalysis();
      count();
      return;
    }
    StringBuilder state = new StringBuilder().append(running).append(partial);
    for (GameMoves.Played p : mistakes) {
      state.append(' ').append(p.move().number()).append(p.move().played());
      state.append(Math.round(p.move().pointsLost() * 2));
    }
    if (state.toString().equals(seen)) return;
    seen = state.toString();
    if (page == Page.MISTAKES) readMistakes(mistakes, running, partial);
    else readSteps(running);
    if (partial) offerAnalysis(); // the mistakes found so far are not all
  }

  private void offerAnalysis() {
    notice.show(
        StudyTexts.get("Study.noAnalysis"),
        StudyTexts.get("Study.analyse"),
        () -> {
          desk.game().analyseGame();
          boardChanged();
        });
  }

  private void readMistakes(List<GameMoves.Played> mistakes, boolean running, boolean partial) {
    // The open row stays while it is read, also when a deeper search forgives the move.
    items
        .values()
        .removeIf(
            item -> item.find == null && item != chosen && same(mistakes, item.played) == null);
    for (Item item : items.values()) if (item.find == null) update(item);
    for (GameMoves.Played played : mistakes) {
      if (items.containsKey(played.move().number())) continue;
      label(add(played, points(-played.move().pointsLost())));
    }
    boolean reading = chosen != null && chosen.find == null;
    if (mistakes.isEmpty() && !reading) {
      notice.show(StudyTexts.get(running ? "Study.analysing" : "Study.clean"));
    } else notice.hide();
    if (!running && !partial && !findsAsked) {
      findsAsked = true;
      askFinds();
    }
    layOut();
  }

  /** Takes over what a deeper search says about the move of a row. */
  private void update(Item item) {
    GameMoves.Played now = same(moves, item.played);
    if (now == null) return;
    double more = now.move().pointsLost() - item.played.move().pointsLost();
    if (Math.abs(more) < 0.75) return;
    item.played = now;
    item.row.setPoints(points(-now.move().pointsLost()));
    item.finderAsked = false;
    item.areas = null;
    if (item == chosen && marks.isShown()) mark(item);
    label(item);
  }

  private void label(Item item) {
    GameMoves.Played played = item.played;
    ask(
        study.label(played.move(), rank.rank(), job),
        label -> {
          if (item.played != played) return; // the search went on and the row was asked for anew
          item.label = label;
          item.row.setWord(word(label.difficulty()), color(label.difficulty()));
          item.row.setToolTipText(share(label));
          item.row.setDetail(why(item));
          if (item == chosen) explain(item);
          writeNext();
        });
  }

  /** The same move of the game in {@code moves}, or null. */
  private static GameMoves.Played same(List<GameMoves.Played> moves, GameMoves.Played played) {
    StudyMove move = played.move();
    for (GameMoves.Played p : moves) {
      if (p.move().number() == move.number() && p.move().played().equals(move.played())) return p;
    }
    return null;
  }

  private void askFinds() {
    for (GameMoves.Played played : moves) {
      ask(
          study.find(played.move(), rank.rank(), job),
          find -> {
            if (find == null || items.containsKey(played.move().number())) return;
            Item item = add(played, points(find.gain()));
            item.find = find;
            item.row.setWord(StudyTexts.get("Study.find"), StudyUi.TEXT);
            item.row.setDetail(
                StudyTexts.get(
                    "Study.find.why",
                    rank.rank().label(),
                    find.usual(),
                    String.format(java.util.Locale.ROOT, "%.1f", find.gain())));
            notice.hide();
            layOut();
            writeNext();
          });
    }
  }

  private void readSteps(boolean running) {
    if (running) {
      notice.show(StudyTexts.get("Study.analysing"));
      return;
    }
    StudyRank next = nextRank();
    // The game may be read again before the answer comes.
    List<GameMoves.Played> compared = moves;
    notice.show(StudyTexts.get("Study.comparing", next.label()));
    ask(
        study.steps(compared.stream().map(GameMoves.Played::move).toList(), next, job),
        steps -> {
          stepsDone = true;
          int open = chosen == null ? 0 : chosen.played.move().number();
          items.clear();
          for (GameStudy.Step step : steps) {
            GameMoves.Played played = played(compared, step.move());
            Item item = add(played, points(step.gain()));
            item.step = step;
            item.row.setWord(step.better(), StudyUi.TEXT);
            item.row.setDetail(
                StudyTexts.get(
                    "Study.step.why", next.label(), step.better(), step.move().played()));
          }
          if (open > 0) reopen(items.get(open));
          if (steps.isEmpty()) notice.show(StudyTexts.get("Study.noSteps", next.label()));
          else notice.hide();
          layOut();
          count();
          writeNext();
        });
  }

  private static GameMoves.Played played(List<GameMoves.Played> moves, StudyMove move) {
    return moves.stream().filter(p -> p.move() == move).findFirst().orElseThrow();
  }

  private <T> void ask(CompletableFuture<T> question, Consumer<T> answered) {
    StudyEngine.Job asked = job;
    question.whenComplete(
        (answer, failure) ->
            SwingUtilities.invokeLater(
                () -> {
                  if (asked != job || !open || asked.isCancelled()) return;
                  if (failure == null) {
                    answered.accept(answer);
                  } else if (!GameStudy.isCancelled(failure)) {
                    job.cancel();
                    items.clear();
                    list.clear();
                    count();
                    notice.failed(failure, this::restart);
                  }
                }));
  }

  // The list

  private Item add(GameMoves.Played played, String points) {
    StudyMoveRow[] row = new StudyMoveRow[1];
    Item[] item = new Item[1];
    row[0] = new StudyMoveRow(played.move().number(), points, () -> clicked(item[0]));
    item[0] = new Item(played, row[0]);
    items.put(played.move().number(), item[0]);
    return item[0];
  }

  private void layOut() {
    list.clear();
    for (Item item : items.values()) {
      if (only == null || item.label != null && item.label.difficulty() == only) {
        list.put(item.row, 2);
      }
    }
    count();
    StudyPanel.refresh(list);
  }

  /** A click on a count shows only those mistakes; another click shows all again. */
  void filter(int count) {
    if (page != Page.MISTAKES) return;
    Difficulty picked = COUNTED.get(count);
    only = only == picked ? null : picked;
    if (chosen != null && only != null) {
      if (chosen.label == null || chosen.label.difficulty() != only) choose(null);
    }
    layOut();
  }

  /** Writes the words that are known one after the other, from the top of the list. */
  private void writeNext() {
    if (beat.isRunning()) return;
    for (Item item : items.values()) {
      if (item.row.word() == null || item.row.isWritten()) continue;
      item.row.write(true);
      count();
      beat.play(BEAT_MILLIS, t -> {}, this::writeNext);
      return;
    }
  }

  /** Ends the writing at once, for tests and pictures. */
  void settle() {
    beat.stop();
    for (Item item : items.values()) if (item.row.word() != null) item.row.write(false);
    count();
  }

  private void count() {
    if (page == Page.NEXT_RANK) {
      grill.setVisible(false);
      tally.setVisible(stepsDone && !items.isEmpty());
      tally.show(
          List.of(
              new StudyTally.Count(
                  items.size(),
                  StudyTexts.get("Study.steps", nextRank().label()),
                  StudyUi.WOOD,
                  null)));
      tally.choose(-1);
      return;
    }
    int[] found = new int[Difficulty.values().length];
    for (Item item : items.values()) {
      if (item.label != null && item.row.isWritten()) found[item.label.difficulty().ordinal()]++;
    }
    tally.setVisible(items.values().stream().anyMatch(i -> i.find == null));
    tally.show(
        COUNTED.stream()
            .map(
                d ->
                    new StudyTally.Count(
                        found[d.ordinal()],
                        word(d),
                        color(d),
                        StudyTexts.get(meaning(d), rank.rank().label())))
            .toList());
    tally.choose(only == null ? -1 : COUNTED.indexOf(only));
    int moves = drill().size();
    grill.setVisible(moves > 0);
    grill.setText(StudyTexts.get(moves == 1 ? "Study.grill.one" : "Study.grill", moves));
  }

  List<StudyMoveRow> rows() {
    return items.values().stream().map(item -> item.row).toList();
  }

  StudyTally tally() {
    return tally;
  }

  StudyNotice notice() {
    return notice;
  }

  StudyButton grillButton() {
    return grill;
  }

  // Looking at one move

  private void clicked(Item item) {
    choose(item == chosen ? null : item);
  }

  /** Opens the row of move {@code number}. */
  void open(int number) {
    choose(items.get(number));
  }

  /** Puts {@code item} in the place of the open row, which was made anew; null closes it. */
  private void reopen(Item item) {
    if (item == null) {
      choose(null);
      return;
    }
    chosen = item;
    item.row.setOpen(true);
    if (marks.isShown()) mark(item);
  }

  private void choose(Item item) {
    if (chosen != null) chosen.row.setOpen(false);
    // The row that closes may be no mistake any more.
    if (chosen != null && page == Page.MISTAKES) seen = "";
    chosen = item;
    desk.drawing().clear();
    if (item == null) {
      marks.clear();
      return;
    }
    item.row.setOpen(true);
    if (item.label != null) explain(item);
    mark(item);
  }

  /** Goes to the position of the row and marks the game's move there and the better one. */
  private void mark(Item item) {
    StudyMove move = item.played.move();
    String better = item.step != null ? item.step.better() : move.best();
    marks.show(
        item.played.before(), move.played(), item.find == null ? better : null, this::showAreas);
  }

  private void explain(Item item) {
    askFinder(item);
    askAreas(item);
  }

  /** Where the points went, drawn on the board once it is known. */
  private void askAreas(Item item) {
    if (item.areas != null) return;
    GameMoves.Played played = item.played;
    ask(
        losses.areas(played.move(), job),
        areas -> {
          if (item.played != played) return;
          item.areas = areas;
          if (item == chosen && marks.isShown()) showAreas();
        });
  }

  private void showAreas() {
    if (chosen == null || chosen.areas == null || chosen.areas.isEmpty()) return;
    StudyBoard board = desk.drawing().clear();
    int width = desk.game().boardWidth();
    int at = 0;
    for (Region area : chosen.areas) {
      board.area(area.points(), StudyUi.RED, at);
      board.tag(
          area.middle(width),
          "\u2212" + Math.round(area.sum()),
          StudyUi.SURFACE,
          StudyUi.TEXT,
          at + 120);
      at += 160;
    }
    board.play(desk.boardArea());
  }

  // What the rows say

  private void askFinder(Item item) {
    if (item.finderAsked || item.label.difficulty() == Difficulty.SLIP) return;
    if (item.label.difficulty() == Difficulty.UNCLEAR) return;
    item.finderAsked = true;
    GameMoves.Played played = item.played;
    ask(
        study.finder(played.move(), job),
        finder -> {
          if (item.played != played) return;
          if (finder != null && finder.index() <= rank.rank().index()) return;
          item.row.setDetail(
              StudyTexts.join(
                  why(item),
                  finder == null
                      ? StudyTexts.get("Study.finder.none")
                      : StudyTexts.get("Study.finder", finder.label())));
        });
  }

  private String why(Item item) {
    String key =
        switch (item.label.difficulty()) {
          case SLIP -> "Study.slip.why";
          case STRETCH -> "Study.stretch.why";
          case BEYOND -> "Study.beyond.why";
          case UNCLEAR -> "Study.unclear.why";
        };
    StudyMove move = item.played.move();
    return StudyTexts.join(
        StudyTexts.get("Study.played", move.played()),
        StudyTexts.get(key, move.best(), rank.rank().label()));
  }

  private String share(GameStudy.Label label) {
    if (label.difficulty() == Difficulty.UNCLEAR) return null;
    return StudyTexts.get(
        "Study.share", rank.rank().label(), (int) Math.round(100 * label.found()));
  }

  private static String meaning(Difficulty difficulty) {
    return switch (difficulty) {
      case SLIP -> "Study.slip.what";
      case STRETCH -> "Study.stretch.what";
      default -> "Study.beyond.what";
    };
  }

  private static String word(Difficulty difficulty) {
    return StudyTexts.get(
        switch (difficulty) {
          case SLIP -> "Study.slip";
          case STRETCH -> "Study.stretch";
          case BEYOND -> "Study.beyond";
          case UNCLEAR -> "Study.unclear";
        });
  }

  private static Color color(Difficulty difficulty) {
    return switch (difficulty) {
      case SLIP -> SLIP;
      case STRETCH -> STRETCH;
      case BEYOND -> BEYOND;
      case UNCLEAR -> StudyUi.LINE;
    };
  }

  private static String points(double points) {
    return StudyUi.points(points);
  }

  /** The mistakes to drill: those picked, or all the player's rank can find. */
  private List<StudyMove> drill() {
    return items.values().stream()
        .filter(item -> item.label != null && item.row.isWritten())
        .filter(
            item -> {
              Difficulty difficulty = item.label.difficulty();
              return only != null
                  ? difficulty == only
                  : difficulty == Difficulty.SLIP || difficulty == Difficulty.STRETCH;
            })
        .map(item -> item.played.move())
        .toList();
  }

  private void grill() {
    List<StudyMove> moves = drill();
    choose(null);
    desk.grill(moves);
  }
}
