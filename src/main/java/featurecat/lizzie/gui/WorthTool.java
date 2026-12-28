package featurecat.lizzie.gui;

import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.study.Region;
import featurecat.lizzie.study.StudyQuery;
import featurecat.lizzie.study.Tenuki;
import featurecat.lizzie.study.Worth;
import java.awt.BorderLayout;
import java.awt.Color;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.Timer;

/**
 * "What's big?": the player says where the biggest move is, or whether the last move may be left
 * unanswered, and then sees what every area is worth, or what happens after playing elsewhere.
 */
final class WorthTool implements StudyTool {
  /** The position has to stay this long before the engine is asked about it. */
  private static final int SETTLE_MILLIS = 600;

  /** A move this close to the best one is the right answer too. */
  static final double AS_BIG = 0.7;

  private static final int BEAT = 420;
  private static final int REMEMBERED = 60;
  private static final Color PLATE = new Color(0x26, 0x28, 0x2B);

  enum Page {
    SIZES,
    TENUKI
  }

  private final StudyDesk desk;
  private final Worth worth;
  private final Tenuki tenuki;
  private final StudyAsk asking = new StudyAsk(this::failed);
  private final JPanel view = new JPanel(new BorderLayout());
  private final StudyButton sizesTab;
  private final StudyButton tenukiTab;
  private final StudyText word = StudyText.title("");
  private final StudyText line = new StudyText("", StudyUi.LARGE, true, StudyUi.TEXT);
  private final StudyText help = StudyText.muted("");
  private final StudyButton showMe;
  private final StudyButton yes;
  private final StudyButton no;
  private final StudyRow answers;
  private final StudyButton again;
  private final StudyNotice notice;
  private final StudyColumn list = new StudyColumn();
  private final Timer askLater;
  private final Map<BoardHistoryNode, List<Worth.Spot>> sizes = memory();
  private final Map<BoardHistoryNode, Optional<Tenuki.Verdict>> verdicts = memory();
  private final List<StudyMoveRow> rows = new ArrayList<>();

  private Page page = Page.SIZES;
  private BoardHistoryNode node;

  /** Who plays there. */
  private boolean black;

  private boolean open;

  /** The player answered: what the engine found may be shown. */
  private boolean answered;

  private boolean shown;
  private int guess = -1;
  private Boolean saysYes;

  WorthTool(StudyDesk desk) {
    this.desk = desk;
    this.worth = new Worth(desk.engine());
    this.tenuki = new Tenuki(desk.engine());
    this.notice = new StudyNotice(desk);
    sizesTab = StudyButton.choice(StudyTexts.get("Study.worth.sizes"), () -> showPage(Page.SIZES));
    tenukiTab =
        StudyButton.choice(StudyTexts.get("Study.worth.tenuki"), () -> showPage(Page.TENUKI));
    showMe = StudyButton.plain(StudyTexts.get("Study.showMe"), () -> answer(-1, null));
    yes = StudyButton.plain(StudyTexts.get("Study.yes"), () -> answer(-1, true));
    no = StudyButton.plain(StudyTexts.get("Study.no"), () -> answer(-1, false));
    answers = StudyRow.equal(8, yes, no);
    again = StudyButton.plain(StudyTexts.get("Study.again"), this::playLine);
    askLater = new Timer(SETTLE_MILLIS, event -> ask());
    askLater.setRepeats(false);
    build();
  }

  private static <T> Map<BoardHistoryNode, T> memory() {
    return new LinkedHashMap<>() {
      @Override
      protected boolean removeEldestEntry(Map.Entry<BoardHistoryNode, T> eldest) {
        return size() > REMEMBERED;
      }
    };
  }

  private void build() {
    view.setOpaque(false);
    StudyColumn head = new StudyColumn(StudyUi.PAD);
    head.put(StudyRow.equal(6, sizesTab, tenukiTab), 0);
    head.put(word, 22);
    head.put(line, 22);
    head.put(help, 6);
    head.put(answers, 18);
    head.put(StudyRow.natural(8, showMe, again), 14);
    head.put(notice.view(), 14);
    head.setBorder(BorderFactory.createEmptyBorder(0, 0, 12, 0));
    view.add(head, BorderLayout.NORTH);
    StudyColumn inset = new StudyColumn(StudyUi.PAD - 8);
    inset.put(list, 0);
    JScrollPane scroll = inset.scrolling();
    view.add(scroll, BorderLayout.CENTER);
  }

  @Override
  public String title() {
    return StudyTexts.get("Study.worth");
  }

  @Override
  public JComponent view() {
    return view;
  }

  @Override
  public void opened() {
    open = true;
    desk.hideSuggestions(this, true);
    node = null;
    boardChanged();
  }

  @Override
  public void closed() {
    open = false;
    askLater.stop();
    asking.drop();
    desk.hideSuggestions(this, false);
  }

  @Override
  public void boardChanged() {
    if (!open) return;
    boolean taken = desk.boardTaken();
    desk.hideSuggestions(this, !taken); // the other mode decides that for itself
    BoardHistoryNode now = taken ? null : desk.game().current();
    if (now == node && (now == null || black == now.getData().blackToPlay)) return;
    if (now == node) { // the user changed the turn
      sizes.remove(now);
      verdicts.remove(now);
    }
    node = now;
    restart();
  }

  void showPage(Page next) {
    if (page == next) return;
    page = next;
    restart();
  }

  /** The question anew, for another position or the other question. */
  private void restart() {
    asking.drop();
    askLater.stop();
    desk.drawing().clear();
    answered = false;
    shown = false;
    guess = -1;
    saysYes = null;
    rows.clear();
    list.clear();
    notice.hide();
    sizesTab.chosen(page == Page.SIZES);
    tenukiTab.chosen(page == Page.TENUKI);
    again.setVisible(false);
    word.setVisible(false);
    line.setVisible(true);
    black = node == null || node.getData().blackToPlay;
    String last = last();
    boolean question = page == Page.SIZES || last != null;
    if (page == Page.SIZES) {
      line.setText(StudyTexts.get(black ? "Study.worth.askBlack" : "Study.worth.askWhite"));
      help.setText(StudyTexts.get("Study.worth.click"));
    } else if (question) {
      line.setText(StudyTexts.get(black ? "Study.tenuki.askBlack" : "Study.tenuki.askWhite", last));
      help.setText("");
    } else {
      line.setText(StudyTexts.get("Study.tenuki.noMove"));
      help.setText("");
    }
    help.setVisible(!help.text().isEmpty());
    answers.setVisible(page == Page.TENUKI && question);
    showMe.setVisible(question);
    StudyPanel.refresh(view);
    if (question && node != null) askLater.restart();
  }

  /** The name of the move that led to the position, or null. */
  private String last() {
    if (node == null || !node.getData().isMoveNode() || node.getData().lastMove.isEmpty()) {
      return null;
    }
    int[] move = node.getData().lastMove.get();
    int width = desk.game().boardWidth();
    return StudyQuery.name(move[1] * width + move[0], width, desk.game().boardHeight());
  }

  /** Asks the engine, so the answer is there by the time the player has one. */
  void ask() {
    askLater.stop();
    BoardHistoryNode asked = node;
    if (!open || asked == null || known()) return;
    StudyQuery position = desk.query(asked);
    if (page == Page.SIZES) {
      asking.ask(
          job -> worth.spots(position, job),
          spots -> {
            sizes.put(asked, spots);
            show();
          });
    } else {
      asking.ask(
          job -> tenuki.judge(position, last(), job),
          verdict -> {
            verdicts.put(asked, Optional.ofNullable(verdict));
            show();
          });
    }
  }

  private boolean known() {
    return page == Page.SIZES ? sizes.containsKey(node) : verdicts.containsKey(node);
  }

  private void failed(Throwable failure) {
    notice.failed(
        failure,
        () -> {
          notice.hide();
          ask();
        });
  }

  @Override
  public boolean boardClicked(int x, int y) {
    if (page != Page.SIZES || answered || node == null) return false;
    int point = y * desk.game().boardWidth() + x;
    if (desk.query(node).position().isLegal(point)) answer(point, null);
    return true;
  }

  /** The player's answer: a point, yes or no; neither when they only want to see. */
  void answer(int point, Boolean yes) {
    if (answered) return;
    answered = true;
    guess = point;
    saysYes = yes;
    answers.setVisible(false);
    showMe.setVisible(false);
    if (guess >= 0 && !known()) {
      desk.drawing().clear().ring(guess, StudyUi.MARK, 0).play(desk.boardArea());
    }
    if (!known() && !notice.isShown()) notice.show(StudyTexts.get("Study.worth.counting"));
    if (!known() && !askLater.isRunning()) askLater.restart();
    show();
  }

  private void show() {
    if (!answered || shown || !known()) return;
    shown = true;
    notice.hide();
    help.setVisible(false);
    if (page == Page.SIZES) showSizes(sizes.get(node));
    else verdicts.get(node).ifPresentOrElse(this::showVerdict, this::showNothing);
    StudyPanel.refresh(view);
  }

  // Sizes

  private void showSizes(List<Worth.Spot> spots) {
    if (spots.isEmpty()) {
      line.setText(StudyTexts.get("Study.worth.nothing"));
      return;
    }
    Worth.Spot best = spots.get(0);
    if (guess >= 0) {
      boolean right = isRight(spots, guess);
      word.setText(
          StudyTexts.get(right ? "Study.right" : "Study.worth.bigger", best.move()),
          right ? StudyUi.GREEN : StudyUi.TEXT);
      word.setVisible(true);
      line.setVisible(false);
    } else {
      line.setText(StudyTexts.get("Study.worth.best", best.move()));
    }
    for (Worth.Spot spot : spots) {
      StudyMoveRow[] row = new StudyMoveRow[1];
      row[0] =
          new StudyMoveRow(
              rows.size() + 1, points(spot.points()), () -> choose(rows.indexOf(row[0])));
      row[0].setWord(
          spot.move() + "  " + turn(spot.turn()), best == spot ? StudyUi.WOOD : StudyUi.TEXT);
      row[0].write(false);
      row[0].setDetail(why(spot));
      rows.add(row[0]);
      list.put(row[0], 2);
    }
    choose(0);
  }

  /** Whether a guess is in the area of the best move, or of one as good. */
  static boolean isRight(List<Worth.Spot> spots, int guess) {
    double best = spots.get(0).lead();
    for (Worth.Spot spot : spots) {
      if (best - spot.lead() <= AS_BIG && spot.area().contains(guess)) return true;
    }
    return false;
  }

  private void choose(int index) {
    List<Worth.Spot> spots = sizes.get(node);
    if (spots == null || index < 0 || index >= spots.size()) return;
    for (int i = 0; i < rows.size(); i++) rows.get(i).setOpen(i == index);
    boolean first = desk.drawing().isEmpty() || guess >= 0;
    StudyBoard board = desk.drawing().clear();
    board.area(spots.get(index).area().points(), StudyUi.GREEN, 0);
    int at = first ? 160 : 0;
    for (int i = spots.size() - 1; i >= 0; i--) {
      Worth.Spot spot = spots.get(i);
      boolean chosen = i == index;
      board.tag(
          point(spot.move()),
          points(spot.points()),
          chosen ? StudyUi.TEXT : PLATE, // wood on the board's wood would be lost
          chosen ? PLATE : StudyUi.TEXT,
          first ? at + 70 * (spots.size() - 1 - i) : 0);
    }
    if (guess >= 0 && spots.stream().noneMatch(s -> point(s.move()) == guess)) {
      board.ring(guess, StudyUi.MARK, 0);
    }
    board.play(desk.boardArea());
    if (!first) board.settle();
  }

  private int point(String move) {
    return StudyQuery.point(move, desk.game().boardWidth(), desk.game().boardHeight());
  }

  static String points(double points) {
    return String.valueOf(Math.round(points));
  }

  private static String turn(Worth.Turn turn) {
    return StudyTexts.get(
        switch (turn) {
          case GOTE -> "Study.gote";
          case SENTE -> "Study.sente";
          case REVERSE -> "Study.reverseSente";
          case BOTH -> "Study.doubleSente";
        });
  }

  private String why(Worth.Spot spot) {
    boolean black = node.getData().blackToPlay;
    String mine = StudyTexts.get(black ? "Study.black" : "Study.white");
    String theirs = StudyTexts.get(black ? "Study.white" : "Study.black");
    return StudyTexts.get(
        switch (spot.turn()) {
          case GOTE -> "Study.gote.why";
          case SENTE -> "Study.sente.why";
          case REVERSE -> "Study.reverseSente.why";
          case BOTH -> "Study.doubleSente.why";
        },
        spot.move(),
        mine,
        theirs);
  }

  // Tenuki

  /** The last move left no answer near it, or no move elsewhere. */
  private void showNothing() {
    line.setText(StudyTexts.get("Study.worth.nothing"));
  }

  private void showVerdict(Tenuki.Verdict verdict) {
    boolean right =
        saysYes == null
            || verdict.answer() == Tenuki.Answer.EITHER
            || saysYes == (verdict.answer() == Tenuki.Answer.YES);
    word.setText(
        StudyTexts.get(
            switch (verdict.answer()) {
              case YES -> "Study.tenuki.yes";
              case EITHER -> "Study.tenuki.either";
              case NO -> "Study.tenuki.no";
            }),
        saysYes == null ? StudyUi.TEXT : right ? StudyUi.GREEN : StudyUi.RED);
    word.setVisible(true);
    line.setText(
        switch (verdict.answer()) {
          case YES ->
              StudyTexts.get("Study.tenuki.yes.why", verdict.elsewhere(), points(-verdict.cost()));
          case EITHER ->
              StudyTexts.get("Study.tenuki.either.why", verdict.reply(), verdict.elsewhere());
          case NO ->
              StudyTexts.get(
                  "Study.tenuki.no.why",
                  points(verdict.cost()),
                  verdict.reply(),
                  verdict.elsewhere());
        });
    again.setVisible(verdict.line().size() > 1);
    playLine();
  }

  /** Plays the opponent's best continuation after a move elsewhere, stone by stone. */
  private void playLine() {
    Tenuki.Verdict verdict = verdicts.getOrDefault(node, Optional.empty()).orElse(null);
    if (verdict == null) return;
    List<Integer> points = new ArrayList<>();
    for (String move : verdict.line()) points.add(point(move));
    StudyBoard board = desk.drawing().clear();
    boolean black = node.getData().blackToPlay;
    int end = 200 + BEAT * points.size();
    Region lost = verdict.lost();
    if (!lost.isEmpty() && lost.sum() >= 1.5) {
      board.area(lost.points(), StudyUi.RED, end + 100);
    }
    board.line(points, black, 1, 200, BEAT);
    board.play(desk.boardArea());
  }

  // For tests

  Page page() {
    return page;
  }

  String word() {
    return word.isVisible() ? word.text() : "";
  }

  String line() {
    return line.isVisible() ? line.text() : "";
  }

  List<StudyMoveRow> rows() {
    return rows;
  }

  StudyNotice notice() {
    return notice;
  }
}
