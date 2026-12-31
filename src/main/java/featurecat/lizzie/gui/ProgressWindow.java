package featurecat.lizzie.gui;

import featurecat.lizzie.house.House;
import featurecat.lizzie.progress.Month;
import featurecat.lizzie.progress.Progress;
import featurecat.lizzie.rating.KifuGame;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.KeyStroke;
import javax.swing.WindowConstants;

/**
 * Progress: the player's level and how it moves, their title, achievements, graphs, months and
 * plate on the wall, and everybody else in the library, on one page each. The list on the left
 * chooses the page; under it one button fetches new games and grades them.
 */
final class ProgressWindow implements ProgressFeed.View, ProgressPage.Host {
  private static final String PAGE = "page";
  private static final String START = "start";
  private static final String FILM = "film";

  /** What the window needs of the app around it. */
  interface App {
    /** Shows a library game on the main board. */
    void openGame(int gameId);

    /** Loads a library game's record off the event thread and hands it over on it, or null. */
    void record(int gameId, Consumer<String> then);

    /** The sound of a stone, when sounds are on. */
    void knock();

    /** Opens the window with the drills. */
    void train();

    /** The user's list of who is who, as it is written. */
    String names();

    /** The game on the main board as a record, "" when there is none. */
    String board();

    /** Has the opponents' own games looked into in the background, or not. */
    void opponents(boolean on);

    void opponentsDepth(int depth);
  }

  private final App app;
  private final ProgressTexts texts;
  private final ProgressSeen seen;
  private final Foot foot;
  private final JPanel side = new Side();
  private final ProgressNav nav;
  private final ProgressStart start;
  private final CardLayout cards = new CardLayout();
  private final JPanel stage = new JPanel(cards);
  private final JScrollPane scroll;
  private final JPanel content = new JPanel(new BorderLayout());
  private final Map<ProgressNav.Place, ProgressPage> pages = new EnumMap<>(ProgressNav.Place.class);
  private ProgressFeed feed;
  private String player;
  private Progress data;
  private final ProgressAsk ask;
  private final Desk desk = new Desk();
  private final ProgressPlayersPage players;
  private final ProgressPlayerPage one;
  private final ProgressGamesPage games;
  private final ProgressHousesPage houses;
  private final ProgressDrop drop;
  private ProgressFeatsPage feats;
  private ProgressPeople people;
  private ProgressNav.Place place = ProgressNav.Place.OVERVIEW;

  /** The page of one player is open in place of the list of them all. */
  private boolean single;

  private ProgressFilm film;
  private Ungraded ungraded;

  /** The page to turn to as soon as the figures are there. */
  private ProgressNav.Place wanted;

  private JDialog dialog;
  private Runnable onClose = () -> {};

  ProgressWindow(App app, ProgressTexts texts, ProgressSeen seen) {
    this.app = app;
    this.texts = texts;
    this.seen = seen;
    ask = new ProgressAsk(texts, seen);
    nav = new ProgressNav(texts, this::go, this::ask);
    players = new ProgressPlayersPage(this, desk);
    one = new ProgressPlayerPage(this, desk, () -> go(ProgressNav.Place.PLAYERS));
    games = new ProgressGamesPage(this, new Gate());
    houses =
        new ProgressHousesPage(
            this,
            new ProgressHousesPage.Desk() {
              @Override
              public void join(House house) {
                feed.join(house);
              }

              @Override
              public void found() {
                nav.house(houses.known());
              }

              @Override
              public boolean knows(String id) {
                return people != null && people.person(id) != null;
              }
            });
    drop =
        new ProgressDrop(
            texts,
            new ProgressDrop.Hands() {
              @Override
              public void files(List<Path> files) {
                bring(files);
              }

              @Override
              public void text(String record) {
                take(record, texts.get("games.copied"));
              }
            });
    foot = new Foot();
    start = new ProgressStart(texts, this::picked, name -> feed.fetchPlayer(name));
    side.add(nav, BorderLayout.CENTER);
    side.add(foot, BorderLayout.SOUTH);
    scroll = new ProgressScroll(null);
    stage.setBackground(ProgressStyle.GROUND);
    stage.add(scroll, PAGE);
    stage.add(start, START);
    content.setBackground(ProgressStyle.GROUND);
    content.setFocusable(true);
    side.setVisible(false);
    content.add(side, BorderLayout.WEST);
    content.add(stage, BorderLayout.CENTER);
    newPages();
    keys();
    drop.on(content);
  }

  /**
   * Starts showing what {@code feed} finds.
   *
   * @param first the page to begin with
   */
  void begin(ProgressFeed feed, ProgressNav.Place first) {
    this.feed = feed;
    wanted = first;
    if (first == ProgressNav.Place.PLAYERS) go(first);
    else if (seen.player().isEmpty()) cards.show(stage, START);
    feed.open(seen.player());
    feed.look();
  }

  /** Comes to the front, at a page. */
  void toFront(ProgressNav.Place at) {
    if (at != null) {
      wanted = data == null ? at : null;
      go(at);
    }
    if (dialog != null) dialog.toFront();
  }

  /** Takes only some of the library's collections for the list of players. */
  void tick(java.util.Set<Integer> collections) {
    feed.tick(collections);
  }

  void show(Window owner, Runnable closed) {
    onClose = closed;
    dialog = new JDialog(owner, texts.get("title"), java.awt.Dialog.ModalityType.MODELESS);
    dialog.setContentPane(content);
    dialog.setGlassPane(drop);
    dialog.setSize(1200, 820);
    dialog.setMinimumSize(new Dimension(980, 660));
    dialog.setLocationRelativeTo(owner);
    dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
    dialog.addWindowListener(
        new java.awt.event.WindowAdapter() {
          @Override
          public void windowActivated(java.awt.event.WindowEvent e) {
            if (feed != null) feed.returned();
          }

          @Override
          public void windowClosed(java.awt.event.WindowEvent e) {
            page().leave();
            if (film != null) film.finish();
            feed.close();
            onClose.run();
          }
        });
    dialog.setVisible(true);
  }

  boolean isOpen() {
    return dialog != null && dialog.isDisplayable();
  }

  JComponent content() {
    return content;
  }

  // ---- pages

  private void newPages() {
    for (ProgressPage p : pages.values()) p.leave();
    pages.clear();
    pages.put(ProgressNav.Place.OVERVIEW, new ProgressLevelPage(this, this::go));
    pages.put(ProgressNav.Place.GAMES, games);
    pages.put(ProgressNav.Place.TITLES, new ProgressTitlesPage(this));
    feats = new ProgressFeatsPage(this);
    pages.put(ProgressNav.Place.FEATS, feats);
    pages.put(ProgressNav.Place.GRAPHS, new ProgressGraphsPage(this));
    pages.put(ProgressNav.Place.MONTH, new ProgressMonthPage(this, this::play));
    pages.put(ProgressNav.Place.PLAYERS, players);
    pages.put(ProgressNav.Place.HOUSES, houses);
    pages.put(ProgressNav.Place.WALL, new ProgressWallPage(this));
  }

  ProgressPage page() {
    return single ? one : pages.get(place);
  }

  ProgressNav.Place place() {
    return place;
  }

  /** Whether a page needs no figures of the player: that of the games, and of everybody. */
  private boolean opens(ProgressNav.Place to) {
    return to == ProgressNav.Place.PLAYERS
        || to == ProgressNav.Place.HOUSES
        || to == ProgressNav.Place.GAMES && player != null;
  }

  /** Turns to a page; most need to know who the player is. */
  void go(ProgressNav.Place to) {
    if (film != null) film.finish();
    if (data == null && !opens(to)) {
      if (player == null) {
        ask();
        wanted = to; // once they have said it
      } else ungraded();
      return;
    }
    turn(to, pages.get(to));
  }

  private void turn(ProgressNav.Place to, ProgressPage next) {
    boolean same = scroll.getViewport().getView() == next;
    page().leave();
    place = to;
    single = next == one;
    nav.choose(to);
    if (to == ProgressNav.Place.FEATS) nav.fresh(false);
    side.setVisible(true);
    cards.show(stage, PAGE);
    if (!same) {
      scroll.setViewportView(next);
      scroll.getVerticalScrollBar().setValue(0);
    }
    content.requestFocusInWindow();
    next.enter();
  }

  @Override
  public void player(String id) {
    if (people == null || people.person(id) == null) return;
    // the same page again is a new page when it shows somebody else
    if (!id.equals(one.id())) scroll.setViewportView(null);
    one.look(id);
    turn(ProgressNav.Place.PLAYERS, one);
  }

  /** Asks who the player is. */
  void ask() {
    if (film != null) film.finish();
    page().leave();
    start.say("");
    cards.show(stage, START);
    start.focus();
  }

  private void picked(String name) {
    if (name.equals(player) && data != null) go(place);
    else feed.pick(name);
  }

  /** The player says who they are on their page: the window goes on with their own figures. */
  private void become(String name) {
    wanted = ProgressNav.Place.OVERVIEW;
    feed.pick(name);
  }

  @Override
  public void train() {
    app.train();
  }

  @Override
  public void addPlayers() {
    ask.players(content, feed::hang, (files, name) -> feed.add(files, name, true));
  }

  /** What the pages of the players have done. */
  private final class Desk implements ProgressPlayersPage.Desk {
    @Override
    public void addKifus() {
      ask.files(content, (files, name) -> feed.add(files, name, false));
    }

    @Override
    public void gradeAll() {
      feed.gradeAll();
    }

    @Override
    public void gradePlayer(String id) {
      feed.gradePlayer(id);
    }

    @Override
    public void stop() {
      feed.stop();
    }

    @Override
    public void tick(java.util.Set<Integer> collections) {
      feed.tick(collections);
    }

    @Override
    public void depth(int depth) {
      feed.depth(depth);
    }

    @Override
    public void sort(ProgressPeople.Sort by) {
      feed.sort(by);
    }

    @Override
    public void editNames() {
      ask.names(content, app.names(), feed::names);
    }

    @Override
    public void join(String name, String other) {
      feed.join(name, other);
    }

    @Override
    public void hang(String name) {
      feed.hang(List.of(name));
    }

    @Override
    public void takeDown(String id) {
      feed.takeDown(id);
    }

    @Override
    public void me(String name) {
      become(name);
    }

    @Override
    public void alsoIs(ProgressPeople.Person person) {
      go(ProgressNav.Place.PLAYERS);
      players.alsoIs(person);
    }

    @Override
    public void wall() {
      go(ProgressNav.Place.WALL);
    }

    @Override
    public void houses() {
      go(ProgressNav.Place.HOUSES);
    }
  }

  /** What the page of games has done. */
  private final class Gate implements ProgressGamesPage.Desk {
    @Override
    public void choose() {
      ask.kifus(content, ProgressWindow.this::bring);
    }

    @Override
    public void paste() {
      ProgressWindow.this.paste();
    }

    @Override
    public void board() {
      String record = app.board();
      if (record.isEmpty()) foot.say(texts.get("games.boardEmpty"));
      else take(record, texts.get("games.onBoard"));
    }

    @Override
    public void undo() {
      feed.undo();
    }

    @Override
    public void date(ProgressGames.Row game) {
      ask.date(
          content, ProgressGamesPage.whose(game), game.day(), day -> feed.date(game.id(), day));
    }

    @Override
    public void side(int game, boolean black) {
      feed.side(game, black);
    }

    @Override
    public void alsoMe(String name) {
      feed.alsoMe(name);
    }

    @Override
    public void noneOfThem() {
      feed.noneOfThem();
    }

    @Override
    public void removeFox(String name) {
      feed.notMe(name);
    }

    @Override
    public void addFox() {
      ask.name(content, feed::account);
    }

    @Override
    public void addFolder() {
      ask.folder(content, feed::watch);
    }

    @Override
    public void removeFolder(String path) {
      feed.unwatch(Path.of(path));
    }

    @Override
    public void opponents(boolean on) {
      app.opponents(on);
    }

    @Override
    public void opponentsDepth(int depth) {
      app.opponentsDepth(depth);
    }
  }

  // ---- games come in

  /** Takes files and folders in, and shows where they went. */
  private void bring(List<Path> files) {
    wanted = null;
    feed.bring(files, texts.get("games.mine"));
    if (player != null) go(ProgressNav.Place.GAMES);
  }

  private void take(String record, String from) {
    wanted = null;
    feed.take(record, from, texts.get("games.mine"));
    if (player != null) go(ProgressNav.Place.GAMES);
  }

  /** What was copied comes in: files, or a game's text. */
  private void paste() {
    boolean taken = false;
    try {
      var copied = content.getToolkit().getSystemClipboard().getContents(null);
      taken = copied != null && drop.take(copied);
    } catch (IllegalStateException | java.awt.HeadlessException e) {
      // another program holds the clipboard
    }
    if (!taken) foot.say(texts.get("games.nothingCopied"));
  }

  private void play(Month month, ProgressBoard best) {
    if (film != null) return;
    page().leave();
    film =
        new ProgressFilm(
            texts, month, data.track(), best, this::knock, this::ended, System::currentTimeMillis);
    stage.add(film, FILM);
    cards.show(stage, FILM);
    side.setVisible(false); // the film has the whole window
    film.start();
  }

  private void ended() {
    ProgressFilm over = film;
    film = null;
    cards.show(stage, PAGE);
    side.setVisible(true);
    if (over != null) stage.remove(over);
  }

  private void keys() {
    key(KeyEvent.VK_DOWN, () -> turn(1));
    key(KeyEvent.VK_UP, () -> turn(-1));
    key(KeyEvent.VK_PAGE_DOWN, () -> roll(1));
    key(KeyEvent.VK_PAGE_UP, () -> roll(-1));
    key(KeyEvent.VK_SPACE, () -> film.finish());
    key(KeyEvent.VK_V, KeyEvent.CTRL_DOWN_MASK, this::paste);
    key(KeyEvent.VK_V, KeyEvent.META_DOWN_MASK, this::paste);
    key(
        KeyEvent.VK_ESCAPE,
        () -> {
          if (film != null) film.finish();
          else if (start.isVisible() && data != null) go(place);
          else if (single) go(ProgressNav.Place.PLAYERS);
          else if (dialog != null) dialog.dispose();
        });
  }

  private void key(int code, Runnable action) {
    key(code, 0, action);
  }

  private void key(int code, int with, Runnable action) {
    String name = "progress" + code + "-" + with;
    content
        .getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
        .put(KeyStroke.getKeyStroke(code, with), name);
    content
        .getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
        .put(KeyStroke.getKeyStroke(code, with), name);
    content
        .getActionMap()
        .put(
            name,
            new AbstractAction() {
              @Override
              public boolean isEnabled() {
                return code != KeyEvent.VK_SPACE || film != null;
              }

              @Override
              public void actionPerformed(ActionEvent e) {
                action.run();
              }
            });
  }

  private void roll(int by) {
    var bar = scroll.getVerticalScrollBar();
    bar.setValue(bar.getValue() + by * bar.getBlockIncrement(by));
  }

  private void turn(int by) {
    if (start.isVisible() || film != null) return;
    ProgressNav.Place[] all = ProgressNav.Place.values();
    int to = place.ordinal() + by;
    if (to >= 0 && to < all.length && (data != null || opens(all[to]))) go(all[to]);
  }

  // ---- the feed tells

  @Override
  public void names(List<ProgressFeed.Name> names) {
    start.names(names);
  }

  @Override
  public void people(ProgressPeople now) {
    people = now;
    nav.people(now.all().size());
    players.people(now);
    houses.houses(now.houses());
    nav.house(houses.known());
    one.people(now);
    if (single && now.person(one.id()) == null) go(ProgressNav.Place.PLAYERS);
  }

  @Override
  public void games(ProgressGames now) {
    nav.games(now.rows().size());
    games.games(now);
  }

  /** How far the opponents' own games are. */
  void opponents(ScoutState state) {
    games.opponents(state);
  }

  @Override
  public void progress(String name, Progress progress) {
    boolean first = !name.equals(player) || data == null;
    if (first) {
      remember(name);
      newPages();
    }
    data = progress;
    nav.show(progress);
    for (ProgressPage p : pages.values()) p.show(progress);
    one.show(progress);
    nav.fresh(feats.news() > 0 && page() != feats); // there they are pinned on at once
    if (!first) {
      side.setVisible(film == null);
      return;
    }
    // somebody who is looking at the players or at what came in goes on looking
    boolean looking = opens(place) && wanted == null && stagesPage();
    ProgressNav.Place to = wanted == null ? ProgressNav.Place.OVERVIEW : wanted;
    wanted = null;
    if (!looking && !(single && to == ProgressNav.Place.PLAYERS)) go(to);
  }

  /** Whether a page is on view, not the question who the player is. */
  private boolean stagesPage() {
    return scroll.isVisible();
  }

  private void remember(String name) {
    player = name;
    if (!name.equals(seen.player())) seen.player(name);
  }

  @Override
  public void nothingGraded(String name, int waiting) {
    remember(name);
    data = null;
    nav.nobody(name);
    ungraded = new Ungraded(name, waiting);
    ProgressNav.Place to = wanted;
    wanted = null;
    if (to == ProgressNav.Place.GAMES) go(to);
    else if (to != ProgressNav.Place.PLAYERS && !(to == null && opens(place) && stagesPage())) {
      ungraded();
    }
  }

  /** Shows that no game of the player is graded yet, and what to do about it. */
  private void ungraded() {
    page().leave();
    single = false;
    place = ProgressNav.Place.OVERVIEW;
    nav.choose(place);
    side.setVisible(true);
    scroll.setViewportView(ungraded);
    cards.show(stage, PAGE);
  }

  @Override
  public void nobody() {
    player = null;
    data = null;
    nav.nobody("");
    if (wanted == ProgressNav.Place.PLAYERS || place == ProgressNav.Place.PLAYERS) wanted = null;
    else ask();
  }

  @Override
  public void status(ProgressFeed.Status status) {
    foot.show(status);
    games.reading(status.work() == ProgressFeed.Work.ADDING);
    players.status(status);
    one.status(status);
    if (player == null) start.say(foot.words);
    if (scroll.getViewport().getView() instanceof Ungraded page) page.show(status);
  }

  @Override
  public void searched(double games) {
    foot.searched(games);
    if (scroll.getViewport().getView() instanceof Ungraded page) page.searched(games);
  }

  // ---- a page asks

  @Override
  public ProgressTexts texts() {
    return texts;
  }

  @Override
  public void openGame(int gameId) {
    app.openGame(gameId);
  }

  @Override
  public void moves(int gameId, Consumer<KifuGame> then) {
    app.record(
        gameId,
        record -> {
          KifuGame game = null;
          try {
            if (record != null) game = KifuGame.parse(record);
          } catch (IllegalArgumentException e) {
            // no moves to show
          }
          then.accept(game);
        });
  }

  @Override
  public void knock() {
    app.knock();
  }

  @Override
  public ProgressSeen seen() {
    return seen;
  }

  /** The words for how the feed is doing; "" when there is nothing to say. */
  static String words(ProgressTexts texts, ProgressFeed.Status s) {
    return switch (s.work()) {
      case READING -> texts.get("loading");
      case FETCHING ->
          s.done() == 0
              ? texts.get("fetching")
              : texts.format(s.done() == 1 ? "newGame" : "newGames", s.done());
      case ADDING ->
          s.done() == 0
              ? texts.get("people.adding")
              : texts.format(s.done() == 1 ? "newGame" : "newGames", s.done());
      case GRADING -> {
        int at = Math.min(s.done() + 1, s.total());
        if (s.detail().isEmpty()) yield texts.format("grading", at, s.total());
        int minutes = Integer.parseInt(s.detail());
        yield minutes < 90
            ? texts.format("gradingLeft", at, s.total(), minutes)
            : texts.format("gradingHours", at, s.total(), Math.round(minutes / 60.0));
      }
      case IDLE ->
          switch (s.end()) {
            case UP_TO_DATE -> texts.get("upToDate");
            case NEW_GAMES ->
                texts.format(s.detail().equals("1") ? "newGame" : "newGames", s.detail());
            case ADDED ->
                s.done() == 0
                    ? texts.get(s.total() > 0 ? "people.there" : "people.noKifus")
                    : texts.format(s.done() == 1 ? "newGame" : "newGames", s.done());
            case GRADED -> "";
            case HUNG -> texts.format(s.done() == 1 ? "wall.hungOne" : "wall.hung", s.done());
            case NO_FOX -> texts.get("noFox");
            case NOBODY -> texts.format("nobody", s.detail());
            case FAILED -> texts.format("failed", s.detail());
            case NONE, STOPPED -> "";
          };
    };
  }

  /**
   * The player has games here, but none is graded: the one thing to do, in front of hills in the
   * mist. It clears as the engine goes through the first game.
   */
  private final class Ungraded extends JPanel {
    private static final double MISTY = 0.35;

    private final String name;
    private final StudyButton button;
    private final int waiting;
    private final ProgressMist hills = new ProgressMist("valley", 0.5, 0.6);
    private double clear = MISTY;
    private boolean busy;
    private String said = texts.get("noneGraded");

    Ungraded(String name, int waiting) {
      super(null);
      this.name = name;
      this.waiting = waiting;
      setBackground(ProgressStyle.GROUND);
      button =
          StudyButton.main("", this::press)
              .surface(ProgressStyle.UP, ProgressStyle.JADE)
              .inks(Color.WHITE, Color.WHITE);
      add(button);
      StudyButton other =
          StudyButton.words(texts.get("who.change"), ProgressWindow.this::ask)
              .inks(ProgressStyle.TEXT, ProgressStyle.UP);
      Dimension size = other.getPreferredSize();
      other.setBounds(ProgressStyle.PAD - 4, 218, size.width, size.height);
      add(other);
      show(ProgressFeed.Status.idle(ProgressFeed.End.NONE, ""));
    }

    private void press() {
      if (busy) feed.stop();
      else feed.update();
    }

    void show(ProgressFeed.Status s) {
      busy = s.busy();
      String words = words(texts, s);
      said = words.isEmpty() ? texts.get("noneGraded") : words;
      String grade = waiting == 1 ? texts.get("people.gradeOne") : texts.format("grade", waiting);
      button.setText(busy ? texts.get("stop") : grade);
      button.setVisible(busy || waiting > 0);
      Dimension size = button.getPreferredSize();
      button.setBounds(ProgressStyle.PAD, 162, size.width + 16, size.height + 4);
      repaint();
    }

    void searched(double games) {
      clear = MISTY + (1 - MISTY) * Math.min(1, games);
      repaint();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
      super.paintComponent(graphics);
      Graphics2D g = (Graphics2D) graphics.create();
      StudyUi.smooth(g);
      hills.paint(g, getWidth(), getHeight(), clear);
      int pad = ProgressStyle.PAD;
      double room = getWidth() - 2.0 * pad;
      ProgressStyle.fitted(g, name, true, ProgressStyle.BIG + 4, ProgressStyle.TEXT, pad, 82, room);
      ProgressStyle.fitted(g, said, false, 22, ProgressStyle.TEXT, pad, 126, room);
      g.dispose();
    }
  }

  /** The ground of the list on the left: a hill with a few pines at its foot. */
  static final class Side extends JPanel {
    Side() {
      super(new BorderLayout());
      setBackground(ProgressStyle.SIDE);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
      super.paintComponent(graphics);
      Graphics2D g = (Graphics2D) graphics.create();
      StudyUi.smooth(g);
      ProgressArt.hills(g, getWidth(), getHeight());
      g.dispose();
    }
  }

  /** Under the list: how the feed is doing, and the one button. */
  private final class Foot extends JPanel {
    private final StudyButton button;
    private final Line line = new Line();
    private String words = "";
    private boolean busy;
    private int games;
    private double share = -1;

    Foot() {
      super(new BorderLayout(0, 12));
      setOpaque(false);
      setBorder(BorderFactory.createEmptyBorder(10, 22, 22, 22));
      button = StudyButton.plain(texts.get("update"), this::press);
      button.surface(ProgressStyle.JADE, new Color(0x3B, 0xA9, 0x79));
      button.inks(Color.WHITE, Color.WHITE);
      add(line, BorderLayout.CENTER);
      add(button, BorderLayout.SOUTH);
    }

    private void press() {
      if (busy) feed.stop();
      else feed.update();
    }

    void show(ProgressFeed.Status s) {
      busy = s.busy();
      // the page of games says itself what came in
      boolean told = s.end() == ProgressFeed.End.ADDED && place == ProgressNav.Place.GAMES;
      words = told && player != null ? "" : words(texts, s);
      games = s.total();
      double done = s.done() / (double) Math.max(1, games);
      share =
          s.work() != ProgressFeed.Work.GRADING ? -1 : s.done() == 0 ? 0 : Math.max(share, done);
      button.setText(texts.get(busy ? "stop" : "update"));
      revalidate();
      repaint();
    }

    /** Says something that has nothing to do with the feed. */
    void say(String what) {
      if (busy) return;
      words = what;
      revalidate();
      repaint();
    }

    void searched(double searched) {
      if (share < 0) return;
      share = Math.max(share, Math.min(1, searched / games));
      line.repaint();
    }

    /** The words, and while games are graded a line that fills. */
    private final class Line extends JComponent {
      @Override
      public Dimension getPreferredSize() {
        if (words.isEmpty()) return new Dimension(10, 0);
        java.awt.FontMetrics fm = getFontMetrics(StudyUi.font(words, false, ProgressStyle.BODY));
        int lines = ProgressStyle.wrap(words, fm::stringWidth, ProgressNav.WIDTH - 44).size();
        return new Dimension(10, Math.min(5, lines) * 25 + (share >= 0 ? 14 : 4));
      }

      @Override
      protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        StudyUi.smooth(g);
        ProgressStyle.lines(
            g, words, false, ProgressStyle.BODY, ProgressStyle.SIDE_MUTED, 0, 18, getWidth());
        if (share >= 0) {
          int y = getHeight() - 5;
          g.setColor(ProgressStyle.SIDE_ON);
          g.fillRoundRect(0, y, getWidth(), 4, 4, 4);
          g.setColor(ProgressStyle.GOLD);
          g.fillRoundRect(0, y, (int) Math.round(getWidth() * share), 4, 4, 4);
        }
        g.dispose();
      }
    }
  }
}
