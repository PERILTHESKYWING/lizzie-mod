package featurecat.lizzie.gui;

import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.study.HumanView;
import featurecat.lizzie.study.StudyAnswer;
import featurecat.lizzie.study.StudyQuery;
import java.awt.BorderLayout;
import java.awt.Color;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.Timer;

/**
 * "What would they play?": the favourite move of professionals from Shusaku's time to today, or of
 * amateurs from 15 kyu to 9 dan, in the position on the board. Any of them can play on from there.
 */
final class AgesTool implements StudyTool {
  /**
   * Whose move it is.
   *
   * @param label what is written in the list and on the board
   * @param who the string that says who they are, or null for a rank
   */
  record Player(String label, String profile, String who) {}

  static final List<Player> ERAS =
      List.of(
          new Player("1850", "proyear_1850", "Study.ages.1850"),
          new Player("1935", "proyear_1935", "Study.ages.1935"),
          new Player("1990", "proyear_1990", "Study.ages.1990"),
          new Player("2015", "proyear_2015", "Study.ages.2015"),
          new Player("2023", "proyear_2023", "Study.ages.2023"));

  static final List<Player> RANKS =
      List.of(
          new Player("15k", "rank_15k", null),
          new Player("10k", "rank_10k", null),
          new Player("5k", "rank_5k", null),
          new Player("1k", "rank_1k", null),
          new Player("3d", "rank_3d", null),
          new Player("6d", "rank_6d", null),
          new Player("9d", "rank_9d", null));

  static final int PLAY_ON = 12;
  private static final int SETTLE_MILLIS = 350;
  private static final int CHECK_VISITS = 120;
  private static final int BEAT = 380;
  private static final int SHOWN = 4;
  private static final Color PLATE = new Color(0x26, 0x28, 0x2B);

  private final StudyDesk desk;
  private final StudyAsk asking = new StudyAsk(this::failed);

  /** What the chosen player plays next, while it plays on. */
  private final StudyAsk following = new StudyAsk(this::failed);

  private final JPanel view = new JPanel(new BorderLayout());
  private final StudyButton erasTab;
  private final StudyButton ranksTab;
  private final StudyNotice notice;
  private final StudyColumn list = new StudyColumn();
  private final StudyButton playOn;
  private final StudyButton keep;
  private final Timer askLater;

  private final Map<Player, HumanView> views = new LinkedHashMap<>();
  private final Map<Player, StudyMoveRow> rows = new LinkedHashMap<>();
  private List<Player> players = ERAS;
  private BoardHistoryNode node;

  /** Who plays there; the user can change the turn. */
  private boolean black;

  private StudyAnswer engine;
  private Player chosen;
  private boolean open;

  /** The moves played on from the position, and whether more are to come. */
  private final List<Integer> line = new ArrayList<>();

  private boolean playing;

  AgesTool(StudyDesk desk) {
    this.desk = desk;
    this.notice = new StudyNotice(desk);
    erasTab = StudyButton.choice(StudyTexts.get("Study.ages.eras"), () -> show(ERAS));
    ranksTab = StudyButton.choice(StudyTexts.get("Study.ages.ranks"), () -> show(RANKS));
    playOn = StudyButton.main("", this::playOn);
    keep = StudyButton.plain(StudyTexts.get("Study.keepLine"), this::keep);
    askLater = new Timer(SETTLE_MILLIS, event -> ask());
    askLater.setRepeats(false);
    build();
  }

  private void build() {
    view.setOpaque(false);
    StudyColumn head = new StudyColumn(StudyUi.PAD);
    head.put(StudyRow.equal(6, erasTab, ranksTab), 0);
    head.put(notice.view(), 18);
    head.setBorder(BorderFactory.createEmptyBorder(0, 0, 14, 0));
    view.add(head, BorderLayout.NORTH);
    StudyColumn inset = new StudyColumn(StudyUi.PAD - 8);
    inset.put(list, 0);
    JScrollPane scroll = inset.scrolling();
    view.add(scroll, BorderLayout.CENTER);
    StudyColumn foot = new StudyColumn(StudyUi.PAD);
    foot.put(playOn, 12);
    foot.put(keep, 8);
    foot.setBorder(BorderFactory.createEmptyBorder(0, 0, 14, 0));
    view.add(foot, BorderLayout.SOUTH);
  }

  @Override
  public String title() {
    return StudyTexts.get("Study.ages");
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
    following.drop();
    desk.hideSuggestions(this, false);
  }

  @Override
  public void boardChanged() {
    if (!open) return;
    boolean taken = desk.boardTaken();
    desk.hideSuggestions(this, !taken); // the other mode decides that for itself
    BoardHistoryNode now = taken ? null : desk.game().current();
    if (now == node && (now == null || black == now.getData().blackToPlay)) return;
    node = now;
    black = now == null || now.getData().blackToPlay;
    restart();
  }

  void show(List<Player> next) {
    if (players == next) return;
    players = next;
    restart();
  }

  private void restart() {
    asking.drop();
    following.drop();
    askLater.stop();
    desk.drawing().clear();
    notice.hide();
    views.clear();
    rows.clear();
    list.clear();
    line.clear();
    playing = false;
    playOn.setEnabled(true);
    engine = null;
    chosen = null;
    erasTab.chosen(players == ERAS);
    ranksTab.chosen(players == RANKS);
    playOn.setVisible(false);
    keep.setVisible(false);
    for (Player player : players) {
      StudyMoveRow row = new StudyMoveRow(player.label(), "", () -> choose(player));
      row.setWord(null, StudyUi.TEXT);
      rows.put(player, row);
      list.put(row, 2);
    }
    StudyPanel.refresh(view);
    if (node != null) askLater.restart();
  }

  /** Asks how every player sees the position, and what KataGo thinks of their moves. */
  void ask() {
    askLater.stop();
    if (!open || node == null) return;
    StudyQuery position = desk.query(node);
    for (Player player : players) {
      asking.ask(
          job -> desk.lens().view(position, player.profile(), job),
          found -> {
            views.put(player, found);
            StudyMoveRow row = rows.get(player);
            String move = found.favourite();
            row.setWord(move, StudyUi.TEXT);
            row.setPoints(percent(found.share(move)));
            row.write(true);
            explain(player);
            if (views.size() == players.size()) {
              list.put(StudyText.muted(StudyTexts.get("Study.ages.legend")), 16);
              everyoneThere();
            }
          });
    }
    asking.ask(
        job -> desk.engine().ask(position.visits(CHECK_VISITS), job),
        answer -> {
          engine = answer;
          for (Player player : views.keySet()) explain(player);
        });
  }

  private void failed(Throwable failure) {
    list.clear();
    StudyPanel.refresh(list);
    notice.failed(failure, this::restart);
  }

  static String percent(double share) {
    return Math.round(100 * share) + "%";
  }

  private void explain(Player player) {
    HumanView found = views.get(player);
    StudyMoveRow row = rows.get(player);
    if (found == null) return;
    String text = player.who() == null ? "" : StudyTexts.get(player.who());
    String move = found.favourite();
    if (engine != null) {
      String best = engine.best().map(StudyAnswer.Move::move).orElse(null);
      boolean same = move.equalsIgnoreCase(best);
      if (same) row.setWord(move, StudyUi.WOOD);
      String verdict =
          same
              ? StudyTexts.get("Study.ages.best")
              : engine
                  .move(move)
                  .filter(m -> m.visits() >= 3)
                  .map(m -> Math.max(0, engine.bestLead() - m.lead()))
                  .map(
                      lost ->
                          lost < 0.5
                              ? StudyTexts.get("Study.ages.asGood", best)
                              : StudyTexts.get("Study.ages.loses", one(lost), best))
                  .orElseGet(() -> StudyTexts.get("Study.ages.unlike", best));
      text = text.isEmpty() ? verdict : StudyTexts.join(text, verdict);
    }
    row.setDetail(text);
  }

  private static String one(double points) {
    return String.format(java.util.Locale.ROOT, "%.1f", points);
  }

  private void everyoneThere() {
    if (chosen == null) drawEveryone();
  }

  /** Each favourite move with the first of those who play it, such as "1990" or "15k". */
  static Map<String, String> tags(List<Player> players, Map<Player, HumanView> views) {
    Map<String, String> tags = new LinkedHashMap<>();
    for (Player player : players) {
      HumanView found = views.get(player);
      if (found != null) tags.putIfAbsent(found.favourite(), player.label());
    }
    if (tags.size() == 1 && views.size() > 1) {
      tags.replaceAll((move, label) -> StudyTexts.get("Study.ages.all"));
    }
    return tags;
  }

  private void drawEveryone() {
    StudyBoard board = desk.drawing().clear();
    int at = 0;
    for (Map.Entry<String, String> tag : tags(players, views).entrySet()) {
      int point = point(tag.getKey());
      if (point >= 0) board.tag(point, tag.getValue(), PLATE, StudyUi.TEXT, at);
      at += 110;
    }
    board.play(desk.boardArea());
  }

  /** Shows one player's favourite moves with how often each is played; again shows everyone. */
  void choose(Player player) {
    if (!views.containsKey(player)) return;
    following.drop();
    playing = false;
    playOn.setEnabled(true);
    line.clear();
    keep.setVisible(false);
    chosen = player == chosen ? null : player;
    rows.forEach((p, row) -> row.setOpen(p == chosen));
    playOn.setVisible(chosen != null);
    if (chosen == null) {
      drawEveryone();
      return;
    }
    playOn.setText(StudyTexts.get("Study.ages.playOn", chosen.label()));
    StudyBoard board = desk.drawing().clear();
    HumanView found = views.get(chosen);
    int at = 0;
    for (String move : found.favourites(SHOWN)) {
      int point = point(move);
      if (point < 0 || found.share(move) < 0.03) continue;
      boolean first = at == 0;
      board.tag(
          point,
          percent(found.share(move)),
          first ? StudyUi.TEXT : PLATE,
          first ? PLATE : StudyUi.TEXT,
          at);
      at += 70;
    }
    board.play(desk.boardArea());
    StudyPanel.refresh(view);
  }

  private int point(String move) {
    return StudyQuery.point(move, desk.game().boardWidth(), desk.game().boardHeight());
  }

  // Playing on

  /** Lets the chosen player play both sides from here, stone by stone. */
  void playOn() {
    if (chosen == null || playing || node == null) return;
    line.clear();
    playing = true;
    playOn.setEnabled(false);
    keep.setVisible(false);
    desk.drawing().clear();
    next(desk.query(node), node.getData().blackToPlay, views.get(chosen));
  }

  private void next(StudyQuery position, boolean black, HumanView found) {
    String move = found.favourite();
    int point = point(move);
    if (move == null || point < 0) {
      stopPlaying();
      return;
    }
    line.add(point);
    StudyBoard board = desk.drawing().more();
    board.stone(point, black, String.valueOf(line.size()), line.size() == 1 ? 0 : BEAT);
    board.play(desk.boardArea());
    if (line.size() >= PLAY_ON) {
      stopPlaying();
      return;
    }
    StudyQuery after = position.play(move);
    String profile = chosen.profile();
    following.ask(
        job -> desk.lens().view(after, profile, job), reply -> next(after, !black, reply));
  }

  private void stopPlaying() {
    playing = false;
    playOn.setEnabled(true);
    keep.setVisible(!line.isEmpty());
    StudyPanel.refresh(view);
  }

  /** Puts the moves played on into the game as a variation. */
  private void keep() {
    List<Integer> moves = List.copyOf(line);
    desk.play(node, moves);
  }

  // For tests

  Map<Player, StudyMoveRow> rows() {
    return rows;
  }

  StudyNotice notice() {
    return notice;
  }

  List<Integer> line() {
    return line;
  }

  boolean isPlaying() {
    return playing;
  }

  StudyButton playOnButton() {
    return playOn;
  }

  StudyButton keepButton() {
    return keep;
  }
}
