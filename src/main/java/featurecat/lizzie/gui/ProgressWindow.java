package featurecat.lizzie.gui;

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
 * Progress (Train menu): the player's level and how it moves, their league, their plate on the
 * wall, averages, months and badges, on one page each. The list on the left chooses the page; under
 * it one button fetches new games and grades them.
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
  private ProgressNav.Place place = ProgressNav.Place.LEVEL;
  private ProgressFilm film;
  private JDialog dialog;
  private Runnable onClose = () -> {};

  ProgressWindow(App app, ProgressTexts texts, ProgressSeen seen) {
    this.app = app;
    this.texts = texts;
    this.seen = seen;
    nav = new ProgressNav(texts, this::go, this::ask);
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
  }

  /** Starts showing what {@code feed} finds. */
  void begin(ProgressFeed feed) {
    this.feed = feed;
    if (seen.player().isEmpty()) cards.show(stage, START);
    feed.open(seen.player());
  }

  void show(Window owner, Runnable closed) {
    onClose = closed;
    dialog = new JDialog(owner, texts.get("title"), java.awt.Dialog.ModalityType.MODELESS);
    dialog.setContentPane(content);
    dialog.setSize(1200, 820);
    dialog.setMinimumSize(new Dimension(980, 600));
    dialog.setLocationRelativeTo(owner);
    dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
    dialog.addWindowListener(
        new java.awt.event.WindowAdapter() {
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

  void toFront() {
    if (dialog != null) dialog.toFront();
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
    pages.put(ProgressNav.Place.LEVEL, new ProgressLevelPage(this, this::go));
    pages.put(ProgressNav.Place.LEAGUE, new ProgressLeaguePage(this));
    pages.put(ProgressNav.Place.WALL, new ProgressWallPage(this));
    pages.put(ProgressNav.Place.AVERAGES, new ProgressAveragesPage(this));
    pages.put(ProgressNav.Place.MONTH, new ProgressMonthPage(this, this::play));
    pages.put(ProgressNav.Place.SEALS, new ProgressSealsPage(this));
  }

  ProgressPage page() {
    return pages.get(place);
  }

  ProgressNav.Place place() {
    return place;
  }

  /** Turns to a page. */
  void go(ProgressNav.Place to) {
    if (film != null) film.finish();
    if (data == null) return;
    boolean same = scroll.getViewport().getView() == pages.get(to);
    page().leave();
    place = to;
    nav.choose(to);
    cards.show(stage, PAGE);
    if (!same) {
      scroll.setViewportView(page());
      scroll.getVerticalScrollBar().setValue(0);
    }
    content.requestFocusInWindow();
    page().enter();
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
    side.setVisible(data != null);
    if (over != null) stage.remove(over);
  }

  private void keys() {
    key(KeyEvent.VK_DOWN, () -> turn(1));
    key(KeyEvent.VK_UP, () -> turn(-1));
    key(KeyEvent.VK_PAGE_DOWN, () -> roll(1));
    key(KeyEvent.VK_PAGE_UP, () -> roll(-1));
    key(KeyEvent.VK_SPACE, () -> film.finish());
    key(
        KeyEvent.VK_ESCAPE,
        () -> {
          if (film != null) film.finish();
          else if (start.isVisible() && data != null) go(place);
          else if (dialog != null) dialog.dispose();
        });
  }

  private void key(int code, Runnable action) {
    String name = "progress" + code;
    content
        .getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
        .put(KeyStroke.getKeyStroke(code, 0), name);
    content
        .getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
        .put(KeyStroke.getKeyStroke(code, 0), name);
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
    if (data == null || start.isVisible() || film != null) return;
    ProgressNav.Place[] all = ProgressNav.Place.values();
    int to = place.ordinal() + by;
    if (to >= 0 && to < all.length) go(all[to]);
  }

  // ---- the feed tells

  @Override
  public void names(List<ProgressFeed.Name> names) {
    start.names(names);
  }

  @Override
  public void progress(String name, Progress progress) {
    boolean first = !name.equals(player) || data == null;
    if (first) {
      remember(name);
      newPages();
      place = ProgressNav.Place.LEVEL;
    }
    data = progress;
    nav.show(progress);
    side.setVisible(film == null);
    for (ProgressPage p : pages.values()) p.show(progress);
    if (first) go(place);
  }

  private void remember(String name) {
    player = name;
    if (!name.equals(seen.player())) seen.player(name);
  }

  @Override
  public void nothingGraded(String name, int waiting) {
    remember(name);
    data = null;
    side.setVisible(false);
    scroll.setViewportView(new Ungraded(name, waiting));
    cards.show(stage, PAGE);
  }

  @Override
  public void nobody() {
    player = null;
    data = null;
    side.setVisible(false);
    ask();
  }

  @Override
  public void status(ProgressFeed.Status status) {
    foot.show(status);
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
      case GRADING -> {
        int at = Math.min(s.done() + 1, s.total());
        yield s.detail().isEmpty()
            ? texts.format("grading", at, s.total())
            : texts.format("gradingLeft", at, s.total(), s.detail());
      }
      case IDLE ->
          switch (s.end()) {
            case UP_TO_DATE -> texts.get("upToDate");
            case NEW_GAMES ->
                texts.format(s.detail().equals("1") ? "newGame" : "newGames", s.detail());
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
      button.setText(busy ? texts.get("stop") : texts.format("grade", waiting));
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
      words = words(texts, s);
      games = s.total();
      double done = s.done() / (double) Math.max(1, games);
      share =
          s.work() != ProgressFeed.Work.GRADING ? -1 : s.done() == 0 ? 0 : Math.max(share, done);
      button.setText(texts.get(busy ? "stop" : "update"));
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
