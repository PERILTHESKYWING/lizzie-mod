package featurecat.lizzie.gui;

import featurecat.lizzie.mygames.MyGame;
import featurecat.lizzie.mygames.MyGames;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.study.GameMoves;
import featurecat.lizzie.study.StudyMove;
import java.awt.Rectangle;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;
import javax.swing.SwingUtilities;

/**
 * The player's Fox games in the window: the list beside the board, and the card that says when a
 * new game is ready.
 */
final class MyGamesHome implements MyGames.Listener, MyGamesTool.Opener {
  static final String NAME_KEY = "study-fox-name";

  private final StudyDesk desk;
  private final MyGames games;
  private final StudyPanel panel;
  private final Runnable openTool;
  private final StudyCard card = new StudyCard();
  private final ArrayDeque<MyGame> news = new ArrayDeque<>();
  private final AtomicBoolean asked = new AtomicBoolean();
  private MyGamesTool tool;

  /** The game this put on the board, and the board's game then. */
  private MyGame shown;

  private BoardHistoryNode shownRoot;

  /**
   * @param openTool shows the list beside the board
   */
  MyGamesHome(StudyDesk desk, StudyPanel panel, Runnable openTool) {
    this.desk = desk;
    this.games = desk.myGames();
    this.panel = panel;
    this.openTool = openTool;
    games.listen(this);
    games.follow(desk.settings().text(NAME_KEY, ""));
  }

  StudyCard card() {
    return card;
  }

  MyGamesTool tool() {
    if (tool == null) tool = new MyGamesTool(games, this, desk.foxName());
    return tool;
  }

  @Override
  public void changed() {
    if (!asked.compareAndSet(false, true)) return;
    SwingUtilities.invokeLater(
        () -> {
          asked.set(false);
          if (tool != null && panel.tool() == tool) tool.show();
        });
  }

  @Override
  public void ready(MyGame game) {
    SwingUtilities.invokeLater(
        () -> {
          news.add(game);
          look();
        });
  }

  /** The window was refreshed: the board may be free again. */
  void look() {
    if (shown != null && desk.game().root() != shownRoot) {
      shown = null;
      shownRoot = null;
      if (tool != null) tool.choose(null);
    }
    boolean taken = desk.boardTaken();
    games.hold(taken);
    if (taken) {
      card.leave();
      return;
    }
    if (news.isEmpty()) return;
    if (tool != null && panel.tool() == tool) { // the list says it already
      news.clear();
      card.leave();
      return;
    }
    if (card.isVisible() && card.getClientProperty(this) == news.getLast()) return;
    Rectangle window = desk.window();
    if (window == null || window.width <= 0) return;
    card.putClientProperty(this, news.getLast());
    if (news.size() > 1) {
      card.show(
          window,
          StudyTexts.get("Study.fox.cardMany", news.size()),
          "",
          StudyTexts.get("Study.fox.see"),
          () -> {
            news.clear();
            openTool.run();
          },
          StudyTexts.get("Study.fox.later"),
          news::clear);
      return;
    }
    MyGame game = news.getFirst();
    boolean clean = game.mistakes().isEmpty();
    card.show(
        window,
        StudyTexts.get("Study.fox.card", game.opponent()),
        MyGameRow.mistakes(game.mistakes().size()),
        clean
            ? StudyTexts.get("Study.fox.see")
            : game.biggest().size() == 1
                ? StudyTexts.get("Study.fox.grillOne")
                : StudyTexts.get("Study.fox.grill", game.biggest().size()),
        () -> {
          news.clear();
          if (clean) open(game);
          else grill(game);
        },
        StudyTexts.get("Study.fox.later"),
        news::clear);
  }

  // What the list asks for

  @Override
  public void follow(String name) {
    desk.settings().put(NAME_KEY, name);
    games.follow(name);
  }

  @Override
  public void open(MyGame game) {
    show(game, () -> {});
  }

  private void show(MyGame game, Runnable then) {
    if (shown != null && shown.id().equals(game.id()) && desk.game().root() == shownRoot) {
      then.run();
      return;
    }
    desk.settings().put(HowHardTool.SIDE_KEY, game.black() ? "black" : "white");
    desk.open(
        games.file(game),
        () -> {
          shown = game;
          shownRoot = desk.game().root();
          games.opened(game);
          tool().choose(game);
          then.run();
        });
  }

  @Override
  public void grill(MyGame game) {
    show(
        game,
        () -> {
          BoardHistoryNode root = desk.game().root();
          if (root == null) return;
          Set<Integer> wanted =
              game.biggest().stream().map(MyGame.Mistake::number).collect(Collectors.toSet());
          List<StudyMove> moves =
              GameMoves.of(root, game.black(), desk::query).stream()
                  .map(GameMoves.Played::move)
                  .filter(move -> wanted.contains(move.number()))
                  .toList();
          desk.grill(moves);
        });
  }
}
