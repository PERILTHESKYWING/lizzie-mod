package featurecat.lizzie.gui;

import featurecat.lizzie.rules.Board;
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
    final GameMoves.Played played;
    final StudyMoveRow row;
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
  private final StudyTally tally = new StudyTally(this::filter);
  private final StudyNotice notice;
  private final StudyColumn list = new StudyColumn();
  private final StudyButton grill;
  private final GrillBoardMarks marks = new GrillBoardMarks();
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

  private boolean marked;
  private boolean open;
  private boolean findsAsked;
  private boolean stepsDone;

  HowHardTool(StudyDesk desk) {
    this.desk = desk;
    this.study = new GameStudy(desk.engine(), desk.lens());
    this.losses = new PointLoss(desk.engine());
    this.notice = new StudyNotice(desk);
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
    head.put(tally, 18);
    head.put(notice.view(), 18);
    head.setBorder(BorderFactory.createEmptyBorder(0, 0, 10, 0));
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
    unmark();
  }

  @Override
  public void boardChanged() {
    showMarks();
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
    unmark();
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
    moves = root == null ? List.of() : GameMoves.of(root, black(), desk::query);
    ProblemListSnapshot problems = desk.game().problems();
    boolean running = problems != null && problems.analysisRunning;
    if (moves.isEmpty()) {
      if (running) notice.show(StudyTexts.get("Study.analysing"));
      else {
        notice.show(
            StudyTexts.get("Study.noAnalysis"),
            StudyTexts.get("Study.analyse"),
            () -> {
              desk.game().analyseGame();
              boardChanged();
            });
      }
      count();
      return;
    }
    List<GameMoves.Played> mistakes = GameMoves.mistakes(moves);
    StringBuilder state = new StringBuilder().append(running);
    for (GameMoves.Played p : mistakes) {
      state.append(' ').append(p.move().number()).append(p.move().played());
      state.append(Math.round(p.move().pointsLost() * 2));
    }
    if (state.toString().equals(seen)) return;
    seen = state.toString();
    if (page == Page.MISTAKES) readMistakes(mistakes, running);
    else readSteps(running);
  }

  private void readMistakes(List<GameMoves.Played> mistakes, boolean running) {
    items.values().removeIf(item -> item.find == null && !contains(mistakes, item));
    for (GameMoves.Played played : mistakes) {
      if (items.containsKey(played.move().number())) continue;
      Item item = add(played, points(-played.move().pointsLost()));
      ask(
          study.label(played.move(), rank.rank(), job),
          label -> {
            item.label = label;
            item.row.setWord(word(label.difficulty()), color(label.difficulty()));
            item.row.setToolTipText(share(label));
            item.row.setDetail(why(item));
            writeNext();
          });
    }
    if (mistakes.isEmpty()) {
      notice.show(StudyTexts.get(running ? "Study.analysing" : "Study.clean"));
    } else notice.hide();
    if (!running && !findsAsked) {
      findsAsked = true;
      askFinds();
    }
    layOut();
  }

  private static boolean contains(List<GameMoves.Played> mistakes, Item item) {
    return mistakes.stream()
        .anyMatch(
            p ->
                p.move().number() == item.played.move().number()
                    && p.move().played().equals(item.played.move().played())
                    && Math.abs(p.move().pointsLost() - item.played.move().pointsLost()) < 0.75);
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
    notice.show(StudyTexts.get("Study.comparing", next.label()));
    ask(
        study.steps(moves.stream().map(GameMoves.Played::move).toList(), next, job),
        steps -> {
          stepsDone = true;
          items.clear();
          for (GameStudy.Step step : steps) {
            GameMoves.Played played = played(step.move());
            Item item = add(played, points(step.gain()));
            item.step = step;
            item.row.setWord(step.better(), StudyUi.TEXT);
            item.row.setDetail(
                StudyTexts.get(
                    "Study.step.why", next.label(), step.better(), step.move().played()));
          }
          if (steps.isEmpty()) notice.show(StudyTexts.get("Study.noSteps", next.label()));
          else notice.hide();
          layOut();
          count();
          writeNext();
        });
  }

  private GameMoves.Played played(StudyMove move) {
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
    if (chosen != null && only != null && chosen.label.difficulty() != only) choose(null);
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

  private void choose(Item item) {
    if (chosen != null) chosen.row.setOpen(false);
    chosen = item;
    desk.drawing().clear();
    if (item == null) {
      unmark();
      return;
    }
    item.row.setOpen(true);
    if (item.label != null) {
      askFinder(item);
      askAreas(item);
    }
    StudyMove move = item.played.move();
    marks.clear();
    marks.showGameMove(point(move.played()));
    if (item.find == null) {
      marks.showBest(point(item.step != null ? item.step.better() : move.best()));
    }
    desk.game().show(item.played.before());
    showMarks();
  }

  private static int[] point(String move) {
    return move == null ? null : Board.asCoordinates(move).orElse(null);
  }

  /** The marks belong to one position; on any other the board stays clean. */
  private void showMarks() {
    if (desk.boardTaken()) {
      if (marked) desk.hideSuggestions(this, false);
      marked = false; // the other mode has put its own marks there
      return;
    }
    boolean wanted = chosen != null && desk.game().current() == chosen.played.before();
    if (wanted == marked) return;
    marked = wanted;
    desk.hideSuggestions(this, wanted);
    if (wanted) showAreas();
    else desk.drawing().clear();
    desk.game().setMarks(wanted ? marks : null);
    desk.game().refreshBoard();
  }

  private void unmark() {
    if (!marked) return;
    marked = false;
    desk.hideSuggestions(this, false);
    desk.drawing().clear();
    desk.game().setMarks(null);
    desk.game().refreshBoard();
  }

  /** Where the points went, drawn on the board once it is known. */
  private void askAreas(Item item) {
    if (item.areas != null) return;
    ask(
        losses.areas(item.played.move(), job),
        areas -> {
          item.areas = areas;
          if (item == chosen && marked) showAreas();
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
    ask(
        study.finder(item.played.move(), job),
        finder -> {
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
