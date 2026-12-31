package featurecat.lizzie.gui;

import featurecat.lizzie.ghost.Ghost;
import featurecat.lizzie.ghost.GhostMaker;
import featurecat.lizzie.ghost.GhostMeter;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.study.StudyEngine;
import java.awt.BorderLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * "Your ghost": an opponent made of the player's own games, exactly as strong as they are. It can
 * be played in the AI Coach, and any game can be held against it. Players of the Opening Explorer's
 * kifus have ghosts too.
 */
final class GhostTool implements StudyTool {
  private static final long HEED_NANOS = 1_000_000_000L;
  private static final int LOOK_MILLIS = 700;

  /** Which of the two pages is shown. */
  static final String TAB_KEY = "ghost-tab";

  static final int THIS_GAME = 1;

  /** The list of players shows so many at once; a name finds the others. */
  private static final int SHOWN = 60;

  private final StudyDesk desk;
  private final GhostSheet sheet;
  private final GhostGame game;
  private final StudyNotice notice;
  private final JPanel view = new JPanel(new BorderLayout());
  private final JComponent[] pages;
  private final StudyChoice tabs;
  private final StudyField search = new StudyField("", () -> {});
  private final StudyColumn list = new StudyColumn(StudyUi.PAD - 8);
  private final StudyButton play;
  private final StudyButton other;
  private final Timer lookLater;

  /** What was asked of the engine about strengths. */
  private StudyEngine.Job job = new StudyEngine.Job();

  /** Whose ghost, or null for the player's own. */
  private GhostMaker.Player player;

  private Ghost ghost;

  /** Counts the ghosts asked for, so that only the last one is shown. */
  private int asked;

  private List<GhostMaker.Player> players = List.of();
  private boolean picking;

  /** There were too few games of the player's when the ghost was asked for. */
  private boolean lacking;

  /** Why the last counting ended before its time, or null. */
  private Throwable failure;

  /** A game against the AI, a live game or an analysis has the engine for now. */
  private volatile boolean held;

  private long heeded;

  private boolean open;
  private BoardHistoryNode root;

  GhostTool(StudyDesk desk) {
    this.desk = desk;
    this.game = new GhostGame(desk, this);
    this.sheet =
        new GhostSheet(desk.settings(), desk.ghosts().meter() != null, this::measure, this::summon);
    this.notice = new StudyNotice(desk);
    tabs =
        new StudyChoice(
            this::turnTo, StudyTexts.get("Study.ghost.tab"), StudyTexts.get("Study.ghost.game"));
    play =
        StudyButton.main(StudyTexts.get("Study.ghost.play"), () -> desk.playGhost(sheet.style()));
    other = StudyButton.words(StudyTexts.get("Study.ghost.other"), this::pick);
    lookLater = new Timer(LOOK_MILLIS, event -> look());
    lookLater.setRepeats(false);
    search.getDocument().addDocumentListener(new Typed(this::showPlayers));
    view.setOpaque(false);
    StudyColumn head = new StudyColumn(StudyUi.PAD);
    head.put(tabs.view(), 0);
    head.put(search, 0);
    head.put(notice.view(), 16);
    head.setBorder(BorderFactory.createEmptyBorder(0, 0, 14, 0));
    view.add(head, BorderLayout.NORTH);
    pages = new JComponent[] {sheet.scrolling(), game.view(), list.scrolling()};
    StudyColumn foot = new StudyColumn(StudyUi.PAD);
    foot.put(play, 12);
    foot.put(other, 6);
    foot.setBorder(BorderFactory.createEmptyBorder(0, 0, 16, 0));
    view.add(foot, BorderLayout.SOUTH);
  }

  /** Hears every change of a line that is written in. */
  private record Typed(Runnable changed) implements DocumentListener {
    @Override
    public void insertUpdate(DocumentEvent event) {
      changed.run();
    }

    @Override
    public void removeUpdate(DocumentEvent event) {
      changed.run();
    }

    @Override
    public void changedUpdate(DocumentEvent event) {}
  }

  @Override
  public String title() {
    if (picking) return StudyTexts.get("Study.ghost.pick");
    if (ghost != null) return name(ghost);
    return player == null
        ? StudyTexts.get("Study.ghost")
        : StudyTexts.get("Study.ghost.of", player.name());
  }

  @Override
  public JComponent view() {
    return view;
  }

  @Override
  public void opened() {
    open = true;
    summon();
  }

  @Override
  public void closed() {
    open = false;
    asked++;
    lookLater.stop();
    job.cancel();
    game.stop();
  }

  @Override
  public void boardChanged() {
    game.boardChanged();
    if (open && !lookLater.isRunning()) lookLater.start();
  }

  void look() {
    if (!open || picking || desk.boardTaken()) return;
    boolean another = desk.game().root() != root;
    if (another || (lacking && desk.ghosts().ownGames() >= Ghost.ENOUGH)) summon();
    else game.look();
  }

  // Whose ghost

  /** Makes the ghost anew; it must not know the game on the board. */
  private void summon() {
    stopMeasuring();
    picking = false;
    ghost = null;
    root = desk.game().root();
    int number = ++asked;
    show();
    lacking = player == null && desk.ghosts().ownGames() < Ghost.ENOUGH;
    if (lacking) {
      notice.show(
          StudyTexts.get("Study.ghost.needs", Ghost.ENOUGH, desk.ghosts().ownGames()),
          StudyTexts.get("Study.fox"),
          desk::openMyGames);
      return;
    }
    notice.show(StudyTexts.get("Study.ghost.reading"));
    List<Integer> playing = moves(root);
    CompletableFuture<Ghost> made =
        player == null
            ? desk.ghosts().own(playing, desk.settings().rank(), sheet.most())
            : desk.ghosts().of(player, playing, sheet.most());
    later(
        made,
        number,
        value -> {
          ghost = value;
          sheet.show(value);
          show();
          measure();
        });
  }

  /** The main line from {@code root} as points. */
  static List<Integer> moves(BoardHistoryNode root) {
    List<Integer> moves = new ArrayList<>();
    BoardHistoryNode node = root == null ? null : root.next().orElse(null);
    for (; node != null; node = node.next().orElse(null)) {
      BoardData data = node.getData();
      moves.add(
          data.lastMove
              .map(p -> p[1] * featurecat.lizzie.rules.Board.boardWidth + p[0])
              .orElse(-1));
    }
    return moves;
  }

  /** Shows the players of the Opening Explorer's kifus, or goes back to the player's own ghost. */
  void pick() {
    if (picking || player != null) {
      player = null;
      summon();
      return;
    }
    stopMeasuring();
    picking = true;
    lacking = false;
    ghost = null;
    players = List.of();
    int number = ++asked;
    show();
    later(
        desk.ghosts().players(),
        number,
        found -> {
          players = found;
          if (players.isEmpty()) notice.show(StudyTexts.get("Study.ghost.nobody"));
          search.setVisible(players.size() > SHOWN / 4);
          showPlayers();
        });
  }

  /** The players whose name has what is written in it. */
  private void showPlayers() {
    list.clear();
    String wanted = search.getText().strip().toLowerCase(Locale.ROOT);
    players.stream()
        .filter(each -> each.name().toLowerCase(Locale.ROOT).contains(wanted))
        .limit(SHOWN)
        .forEach(
            each -> {
              String games = StudyTexts.get("Study.proverbs.games", each.games().size());
              StudyMoveRow row = new StudyMoveRow("", games, () -> choosePlayer(each));
              row.setWord(each.name(), StudyUi.TEXT);
              row.write(false);
              list.put(row, 2);
            });
    StudyPanel.refresh(list);
  }

  void choosePlayer(GhostMaker.Player value) {
    player = value;
    summon();
  }

  /** The ghost's name in the user's language. */
  static String name(Ghost ghost) {
    return ghost.own()
        ? StudyTexts.get("Study.ghost")
        : StudyTexts.get("Study.ghost.of", ghost.name());
  }

  // The two pages

  void turnTo(int tab) {
    desk.settings().put(TAB_KEY, tab);
    show();
  }

  private void show() {
    int tab = desk.settings().number(TAB_KEY, 0) == THIS_GAME ? THIS_GAME : 0;
    boolean there = ghost != null;
    notice.hide();
    if (there && failure != null) notice.failed(failure, this::measure);
    tabs.show(tab);
    tabs.view().setVisible(there);
    if (!picking) search.setText("");
    search.setVisible(false);
    for (JComponent page : pages) view.remove(page);
    if (there || picking) view.add(pages[picking ? 2 : tab], BorderLayout.CENTER);
    play.setVisible(there);
    other.setText(StudyTexts.get(picking || player != null ? "Study.ghost" : "Study.ghost.other"));
    if (there && tab == THIS_GAME) game.hold(ghost, root);
    else game.stop();
    StudyPanel.retitle(this);
    StudyPanel.refresh(view);
  }

  // How strong it is

  /** Goes on finding out how strong the one is that the ghost should be as strong as. */
  private void measure() {
    if (failure != null) notice.hide();
    stopMeasuring();
    if (ghost == null) return;
    heedOthers();
    int number = asked;
    if (sheet.isAsStrongAsMe() && desk.ghosts().ownGames() >= Ghost.ENOUGH) {
      StudyEngine.Job now = job;
      later(
          desk.ghosts().own(List.of(), desk.settings().rank(), GhostMeter.GAMES),
          number,
          me -> {
            if (now != job) return;
            sheet.showMe(me);
            measure(me, now, sheet::showMe, () -> measure(ghost, now, this::found, () -> {}));
          });
      return;
    }
    measure(ghost, job, this::found, () -> {});
  }

  private void found(Ghost value) {
    ghost = value;
    sheet.show(value);
  }

  private void measure(Ghost who, StudyEngine.Job now, Consumer<Ghost> found, Runnable afterwards) {
    GhostMeter meter = desk.ghosts().meter();
    if (meter == null) return;
    meter
        .measure(
            who,
            now,
            this::isHeld,
            value ->
                SwingUtilities.invokeLater(
                    () -> {
                      if (now == job && !now.isCancelled()) found.accept(value);
                    }))
        .whenComplete(
            (done, problem) ->
                SwingUtilities.invokeLater(
                    () -> {
                      if (now != job || now.isCancelled()) return;
                      if (problem == null) {
                        afterwards.run();
                        return;
                      }
                      failure = problem;
                      notice.failed(problem, this::measure);
                    }));
  }

  private void stopMeasuring() {
    job.cancel();
    job = new StudyEngine.Job();
    failure = null;
  }

  /** Whether the engine is wanted elsewhere; asked on its threads, so the last look answers. */
  private boolean isHeld() {
    SwingUtilities.invokeLater(
        () -> {
          if (System.nanoTime() - heeded > HEED_NANOS) heedOthers();
        });
    return held;
  }

  private void heedOthers() {
    ProblemListSnapshot problems = desk.game().problems();
    boolean analysed = problems != null && problems.analysisRunning;
    held = analysed || desk.boardTaken() || desk.live();
    heeded = System.nanoTime();
  }

  private <T> void later(CompletableFuture<T> question, int number, Consumer<T> answered) {
    question.whenComplete(
        (answer, failure) ->
            SwingUtilities.invokeLater(
                () -> {
                  if (!open || number != asked) return;
                  if (failure == null) answered.accept(answer);
                  else notice.failed(failure, this::summon);
                }));
  }

  // For tests

  Ghost ghost() {
    return ghost;
  }

  StudyEngine.Job job() {
    return job;
  }

  GhostGame game() {
    return game;
  }

  GhostSheet sheet() {
    return sheet;
  }

  StudyColumn list() {
    return list;
  }

  StudyField search() {
    return search;
  }

  StudyNotice notice() {
    return notice;
  }

  StudyButton playButton() {
    return play;
  }
}
