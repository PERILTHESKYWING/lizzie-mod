package featurecat.lizzie.gui;

import featurecat.lizzie.analysis.PlayerStrengthEstimator;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.mygames.MyGame;
import featurecat.lizzie.rating.GameRater;
import featurecat.lizzie.rating.GameRating;
import featurecat.lizzie.rating.OneGame;
import featurecat.lizzie.rating.RatingStore;
import featurecat.lizzie.rating.SkillModel;
import featurecat.lizzie.rating.SkillTrack;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.rules.Stone;
import java.awt.BorderLayout;
import java.io.IOException;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.Timer;

/**
 * "Player strength" on the phone: how strongly both sides of the game on the board played, and the
 * player's own level from the Fox games that are analysed. The grades are the desktop's, and so is
 * the model that makes a level of them.
 */
final class StrengthTool implements StudyTool {
  /** A search with fewer visits misses too many mistakes for a grade. */
  private static final int ENOUGH = 12;

  private static final int VISITS = 16;

  private static final int LOOK_MILLIS = 700;

  private final PhoneDesk desk;
  private final RatingStore store = RatingStore.open(LiveStudyDesk.folder());
  private final JPanel view = new JPanel(new BorderLayout());
  private final StudyNotice notice;
  private final Side black = new Side(true);
  private final Side white = new Side(false);
  private final StudyText header = StudyText.muted(StudyTexts.get("Strength.game"));
  private final StudyText mine = StudyText.title("");
  private final StudyText sure = StudyText.muted("");
  private final StrengthLine line = new StrengthLine();
  private final StudyButton fox;
  private final Timer lookLater;
  private final Timer readLater;
  private boolean open;
  private String seen = "";

  /** A player of the game: the name and the level in a row, and what it comes from under it. */
  private static final class Side {
    final boolean black;
    final StudyMoveRow row = new StudyMoveRow("", "", () -> {});
    final StudyText moves = StudyText.muted("");

    Side(boolean black) {
      this.black = black;
    }

    void show(boolean shown) {
      row.setVisible(shown);
      moves.setVisible(shown);
    }

    void show(String name, String level, String text) {
      row.setWord(name, StudyUi.TEXT);
      row.setPoints(level);
      row.write(false);
      moves.setText(text);
    }
  }

  StrengthTool(PhoneDesk desk) {
    this.desk = desk;
    this.notice = new StudyNotice(desk);
    fox = StudyButton.plain(StudyTexts.get("Study.fox"), desk::openMyGames);
    lookLater = new Timer(LOOK_MILLIS, event -> look());
    lookLater.setRepeats(false);
    readLater = new Timer(20, event -> readNext());
    readLater.setRepeats(false);
    StudyColumn all = new StudyColumn();
    all.put(words(header, notice.view()), 0);
    for (Side side : List.of(black, white)) {
      StudyColumn row = new StudyColumn(StudyUi.PAD - 8);
      row.put(side.row, 0);
      all.put(row, side.black ? 4 : 8);
      all.put(words(side.moves), 0);
    }
    all.put(words(StudyText.muted(StudyTexts.get("Strength.you")), mine, sure), 20);
    all.put(words(line), 12);
    all.put(words(fox), 14);
    all.setBorder(BorderFactory.createEmptyBorder(0, 0, 16, 0));
    view.setOpaque(false);
    view.add(all.scrolling(), BorderLayout.CENTER);
  }

  private static StudyColumn words(JComponent... parts) {
    StudyColumn column = new StudyColumn(StudyUi.PAD);
    for (JComponent part : parts) column.put(part, 0);
    return column;
  }

  @Override
  public String title() {
    return StudyTexts.get("Strength.title");
  }

  @Override
  public JComponent view() {
    return view;
  }

  @Override
  public void opened() {
    open = true;
    seen = "";
    look();
    own();
    readLater.restart();
  }

  @Override
  public void closed() {
    open = false;
    lookLater.stop();
    readLater.stop();
  }

  @Override
  public void boardChanged() {
    if (open && !lookLater.isRunning()) lookLater.start();
  }

  // The game on the board

  private void look() {
    if (!open) return;
    BoardHistoryNode root = desk.game().root();
    boolean running = desk.game().problems().analysisRunning;
    int[] depth = depth(root);
    String state = running + " " + System.identityHashCode(root) + Arrays.toString(depth);
    if (state.equals(seen)) return;
    seen = state;
    boolean fits = fits(root);
    boolean enough = fits && depth[0] >= GameRater.MIN_MOVES && depth[1] >= ENOUGH;
    header.setVisible(depth[0] > 0);
    black.show(enough);
    white.show(enough);
    header.setText(StudyTexts.get("Strength.game"));
    if (depth[0] == 0) {
      notice.hide();
    } else if (enough) {
      notice.hide();
      show(root, depth);
    } else if (!fits) {
      notice.show(StudyTexts.get("Strength.even"));
    } else if (depth[0] < GameRater.MIN_MOVES) {
      notice.show(StudyTexts.get("Strength.short", GameRater.MIN_MOVES));
    } else if (running) {
      notice.show(StudyTexts.get("Study.analysing") + " " + depth[2] + "/" + (depth[0] + 1));
    } else {
      notice.show(
          StudyTexts.get("Strength.deeper"),
          StudyTexts.get("Study.analyse"),
          () -> desk.board().analyseGame(VISITS));
    }
    StudyPanel.refresh(view);
  }

  /** The model has met full boards that started empty, and knows nothing of other games. */
  private static boolean fits(BoardHistoryNode root) {
    Stone[] stones = root.getData().stones;
    return stones.length == 19 * 19
        && Arrays.stream(stones).allMatch(stone -> stone == Stone.EMPTY);
  }

  /** The main line: its moves, the visits most of its positions have, and how many have enough. */
  private static int[] depth(BoardHistoryNode root) {
    List<Integer> visits = new ArrayList<>();
    for (BoardHistoryNode at = root;
        at != null && visits.size() <= GameRater.MAX_MOVES;
        at = at.next().orElse(null)) {
      visits.add(at.getData().getPlayouts());
    }
    visits.sort(null);
    int enough = (int) visits.stream().filter(v -> v >= ENOUGH).count();
    return new int[] {visits.size() - 1, visits.get(visits.size() / 5), enough};
  }

  private void show(BoardHistoryNode root, int[] depth) {
    GameRating rating = rate("", root, depth);
    double off = 0;
    for (Side side : List.of(black, white)) {
      GameRating.Side play = side.black ? rating.black() : rating.white();
      String name = desk.board().playerName(side.black);
      if (name.isBlank()) name = StudyTexts.get(side.black ? "Study.black" : "Study.white");
      OneGame level = OneGame.of(play);
      if (level == null) {
        side.show(name, "", StudyTexts.get("Strength.few"));
        continue;
      }
      off = Math.max(off, level.off());
      side.show(
          name,
          level(level.level()),
          StudyTexts.get(
              "Strength.moves", Math.round(100 * play.firstChoice()), one(play.weightedLoss())));
    }
    if (off > 0) header.setText(StudyTexts.get("Strength.once", one(off)));
  }

  private static GameRating rate(String id, BoardHistoryNode root, int[] depth) {
    PlayerStrengthEstimator.Report report =
        PlayerStrengthEstimator.estimate(
            BoardHistoryNode.apart(root.js(), GameRater.MAX_MOVES), GameRater.MODEL);
    return new GameRating(
        id,
        Math.min(depth[0], GameRater.MAX_MOVES),
        depth[0],
        depth[1],
        "",
        side(report.black),
        side(report.white));
  }

  private static GameRating.Side side(PlayerStrengthEstimator.SideReport r) {
    return new GameRating.Side(
        r.sampleCount > 0 ? r.rankValue : Double.NaN,
        r.sampleCount,
        r.firstChoiceRate,
        r.matchRate,
        r.weightedScoreLoss,
        r.mistakeRate);
  }

  // The player's own games

  /** Grades one analysed game after the other, so the page can breathe between them. */
  private void readNext() {
    if (!open) return;
    for (MyGame game : desk.myGames().games()) {
      if (game.state() != MyGame.State.READY || store.get(game.id()) != null) continue;
      try {
        BoardHistoryNode root =
            BoardHistoryNode.apart(
                desk.page().read(Files.readString(desk.myGames().file(game))), GameRater.MAX_MOVES);
        store.add(rate(game.id(), root, depth(root)));
      } catch (IOException | RuntimeException e) {
        // the next opening tries again
        return;
      }
      own();
      readLater.restart();
      return;
    }
  }

  private void own() {
    List<SkillModel.Game> graded = new ArrayList<>();
    int number = 0;
    for (MyGame game : desk.myGames().games()) {
      GameRating rating = store.get(game.id());
      if (rating == null || rating.totalMoves() < GameRater.MIN_MOVES) continue;
      PlayedGame played = played(game);
      if (played == null || !isEmpty(played.start())) continue;
      number++;
      boolean isBlack = game.black();
      String own = isBlack ? played.info().blackRank() : played.info().whiteRank();
      int won =
          game.result() == MyGame.Result.WON ? 1 : game.result() == MyGame.Result.LOST ? -1 : 0;
      LocalDate day = game.date();
      graded.add(
          new SkillModel.Game(
              number,
              day == null ? SkillModel.NO_DAY : day.toEpochDay(),
              isBlack ? "me" : "other " + number,
              isBlack ? "other " + number : "me",
              grade(rating.black()),
              grade(rating.white()),
              rating.black().moves(),
              rating.white().moves(),
              SkillModel.declared(isBlack ? own : game.rank()),
              SkillModel.declared(isBlack ? game.rank() : own),
              isBlack ? won : -won));
    }
    SkillTrack track = SkillModel.fit(graded).get("me");
    boolean known = track != null;
    mine.setVisible(known);
    line.setVisible(known && track.points().size() > 1);
    fox.setVisible(!known);
    if (known) {
      mine.setText(level(track.level()));
      sure.setText(
          StudyTexts.get(
              "Strength.sure", one(off(track)), StudyTexts.get("Study.proverbs.games", number)));
      line.show(track);
    } else {
      sure.setText(StudyTexts.get("Strength.none"));
    }
    StudyPanel.refresh(view);
  }

  private static double grade(GameRating.Side side) {
    return side.counts() ? side.rank() : Double.NaN;
  }

  private PlayedGame played(MyGame game) {
    try {
      return desk.myGames().played(game);
    } catch (IOException | RuntimeException e) {
      return null;
    }
  }

  private static boolean isEmpty(GoPosition board) {
    for (int i = 0; i < board.width() * board.height(); i++) {
      if (board.get(i) != GoPosition.EMPTY) return false;
    }
    return true;
  }

  // Words

  private static double off(SkillTrack track) {
    return Math.hypot(track.sd(), track.common());
  }

  static String level(double level) {
    String scale = level >= 10 ? "pro" : level >= 1 ? "dan" : "kyu";
    return StudyTexts.get("Progress.level." + scale, one(level >= 1 ? level : 2 - level));
  }

  private static String one(double value) {
    return String.format(Locale.US, "%.1f", value);
  }
}
