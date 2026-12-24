package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import featurecat.lizzie.Lizzie;
import featurecat.lizzie.explorer.FoxLinks;
import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.OpeningDatabase;
import featurecat.lizzie.explorer.SgfGameIndexer;
import featurecat.lizzie.rating.GameEngine;
import featurecat.lizzie.rating.GameRater;
import featurecat.lizzie.rating.GameRating;
import featurecat.lizzie.rating.GradingOrder;
import featurecat.lizzie.rating.PlayerDirectory;
import featurecat.lizzie.rating.PlayerRatings;
import featurecat.lizzie.rating.RatingRun;
import featurecat.lizzie.rating.RatingStore;
import featurecat.lizzie.tsumego.HuntEngineCommand;
import featurecat.lizzie.util.AnalysisEngineCommandHelper;
import featurecat.lizzie.util.Utils;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Window;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.Timer;
import javax.swing.WindowConstants;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableRowSorter;

/**
 * Player strength (Analyze menu, and K's ⋯ menu): every game in the chosen kifus is graded once by
 * the strength model trained on 涨棋网 grades ("played at about 5 dan this game"), and each player's
 * games are pooled under one name, whatever spelling or account the records use. The kifus are the
 * library K uses, so games added in either place serve both. Players on the left; the picked
 * player's figures, level per game and games on the right.
 */
final class PlayerStrengthWindow {
  static final String NAMES_FILE = "player-names.txt";
  static final String FOLDER = "ratings";

  /** Pause between refreshes while games come in; longer when a refresh itself takes long. */
  static final int REFRESH_MS = 300;

  /** The figures in boxes under the player's name, by their text keys. */
  private static final String[] TILES = {"range", "recent", "firstChoice", "record"};

  private final PlayerStrengthLibrary library;
  private final Path folder;
  private final RatingRun.EngineStarter starter;
  private final Supplier<String> network;
  private final String foxNicknames;
  private final BiConsumer<String, Integer> open;
  private final Function<String, String> text;
  private final Executor background;
  private final Consumer<Runnable> post;
  private final RatingStore store;
  private final java.util.ResourceBundle bundle = Lizzie.resourceBundle;

  // State, on the event thread only.
  private List<OpeningDatabase.GameRef> games = List.of();
  private Set<Integer> current = Set.of();
  private PlayerStrengthChoices choices;
  private boolean loading = true;
  private long loadTicket;
  private Runnable cancelImport;
  private String importStatus;
  private final Map<Integer, GameRating> ratings = new HashMap<>();
  private final Map<Integer, GameRater.Unrated> unrated = new HashMap<>();
  private final Set<Integer> ratable = new LinkedHashSet<>();
  private boolean scanned;
  private RatingRun run;
  private boolean analysing;
  private int runTotal;
  private int runVisits;
  private int runDone;
  private long runStart;
  private String runError;
  private PlayerRatings.Table table = new PlayerRatings.Table(List.of(), List.of());
  private PlayerRatings.Player shown;
  private boolean settingPlayers;
  private final Timer refresh;

  // Components.
  private final JLabel counts = new JLabel(" ");
  private PlayerStrengthKifus kifus;
  private final JButton addKifus = new JButton();
  private PlayerStrengthStyle.Choice depth;
  private final JButton analyse = new JButton();
  private final JProgressBar progress = new JProgressBar();
  private final JPanel progressBand = new JPanel(new BorderLayout(12, 0));
  private final JLabel progressText = new JLabel(" ");
  private PlayerStrengthStyle.Search search;
  private PlayerStrengthStyle.Choice sort;
  private final DefaultListModel<PlayerRatings.Player> playerModel = new DefaultListModel<>();
  private final JList<PlayerRatings.Player> players = new JList<>(playerModel);
  private final JButton samePlayer = new JButton();
  private final JButton names = new JButton();
  private final CardLayout cards = new CardLayout();
  private final JPanel right = new JPanel(cards);
  private final JLabel emptyText = new JLabel(" ", SwingConstants.CENTER);
  private final JLabel playerName = new JLabel(" ");
  private final JPanel playerChips = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
  private final JLabel strengthValue = new JLabel(" ");
  private final JLabel strengthMargin = new JLabel(" ");
  private final JLabel[] tileValues = new JLabel[4];
  private final JLabel[] tileExtras = new JLabel[4];
  private final JPanel[] tiles = new JPanel[4];
  private final PlayerStrengthChart chart;
  private final GamesModel gamesModel;
  private final JTable gamesTable;
  private final JLabel footer = new JLabel(" ");
  private final JPanel content = new JPanel(new BorderLayout());
  private JDialog dialog;
  private Runnable onClose = () -> {};
  private boolean closed;

  PlayerStrengthWindow(
      Window owner,
      PlayerStrengthLibrary library,
      Set<Integer> collections,
      RatingRun.EngineStarter starter,
      Supplier<String> network,
      String foxNicknames,
      BiConsumer<String, Integer> open,
      Function<String, String> text,
      Executor background,
      Consumer<Runnable> post) {
    this.library = library;
    this.folder = library.directory();
    this.choices = PlayerStrengthChoices.load(folder);
    if (collections != null) choices = choices.withCollections(collections);
    this.starter = starter;
    this.network = network;
    this.foxNicknames = foxNicknames == null ? "" : foxNicknames;
    this.open = open;
    this.text = text;
    this.background = background;
    this.post = post;
    this.store = RatingStore.open(folder.resolve(FOLDER));
    this.chart = new PlayerStrengthChart(text);
    // after the texts: the table asks its model for column names at once
    this.gamesModel = new GamesModel();
    this.gamesTable = new JTable(gamesModel);
    refresh = new Timer(REFRESH_MS, e -> rebuild());
    refresh.setRepeats(false);
    build();
    if (!java.awt.GraphicsEnvironment.isHeadless()) {
      dialog =
          new JDialog(owner, text.apply("rating.title"), java.awt.Dialog.ModalityType.MODELESS);
      dialog.setContentPane(content);
      dialog.setSize(1120, 760);
      dialog.setMinimumSize(new Dimension(820, 520));
      dialog.setLocationRelativeTo(owner);
      dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
      dialog.addWindowListener(
          new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosed(java.awt.event.WindowEvent e) {
              close();
            }
          });
      dialog.setVisible(true);
      // the list, not the search field, has the keys at first (no caret in an empty search)
      players.requestFocusInWindow();
    }
    reload();
  }

  /**
   * Opens the window on the library's kifus, with KataGo as set up for analysis.
   *
   * @param collections the collections to show, or null for the ones chosen last time
   */
  static PlayerStrengthWindow open(
      Window owner,
      featurecat.lizzie.explorer.OpeningExplorerService service,
      Set<Integer> collections,
      String foxNicknames,
      BiConsumer<String, Integer> open,
      Function<String, String> text,
      Supplier<Config> config) {
    java.util.concurrent.ExecutorService worker =
        java.util.concurrent.Executors.newSingleThreadExecutor(
            r -> {
              Thread t = new Thread(r, "player-strength");
              t.setDaemon(true);
              t.setPriority(Thread.MIN_PRIORITY);
              return t;
            });
    PlayerStrengthWindow window =
        new PlayerStrengthWindow(
            owner,
            PlayerStrengthLibrary.of(service),
            collections,
            () -> startKataGo(config.get()),
            () -> networkName(config.get()),
            foxNicknames,
            open,
            text,
            worker,
            javax.swing.SwingUtilities::invokeLater);
    window.onClose = worker::shutdown;
    return window;
  }

  /** The window is gone: an import or a list still on its way must not start anything new. */
  void close() {
    closed = true;
    refresh.stop();
    stop();
    onClose.run();
  }

  /**
   * Brings the window to the front (the menus open one window at a time), with the games added to
   * the library since. Only a running analysis is left alone: reading the list again would stop it.
   *
   * @param collections collections to show from now on, or null to keep the window's
   */
  void toFront(Set<Integer> collections) {
    if (collections != null && !collections.equals(kifus.selected())) {
      kifus.choose(collections);
    } else if (run == null || !analysing) {
      reload();
    }
    if (dialog != null) dialog.toFront();
  }

  boolean isOpen() {
    return dialog == null || dialog.isDisplayable();
  }

  // ---- runs

  private int visits() {
    return PlayerStrengthChoices.DEPTHS[depth == null ? choices.depth() : depth.selected()];
  }

  /** Asks the library for the chosen collections' games (and the collections, for the button). */
  private void reload() {
    long ticket = ++loadTicket;
    loading = true;
    updateHeader();
    library.collections(
        list -> {
          if (!closed) kifus.setCollections(list);
        });
    Set<Integer> chosen = kifus.selected();
    library.games(
        chosen,
        list -> {
          if (closed || ticket != loadTicket) return;
          kifus.setCounted(chosen, list.size());
          setGames(list);
        });
  }

  /** The kifu choice changed: remember it and show its games. */
  private void kifusChosen(Set<Integer> ids) {
    choices = choices.withCollections(ids);
    choices.save(folder);
    reload();
  }

  /**
   * Shows these games from now on. Games seen before keep what is known about them; the others are
   * sorted into rated, still to analyse and cannot be rated, without the engine.
   */
  void setGames(List<OpeningDatabase.GameRef> list) {
    stop();
    run = null;
    analysing = false;
    games = List.copyOf(list);
    Set<Integer> ids = new LinkedHashSet<>();
    for (OpeningDatabase.GameRef g : games) {
      ids.add(g.id());
      // its kifu was added again since (an old library): read it this time
      if (g.hasRecord() && unrated.get(g.id()) == GameRater.Unrated.NO_RECORD)
        unrated.remove(g.id());
    }
    current = ids;
    loading = false;
    List<Integer> unseen = new ArrayList<>();
    for (int id : ids) {
      if (!ratings.containsKey(id) && !unrated.containsKey(id) && !ratable.contains(id)) {
        unseen.add(id);
      }
    }
    rebuild();
    if (!unseen.isEmpty()) {
      start(false, unseen);
    } else {
      scanned = true;
      updateHeader();
    }
  }

  /** Games still to analyse at the chosen depth, newest first (the selection's order). */
  List<Integer> toAnalyse() {
    List<Integer> ids = new ArrayList<>();
    for (int id : current) {
      if (!ratable.contains(id)) continue;
      GameRating r = ratings.get(id);
      if (r == null || r.visits() < visits()) ids.add(id);
    }
    return ids;
  }

  private int ratedNow() {
    int n = 0;
    for (int id : current) if (ratings.containsKey(id)) n++;
    return n;
  }

  private Map<Integer, GameRater.Unrated> unratedNow() {
    Map<Integer, GameRater.Unrated> now = new HashMap<>();
    for (int id : current) {
      GameRater.Unrated why = unrated.get(id);
      if (why != null) now.put(id, why);
    }
    return now;
  }

  private void start(boolean withEngine, List<Integer> ids) {
    analysing = withEngine;
    if (withEngine) importStatus = null;
    runTotal = ids.size();
    runVisits = visits();
    runDone = 0;
    runStart = System.nanoTime();
    runError = null;
    RatingRun[] owner = new RatingRun[1];
    RatingRun next =
        new RatingRun(
            ids,
            library,
            store,
            starter,
            visits(),
            withEngine ? network.get() : "",
            listener(owner));
    owner[0] = next;
    run = next;
    updateHeader();
    background.execute(() -> next.run(withEngine));
  }

  /**
   * Hears one run; what a stopped run still reports is kept, only its progress no longer counts.
   */
  private RatingRun.Listener listener(RatingRun[] owner) {
    return new RatingRun.Listener() {
      @Override
      public void rated(int gameId, GameRating rating, boolean wasAnalysed) {
        post.accept(
            () -> {
              ratings.put(gameId, rating);
              ratable.add(gameId);
              // a grade too shallow for this run is only shown: the game itself comes later. One
              // record in two collections is searched once and found in the store the second time.
              if (mine() && rating.visits() >= runVisits) runDone++;
              changed();
            });
      }

      @Override
      public void unrated(int gameId, GameRater.Unrated why) {
        post.accept(
            () -> {
              unrated.put(gameId, why);
              ratable.remove(gameId);
              if (mine()) runDone++;
              changed();
            });
      }

      @Override
      public void pending(int gameId) {
        post.accept(
            () -> {
              ratable.add(gameId);
              if (mine()) runDone++;
              changed();
            });
      }

      @Override
      public void finished(String error) {
        post.accept(
            () -> {
              if (!mine()) return;
              run = null;
              scanned = true;
              runError = error;
              analysing = false;
              rebuild();
            });
      }

      private boolean mine() {
        return run != null && run == owner[0];
      }
    };
  }

  /**
   * A game's news: only the progress is shown at once. The counts and players walk every game, so
   * with 25,000 games doing that for each one kept the window frozen; the timer gathers them.
   */
  private void changed() {
    if (closed) return;
    showRunProgress();
    if (!refresh.isRunning()) refresh.start();
  }

  void stop() {
    RatingRun r = run;
    if (r != null) r.stop();
  }

  private void analyseOrStop() {
    if (run != null) {
      stop();
      return;
    }
    List<Integer> ids = toAnalyse();
    if (!ids.isEmpty()) start(true, GradingOrder.byPlayer(ids, playersOf(directory())));
  }

  // ---- players

  /** Each game's players as the table joins them. */
  private Function<Integer, List<String>> playersOf(PlayerDirectory names) {
    Map<Integer, GameMetadata> meta = new HashMap<>();
    for (OpeningDatabase.GameRef g : games) meta.put(g.id(), g.metadata());
    return id -> {
      GameMetadata m = meta.get(id);
      List<String> out = new ArrayList<>(2);
      if (m != null && !m.blackPlayer().isBlank()) out.add(names.id(m.blackPlayer()));
      if (m != null && !m.whitePlayer().isBlank()) out.add(names.id(m.whitePlayer()));
      return out;
    };
  }

  private PlayerDirectory directory() {
    return PlayerDirectory.of(List.of(readNames()), List.of(foxNicknames, FoxLinks.read(folder)));
  }

  private String readNames() {
    Path file = folder.resolve(NAMES_FILE);
    try {
      return Files.isRegularFile(file) ? Files.readString(file, StandardCharsets.UTF_8) : "";
    } catch (IOException e) {
      return "";
    }
  }

  private void writeNames(String names) {
    try {
      Files.createDirectories(folder);
      Files.writeString(folder.resolve(NAMES_FILE), names, StandardCharsets.UTF_8);
    } catch (IOException e) {
      footer.setText(MessageFormat.format(text.apply("rating.failed"), e.getMessage()));
    }
  }

  /** Pools the rated games by player and refreshes everything shown. */
  void rebuild() {
    refresh.stop();
    long began = System.nanoTime();
    List<PlayerRatings.Game> rated = new ArrayList<>();
    for (OpeningDatabase.GameRef ref : games) {
      GameRating r = ratings.get(ref.id());
      if (r == null) continue;
      GameMetadata m = ref.metadata();
      boolean partial =
          m.source().startsWith("fox:") && r.totalMoves() == SgfGameIndexer.PREFIX_MOVES;
      rated.add(
          new PlayerRatings.Game(
              ref.id(),
              m.date(),
              m.blackPlayer(),
              m.whitePlayer(),
              m.blackRank(),
              m.whiteRank(),
              m.result(),
              partial,
              r));
    }
    table = PlayerRatings.of(rated, directory());
    updateHeader();
    fillPlayers(false);
    // leave the window most of the time while games keep coming in
    int took = (int) ((System.nanoTime() - began) / 1_000_000L);
    refresh.setInitialDelay(Math.max(REFRESH_MS, took * 5));
  }

  /**
   * Fills the list again, keeping what is picked (also several players, about to be joined).
   *
   * @param reveal scroll to the player shown: after a choice of the user's, never when games come
   *     in, which would take the list away under the mouse
   */
  private void fillPlayers(boolean reveal) {
    String keep = shown == null ? null : shown.id();
    String keepName = shown == null ? null : shown.name();
    Set<String> picked = new LinkedHashSet<>();
    for (PlayerRatings.Player p : players.getSelectedValuesList()) picked.add(p.id());
    String query = search == null ? "" : search.getText().trim().toLowerCase(Locale.ROOT);
    List<PlayerRatings.Player> list = new ArrayList<>();
    for (PlayerRatings.Player p : table.players()) {
      if (query.isEmpty()
          || p.names().stream().anyMatch(n -> n.toLowerCase(Locale.ROOT).contains(query))
          || p.name().toLowerCase(Locale.ROOT).contains(query)) {
        list.add(p);
      }
    }
    int order = sort == null ? 0 : sort.selected();
    if (order == 1) {
      list.sort(Comparator.comparingDouble((PlayerRatings.Player p) -> -p.strength()));
    } else if (order == 2) {
      list.sort(Comparator.comparing(PlayerRatings.Player::name));
    }
    playerModel.clear();
    playerModel.addAll(list);
    int index = -1;
    for (int i = 0; i < list.size() && index < 0; i++) {
      if (list.get(i).id().equals(keep)) index = i;
    }
    for (int i = 0; i < list.size() && index < 0; i++) {
      if (list.get(i).names().contains(keepName) || list.get(i).name().equals(keepName)) index = i;
    }
    if (index < 0 && !list.isEmpty()) index = 0;
    showPlayer(index >= 0 ? list.get(index) : null);
    if (index >= 0) {
      List<Integer> selected = new ArrayList<>(List.of(index));
      for (int i = 0; i < list.size(); i++) {
        if (i != index && picked.contains(list.get(i).id())) selected.add(i);
      }
      settingPlayers = true;
      players.setSelectedIndices(selected.stream().mapToInt(Integer::intValue).toArray());
      settingPlayers = false;
      samePlayer.setEnabled(selected.size() >= 2);
      if (reveal) players.ensureIndexIsVisible(index);
    }
  }

  private void showPlayer(PlayerRatings.Player p) {
    // the same player with another game graded: the game picked in the list stays picked
    boolean same = p != null && shown != null && p.id().equals(shown.id());
    int row = same ? gamesTable.getSelectedRow() : -1;
    int pickedGame =
        row < 0 ? -1 : gamesModel.at(gamesTable.convertRowIndexToModel(row)).game().id();
    shown = p;
    if (p == null) {
      emptyText.setText(emptyMessage());
      cards.show(right, "empty");
      chart.show(null);
      gamesModel.show(List.of());
      return;
    }
    playerName.setText(p.name());
    playerChips.removeAll();
    List<String> others = new ArrayList<>(p.names());
    others.remove(p.name());
    for (int i = 0; i < Math.min(4, others.size()); i++) chip(others.get(i));
    if (others.size() > 4) {
      chip("+" + (others.size() - 4)).setToolTipText(join(others.subList(4, others.size())));
    }
    if (!p.declared().isEmpty()) {
      chip(MessageFormat.format(text.apply("rating.declared"), p.declared()));
    }
    playerChips.setVisible(playerChips.getComponentCount() > 0);
    playerChips.revalidate();
    playerChips.repaint();
    strengthValue.setText(PlayerStrengthRankFormatter.format(p.strength(), bundle));
    strengthMargin.setText(
        Double.isFinite(p.margin())
            ? "± " + PlayerStrengthRows.one(p.margin())
            : text.apply("rating.smallSample"));
    strengthValue.setToolTipText(text.apply("rating.strengthTip"));
    strengthMargin.setToolTipText(text.apply("rating.strengthTip"));
    tile(
        0,
        Double.isFinite(p.low())
            ? PlayerStrengthRows.shortRank(p.low(), text)
                + " – "
                + PlayerStrengthRows.shortRank(p.high(), text)
            : "–",
        "",
        null,
        text.apply("rating.rangeTip"));
    double delta = p.recent() - p.strength();
    tile(
        1,
        Double.isFinite(p.recent()) ? PlayerStrengthRows.shortRank(p.recent(), text) : "–",
        Double.isFinite(p.recent()) && Math.abs(delta) >= 0.3
            ? (delta > 0 ? "▲ " : "▼ ") + PlayerStrengthRows.one(Math.abs(delta))
            : "",
        delta > 0 ? PlayerStrengthRows.ACCENT : PlayerStrengthRows.LOST,
        Double.isFinite(p.recent())
            ? text.apply("rating.recentTip") + "<br>" + trend(delta)
            : MessageFormat.format(
                text.apply("rating.recentNeeds"), PlayerRatings.RECENT_MIN_GAMES));
    tile(
        2,
        Math.round(p.firstChoice() * 100) + "%",
        "",
        null,
        text.apply("rating.firstChoiceTip")
            + (p.aiLike() > 0
                ? "<br>" + MessageFormat.format(text.apply("rating.aiLikeGames"), p.aiLike())
                : ""));
    tile(
        3,
        p.wins() + " – " + p.losses(),
        "",
        null,
        text.apply("rating.recordTip")
            + (p.partial() > 0
                ? "<br>" + MessageFormat.format(text.apply("rating.partialGames"), p.partial())
                : ""));
    chart.show(p);
    List<PlayerRatings.Performance> newestFirst = new ArrayList<>(p.games());
    java.util.Collections.reverse(newestFirst);
    gamesModel.show(newestFirst);
    for (int i = 0; pickedGame >= 0 && i < newestFirst.size(); i++) {
      if (newestFirst.get(i).game().id() != pickedGame) continue;
      int view = gamesTable.convertRowIndexToView(i);
      gamesTable.getSelectionModel().setSelectionInterval(view, view);
      break;
    }
    cards.show(right, "player");
  }

  /** A rounded label beside the player's name: another name of theirs, or the records' rank. */
  private JLabel chip(String label) {
    JLabel c =
        new JLabel(label) {
          @Override
          protected void paintComponent(java.awt.Graphics g) {
            java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
            g2.setRenderingHint(
                java.awt.RenderingHints.KEY_ANTIALIASING,
                java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(ExplorerTheme.TRACK);
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
            g2.dispose();
            super.paintComponent(g);
          }
        };
    ExplorerTheme.label(c, false, 13.5f, Font.PLAIN);
    c.setBorder(BorderFactory.createEmptyBorder(3, 9, 3, 9));
    JPanel gap = new JPanel(new BorderLayout());
    gap.setOpaque(false);
    gap.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 6));
    gap.add(c);
    playerChips.add(gap);
    return c;
  }

  private String trend(double delta) {
    if (delta >= 0.3) {
      return MessageFormat.format(text.apply("rating.trendUp"), PlayerStrengthRows.one(delta));
    }
    if (delta <= -0.3) {
      return MessageFormat.format(text.apply("rating.trendDown"), PlayerStrengthRows.one(-delta));
    }
    return text.apply("rating.trendSteady");
  }

  private String emptyMessage() {
    if (loading) return html(text.apply("rating.reading"));
    if (games.isEmpty()) return html(text.apply("rating.noGames"));
    if (!scanned && run != null) return html(text.apply("rating.reading"));
    if (table.players().isEmpty()) {
      return html(
          toAnalyse().isEmpty() ? text.apply("rating.nothingToRate") : text.apply("rating.empty"));
    }
    return html(
        search.getText().isBlank()
            ? text.apply("rating.pickPlayer")
            : text.apply("rating.noMatch"));
  }

  private static String html(String s) {
    return "<html><div style='text-align:center;width:360px'>"
        + s.replace("&", "&amp;").replace("<", "&lt;")
        + "</div></html>";
  }

  private static String join(List<String> names) {
    List<String> shown = names.size() > 6 ? names.subList(0, 6) : names;
    return String.join(", ", shown) + (names.size() > 6 ? ", …" : "");
  }

  private void joinSelected() {
    List<PlayerRatings.Player> picked = new ArrayList<>(players.getSelectedValuesList());
    if (picked.size() < 2) return;
    // shown under the name with the most games; Names… changes it
    picked.sort(Comparator.comparingInt((PlayerRatings.Player p) -> -p.games().size()));
    StringBuilder line = new StringBuilder(picked.get(0).name()).append(" = ");
    for (int i = 1; i < picked.size(); i++) {
      if (i > 1) line.append(", ");
      line.append(picked.get(i).name());
    }
    String names = readNames();
    if (!names.isEmpty() && !names.endsWith("\n")) names += "\n";
    writeNames(names + line + "\n");
    shown = picked.get(0);
    players.clearSelection();
    rebuild();
    players.ensureIndexIsVisible(players.getSelectedIndex());
  }

  private void editNames() {
    JTextArea area = new JTextArea(readNames(), 14, 52);
    area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
    JLabel help =
        new JLabel(html(MessageFormat.format(text.apply("rating.namesHelp"), "柯洁 = 柯潔, kejie")));
    int answer =
        JOptionPane.showConfirmDialog(
            content,
            new Object[] {help, new JScrollPane(area)},
            text.apply("rating.names"),
            JOptionPane.OK_CANCEL_OPTION,
            JOptionPane.PLAIN_MESSAGE);
    if (answer != JOptionPane.OK_OPTION) return;
    writeNames(area.getText().endsWith("\n") ? area.getText() : area.getText() + "\n");
    rebuild();
  }

  // ---- header

  private void updateHeader() {
    int toDo = toAnalyse().size();
    Map<Integer, GameRater.Unrated> notRated = unratedNow();
    long noRecord =
        notRated.values().stream().filter(w -> w == GameRater.Unrated.NO_RECORD).count();
    String count =
        MessageFormat.format(text.apply("rating.status"), count(ratedNow()), count(games.size()));
    if (!notRated.isEmpty()) {
      count +=
          "   ·   " + MessageFormat.format(text.apply("rating.statusUnrated"), notRated.size());
    }
    counts.setText(loading ? text.apply("rating.reading") : count);
    counts.setToolTipText(unratedReasons(notRated));
    boolean running = run != null;
    if (running && analysing) {
      analyse.setText(text.apply("rating.stop"));
      analyse.setEnabled(true);
    } else {
      analyse.setText(MessageFormat.format(text.apply("rating.analyse"), count(toDo)));
      analyse.setEnabled(toDo > 0 && !running);
    }
    if (depth != null) depth.setEnabled(!(running && analysing));
    boolean importing = cancelImport != null;
    addKifus.setText(text.apply(importing ? "rating.stopAdding" : "rating.addKifus"));
    // the bar's holder, not the bar, so the text starts at the edge when no bar shows
    progress.getParent().setVisible(running || importing);
    if (importing || running) {
      showRunProgress();
    } else if (runError != null) {
      progressText.setText(MessageFormat.format(text.apply("rating.failed"), runError));
    } else if (importStatus != null) {
      progressText.setText(importStatus);
    } else if (noRecord > 0) {
      progressText.setText(MessageFormat.format(text.apply("rating.noRecords"), count(noRecord)));
    } else {
      progressText.setText(" ");
    }
    progressBand.setVisible(
        running || importing || runError != null || noRecord > 0 || importStatus != null);
    // one line at most: the games the names list left out, else how games are graded
    footer.setText(
        table.samePlayerGames().isEmpty()
            ? text.apply("rating.note")
            : MessageFormat.format(
                text.apply("rating.samePlayerGames"), table.samePlayerGames().size()));
    footer.setToolTipText(
        "<html><div style='width:420px'>" + text.apply("rating.noteTip") + "</div></html>");
    samePlayer.setEnabled(players.getSelectedValuesList().size() >= 2);
  }

  /** The bar and its line while an import or a run goes on: cheap, shown for every game. */
  private void showRunProgress() {
    progress.setMaximum(Math.max(1, runTotal));
    progress.setValue(runDone);
    if (cancelImport != null) {
      progressText.setText(importStatus);
    } else if (run == null) {
      return;
    } else if (!analysing) {
      progressText.setText(
          MessageFormat.format(text.apply("rating.scanning"), count(runDone), count(runTotal)));
    } else if (runDone == 0) {
      progressText.setText(MessageFormat.format(text.apply("rating.starting"), runTotal));
    } else {
      progressText.setText(
          MessageFormat.format(
              text.apply("rating.progress"), Math.min(runDone + 1, runTotal), runTotal, eta()));
    }
  }

  private static String count(long n) {
    return String.format(Locale.ROOT, "%,d", n);
  }

  private String eta() {
    double perGame = (System.nanoTime() - runStart) / 1e9 / Math.max(1, runDone);
    long minutes = Math.max(1, Math.round(perGame * (runTotal - runDone) / 60));
    return minutes < 60
        ? MessageFormat.format(text.apply("rating.minutes"), minutes)
        : MessageFormat.format(text.apply("rating.hours"), minutes / 60, minutes % 60);
  }

  private String unratedReasons(Map<Integer, GameRater.Unrated> notRated) {
    if (notRated.isEmpty()) return null;
    Map<GameRater.Unrated, Integer> byReason = new EnumMap<>(GameRater.Unrated.class);
    for (GameRater.Unrated why : notRated.values()) byReason.merge(why, 1, Integer::sum);
    StringBuilder tip = new StringBuilder("<html>").append(text.apply("rating.unratedTitle"));
    for (Map.Entry<GameRater.Unrated, Integer> e : byReason.entrySet()) {
      tip.append("<br>")
          .append(e.getValue())
          .append(" · ")
          .append(text.apply("rating.unrated." + e.getKey().name().toLowerCase(Locale.ROOT)));
    }
    return tip.append("</html>").toString();
  }

  // ---- adding kifus

  /**
   * Asks for SGF files, ZIP archives or folders and a collection, then adds them to the library.
   */
  private void addKifusOrStop() {
    if (cancelImport != null) {
      cancelImport.run();
      return;
    }
    javax.swing.JFileChooser chooser = new javax.swing.JFileChooser();
    chooser.setDialogTitle(text.apply("rating.addKifus"));
    chooser.setMultiSelectionEnabled(true);
    chooser.setFileSelectionMode(javax.swing.JFileChooser.FILES_AND_DIRECTORIES);
    chooser.setFileFilter(
        new javax.swing.filechooser.FileNameExtensionFilter("SGF / ZIP", "sgf", "zip"));
    if (chooser.showOpenDialog(content) != javax.swing.JFileChooser.APPROVE_OPTION) return;
    java.io.File[] picked = chooser.getSelectedFiles();
    if (picked == null || picked.length == 0) return;
    java.io.File named = picked[0].isDirectory() ? picked[0] : picked[0].getParentFile();
    Object name =
        JOptionPane.showInputDialog(
            content,
            text.apply("rating.collectionName"),
            text.apply("rating.addKifus"),
            JOptionPane.PLAIN_MESSAGE,
            null,
            null,
            named == null ? text.apply("defaultCollection") : named.getName());
    if (name == null || name.toString().isBlank()) return;
    List<Path> files = new ArrayList<>();
    for (java.io.File f : picked) files.add(f.toPath());
    addKifus(files, name.toString().trim());
  }

  /**
   * Imports into the collection {@code name}, then shows that collection with the others chosen.
   */
  void addKifus(List<Path> files, String name) {
    importStatus = text.apply("rating.adding");
    runError = null;
    cancelImport =
        library.importKifus(
            files,
            name,
            (done, total, added, current) -> {
              if (closed) return;
              importStatus =
                  MessageFormat.format(
                      text.apply("rating.addingProgress"), count(done), count(total), count(added));
              updateHeader();
            },
            report -> {
              if (closed) return;
              cancelImport = null;
              importStatus =
                  MessageFormat.format(
                      text.apply("rating.added"),
                      count(report.gamesAdded()),
                      count(report.duplicates()),
                      count(report.failedGames()));
              library.collections(
                  list -> {
                    if (closed) return;
                    kifus.setCollections(list);
                    Set<Integer> chosen = new LinkedHashSet<>(kifus.selected());
                    if (!chosen.isEmpty()) {
                      list.stream()
                          .filter(c -> c.name().equalsIgnoreCase(name))
                          .forEach(c -> chosen.add(c.id()));
                    }
                    if (!chosen.equals(kifus.selected())) {
                      kifus.choose(chosen);
                    } else {
                      reload();
                    }
                  });
            },
            message -> {
              if (closed) return;
              cancelImport = null;
              importStatus = MessageFormat.format(text.apply("rating.failed"), message);
              updateHeader();
            });
    updateHeader();
  }

  // ---- layout

  private void build() {
    content.setBackground(ExplorerTheme.SURFACE);
    content.add(buildHeader(), BorderLayout.NORTH);
    JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, buildLeft(), buildRight());
    split.setDividerLocation(330);
    split.setResizeWeight(0);
    PlayerStrengthStyle.thinDivider(split);
    content.add(split, BorderLayout.CENTER);
    JPanel foot = new JPanel(new BorderLayout(16, 0));
    foot.setBackground(ExplorerTheme.HEADER);
    foot.setBorder(
        BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(1, 0, 0, 0, ExplorerTheme.BORDER),
            BorderFactory.createEmptyBorder(9, 16, 9, 16)));
    ExplorerTheme.label(counts, false, 14f, Font.PLAIN);
    ExplorerTheme.label(footer, false, 14f, Font.PLAIN);
    footer.setHorizontalAlignment(SwingConstants.RIGHT);
    // slack for scaled screens, where text can draw a little wider than it measured
    footer.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 8));
    foot.add(counts, BorderLayout.WEST);
    foot.add(footer, BorderLayout.CENTER);
    content.add(foot, BorderLayout.SOUTH);
    updateHeader();
    showPlayer(null);
  }

  private JComponent buildHeader() {
    JPanel header = new JPanel(new BorderLayout(14, 0));
    header.setBackground(ExplorerTheme.HEADER);
    header.setBorder(
        BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 0, 1, 0, ExplorerTheme.BORDER),
            BorderFactory.createEmptyBorder(12, 16, 12, 16)));
    JPanel lead = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
    lead.setOpaque(false);
    JLabel title = new JLabel(text.apply("rating.title"));
    ExplorerTheme.label(title, false, 20f, Font.BOLD);
    title.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 20));
    lead.add(title);
    kifus = new PlayerStrengthKifus(choices.collections(), text, this::kifusChosen);
    lead.add(kifus);
    lead.add(Box.createHorizontalStrut(8));
    addKifus.setToolTipText(text.apply("rating.addKifusTip"));
    addKifus.addActionListener(e -> addKifusOrStop());
    lead.add(PlayerStrengthStyle.quiet(addKifus));
    header.add(lead, BorderLayout.CENTER);

    JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
    actions.setOpaque(false);
    depth =
        new PlayerStrengthStyle.Choice(
            new String[] {
              text.apply("rating.depthQuick"),
              text.apply("rating.depthFast"),
              text.apply("rating.depthNormal"),
              text.apply("rating.depthPrecise")
            },
            choices.depth(),
            i -> {
              choices = choices.withDepth(i);
              choices.save(folder);
              updateHeader();
            });
    depth.setToolTipText(text.apply("rating.depthTip"));
    PlayerStrengthStyle.primary(analyse);
    analyse.addActionListener(e -> analyseOrStop());
    actions.add(depth);
    actions.add(analyse);
    header.add(actions, BorderLayout.EAST);

    progressBand.setOpaque(false);
    progressBand.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));
    progress.setPreferredSize(new Dimension(220, 6));
    progress.setBorderPainted(false);
    progress.setForeground(PlayerStrengthRows.ACCENT);
    progress.setBackground(ExplorerTheme.TRACK);
    ExplorerTheme.label(progressText, false, 14f, Font.PLAIN);
    JPanel bar = new JPanel(new java.awt.GridBagLayout());
    bar.setOpaque(false);
    bar.add(progress);
    progressBand.add(bar, BorderLayout.WEST);
    progressBand.add(progressText, BorderLayout.CENTER);
    header.add(progressBand, BorderLayout.SOUTH);
    return header;
  }

  private JComponent buildLeft() {
    JPanel left = new JPanel(new BorderLayout());
    left.setBackground(ExplorerTheme.SURFACE);
    left.setMinimumSize(new Dimension(240, 100));
    JPanel tools = new JPanel(new BorderLayout(6, 0));
    tools.setBackground(ExplorerTheme.SURFACE);
    tools.setBorder(BorderFactory.createEmptyBorder(10, 10, 8, 10));
    search = new PlayerStrengthStyle.Search(text.apply("rating.search"));
    search
        .getDocument()
        .addDocumentListener(
            new DocumentListener() {
              @Override
              public void insertUpdate(DocumentEvent e) {
                fillPlayers(true);
              }

              @Override
              public void removeUpdate(DocumentEvent e) {
                fillPlayers(true);
              }

              @Override
              public void changedUpdate(DocumentEvent e) {
                fillPlayers(true);
              }
            });
    sort =
        new PlayerStrengthStyle.Choice(
            new String[] {
              text.apply("rating.sortGames"),
              text.apply("rating.sortStrength"),
              text.apply("rating.sortName")
            },
            choices.sort(),
            i -> {
              choices = choices.withSort(i);
              choices.save(folder);
              fillPlayers(true);
            });
    tools.add(search, BorderLayout.CENTER);
    tools.add(sort, BorderLayout.EAST);
    left.add(tools, BorderLayout.NORTH);

    players.setCellRenderer(new PlayerStrengthRows(text));
    players.setFixedCellHeight(PlayerStrengthRows.HEIGHT);
    players.setBackground(ExplorerTheme.SURFACE);
    players.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
    players.addListSelectionListener(
        e -> {
          if (e.getValueIsAdjusting() || settingPlayers) return;
          samePlayer.setEnabled(players.getSelectedValuesList().size() >= 2);
          PlayerRatings.Player p = players.getSelectedValue();
          if (p != null && p != shown) showPlayer(p);
        });
    JScrollPane scroll = PlayerStrengthStyle.scroll(new JScrollPane(players));
    scroll.setBorder(BorderFactory.createMatteBorder(1, 0, 1, 0, ExplorerTheme.BORDER));
    JPanel bottom = new JPanel(new GridLayout(1, 2, 8, 0));
    bottom.setBackground(ExplorerTheme.SURFACE);
    bottom.setBorder(BorderFactory.createEmptyBorder(8, 10, 10, 10));
    samePlayer.setText(text.apply("rating.samePlayer"));
    samePlayer.setToolTipText(text.apply("rating.samePlayerHint"));
    samePlayer.setEnabled(false);
    samePlayer.addActionListener(e -> joinSelected());
    names.setText(text.apply("rating.names"));
    names.setToolTipText(text.apply("rating.namesTip"));
    names.addActionListener(e -> editNames());
    bottom.add(PlayerStrengthStyle.quiet(samePlayer));
    bottom.add(PlayerStrengthStyle.quiet(names));
    // whole rows only, the buttons right under the last one
    left.add(
        PlayerStrengthStyle.wholeRows(scroll, PlayerStrengthRows.HEIGHT, () -> 0, bottom),
        BorderLayout.CENTER);
    return left;
  }

  private JComponent buildRight() {
    right.setBackground(ExplorerTheme.SURFACE);
    JPanel empty = new JPanel(new BorderLayout());
    empty.setBackground(ExplorerTheme.SURFACE);
    ExplorerTheme.label(emptyText, false, 16f, Font.PLAIN);
    empty.add(emptyText, BorderLayout.CENTER);
    right.add(empty, "empty");

    JPanel player = new JPanel(new BorderLayout(0, 14));
    player.setBackground(ExplorerTheme.SURFACE);
    player.setBorder(BorderFactory.createEmptyBorder(16, 20, 14, 20));
    JPanel top = new JPanel(new BorderLayout(0, 14));
    top.setOpaque(false);

    // the name with its other names beside it, the strength large on the right
    JPanel hero = new JPanel(new BorderLayout(16, 0));
    hero.setOpaque(false);
    JPanel who = new JPanel(new BorderLayout(0, 8));
    who.setOpaque(false);
    ExplorerTheme.label(playerName, false, 28f, Font.BOLD);
    playerChips.setOpaque(false);
    who.add(playerName, BorderLayout.NORTH);
    who.add(playerChips, BorderLayout.CENTER);
    hero.add(who, BorderLayout.CENTER);
    JPanel level = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 0));
    level.setOpaque(false);
    ExplorerTheme.label(strengthValue, false, 36f, Font.BOLD);
    strengthValue.setForeground(PlayerStrengthRows.ACCENT);
    ExplorerTheme.label(strengthMargin, false, 17f, Font.PLAIN);
    strengthMargin.setBorder(BorderFactory.createEmptyBorder(14, 10, 0, 0));
    level.add(strengthValue);
    level.add(strengthMargin);
    hero.add(level, BorderLayout.EAST);
    top.add(hero, BorderLayout.NORTH);

    JPanel row = new JPanel(new GridLayout(1, 4, 10, 0));
    row.setOpaque(false);
    for (int i = 0; i < TILES.length; i++) row.add(buildTile(i, TILES[i]));
    top.add(row, BorderLayout.CENTER);
    player.add(top, BorderLayout.NORTH);

    JPanel middle = new JPanel(new BorderLayout(0, 12));
    middle.setOpaque(false);
    chart.setBorder(BorderFactory.createLineBorder(ExplorerTheme.BORDER));
    chart.onPick(this::pickGame);
    middle.add(chart, BorderLayout.NORTH);
    buildGamesTable();
    JScrollPane scroll = PlayerStrengthStyle.scroll(new JScrollPane(gamesTable));
    scroll.setBorder(BorderFactory.createLineBorder(ExplorerTheme.BORDER));
    scroll.setPreferredSize(new Dimension(400, 160));
    scroll.setToolTipText(text.apply("rating.openHint"));
    gamesTable.setToolTipText(text.apply("rating.openHint"));
    middle.add(
        PlayerStrengthStyle.wholeRows(
            scroll,
            gamesTable.getRowHeight(),
            () -> gamesTable.getTableHeader().getPreferredSize().height,
            null),
        BorderLayout.CENTER);
    player.add(middle, BorderLayout.CENTER);
    right.add(player, "player");
    return right;
  }

  /** A figure in a box: its name on top, the value large under it, details on hover. */
  private JComponent buildTile(int i, String key) {
    JPanel tile = new JPanel(new BorderLayout(0, 4));
    tile.setBackground(ExplorerTheme.SURFACE_ALT);
    tile.setBorder(
        BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(ExplorerTheme.BORDER),
            BorderFactory.createEmptyBorder(10, 14, 12, 14)));
    JLabel caption = new JLabel(text.apply("rating." + key));
    ExplorerTheme.label(caption, true, 14f, Font.PLAIN);
    tileValues[i] = new JLabel(" ");
    ExplorerTheme.label(tileValues[i], false, 24f, Font.BOLD);
    tileExtras[i] = new JLabel("");
    ExplorerTheme.label(tileExtras[i], false, 15f, Font.BOLD);
    tileExtras[i].setBorder(BorderFactory.createEmptyBorder(6, 10, 0, 0));
    JPanel value = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
    value.setOpaque(false);
    value.add(tileValues[i]);
    value.add(tileExtras[i]);
    tile.add(caption, BorderLayout.NORTH);
    tile.add(value, BorderLayout.CENTER);
    tiles[i] = tile;
    return tile;
  }

  private void tile(int i, String value, String extra, Color extraColor, String tip) {
    tileValues[i].setText(value);
    tileExtras[i].setText(extra);
    if (extraColor != null) tileExtras[i].setForeground(extraColor);
    tiles[i].setToolTipText("<html>" + tip + "</html>");
  }

  private void buildGamesTable() {
    ExplorerTheme.table(gamesTable);
    PlayerStrengthStyle.header(gamesTable);
    gamesTable.setShowHorizontalLines(false);
    gamesTable.setIntercellSpacing(new Dimension(0, 0));
    gamesTable.setRowHeight(26);
    gamesTable.setFillsViewportHeight(true);
    gamesTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    TableRowSorter<GamesModel> sorter = new TableRowSorter<>(gamesModel);
    gamesTable.setRowSorter(sorter);
    DefaultTableCellRenderer cells =
        new DefaultTableCellRenderer() {
          @Override
          public Component getTableCellRendererComponent(
              JTable t, Object value, boolean selected, boolean focus, int row, int column) {
            super.getTableCellRendererComponent(t, value, selected, false, row, column);
            setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 10));
            setIcon(value instanceof Colour c ? new StoneIcon(c.black()) : null);
            if (!selected) {
              setBackground(row % 2 == 1 ? ExplorerTheme.SURFACE_ALT : ExplorerTheme.SURFACE);
            }
            Color color = ExplorerTheme.TEXT;
            if (value instanceof Outcome o && !selected && o.value() != 0) {
              color = o.value() > 0 ? PlayerStrengthRows.ACCENT : PlayerStrengthRows.LOST;
            }
            setForeground(color);
            return this;
          }

          @Override
          protected void setValue(Object value) {
            setText(cellText(value, this));
          }
        };
    for (int c = 0; c < gamesModel.getColumnCount(); c++) {
      gamesTable.getColumnModel().getColumn(c).setCellRenderer(cells);
    }
    // date, colour, opponent, level, first choice, result, note: the opponent and note give way
    int[] widths = {104, 92, 150, 76, 112, 70, 150};
    int[] least = {100, 88, 80, 70, 100, 60, 60};
    for (int c = 0; c < widths.length; c++) {
      gamesTable.getColumnModel().getColumn(c).setPreferredWidth(widths[c]);
      gamesTable.getColumnModel().getColumn(c).setMinWidth(least[c]);
    }
    gamesTable
        .getSelectionModel()
        .addListSelectionListener(
            e -> {
              int row = gamesTable.getSelectedRow();
              if (!e.getValueIsAdjusting() && row >= 0) {
                chart.pick(gamesModel.at(gamesTable.convertRowIndexToModel(row)));
              }
            });
    gamesTable.addMouseListener(
        new java.awt.event.MouseAdapter() {
          @Override
          public void mouseClicked(java.awt.event.MouseEvent e) {
            int row = gamesTable.rowAtPoint(e.getPoint());
            if (e.getClickCount() == 2 && row >= 0) openGameAt(row);
          }
        });
  }

  private String cellText(Object value, DefaultTableCellRenderer cell) {
    cell.setHorizontalAlignment(SwingConstants.LEFT);
    if (value instanceof Level l) {
      cell.setHorizontalAlignment(SwingConstants.RIGHT);
      return PlayerStrengthRows.shortRank(l.value(), text);
    }
    if (value instanceof Share s) {
      cell.setHorizontalAlignment(SwingConstants.RIGHT);
      return Math.round(s.value() * 100) + "%";
    }
    if (value instanceof Outcome o) return resultText(o.value(), text);
    if (value instanceof Colour c) return text.apply(c.black() ? "colBlack" : "colWhite");
    if (value instanceof DateCell d) return d.text();
    return value == null ? "" : value.toString();
  }

  static String resultText(int outcome, Function<String, String> text) {
    return outcome > 0 ? text.apply("rating.won") : outcome < 0 ? text.apply("rating.lost") : "–";
  }

  private void pickGame(PlayerRatings.Performance p) {
    int model = gamesModel.indexOf(p);
    if (model < 0) return;
    int view = gamesTable.convertRowIndexToView(model);
    gamesTable.getSelectionModel().setSelectionInterval(view, view);
    gamesTable.scrollRectToVisible(gamesTable.getCellRect(view, 0, true));
  }

  /** Opens the game in a row of the games list in the main window. */
  void openGameAt(int viewRow) {
    int id = gamesModel.at(gamesTable.convertRowIndexToModel(viewRow)).game().id();
    background.execute(
        () -> {
          String record;
          try {
            record = library.load(id);
          } catch (IOException e) {
            record = null;
          }
          String found = record;
          post.accept(
              () -> {
                if (found != null) open.accept(found, 0);
              });
        });
  }

  /** A small stone for the colour column. */
  record StoneIcon(boolean black) implements javax.swing.Icon {
    @Override
    public void paintIcon(Component c, java.awt.Graphics g, int x, int y) {
      java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
      g2.setRenderingHint(
          java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
      g2.setColor(black ? new Color(0x14, 0x14, 0x16) : new Color(0xF4, 0xF2, 0xEC));
      g2.fillOval(x, y, 12, 12);
      g2.setColor(black ? new Color(0xB7, 0xBC, 0xC4) : new Color(0x9A, 0x96, 0x8C));
      g2.setStroke(new java.awt.BasicStroke(black ? 1.4f : 1f));
      g2.drawOval(x, y, 12, 12);
      g2.dispose();
    }

    @Override
    public int getIconWidth() {
      return 17;
    }

    @Override
    public int getIconHeight() {
      return 13;
    }
  }

  // ---- table model

  record Level(double value) implements Comparable<Level> {
    @Override
    public int compareTo(Level o) {
      return Double.compare(value, o.value);
    }
  }

  record Share(double value) implements Comparable<Share> {
    @Override
    public int compareTo(Share o) {
      return Double.compare(value, o.value);
    }
  }

  record Outcome(int value) implements Comparable<Outcome> {
    @Override
    public int compareTo(Outcome o) {
      return Integer.compare(value, o.value);
    }
  }

  record Colour(boolean black) implements Comparable<Colour> {
    @Override
    public int compareTo(Colour o) {
      return Boolean.compare(black, o.black);
    }
  }

  record DateCell(String text, String key) implements Comparable<DateCell> {
    @Override
    public int compareTo(DateCell o) {
      return key.compareTo(o.key);
    }
  }

  /** The picked player's games, newest first. */
  final class GamesModel extends AbstractTableModel {
    private List<PlayerRatings.Performance> rows = List.of();

    void show(List<PlayerRatings.Performance> games) {
      rows = games;
      fireTableDataChanged();
    }

    PlayerRatings.Performance at(int row) {
      return rows.get(row);
    }

    int indexOf(PlayerRatings.Performance p) {
      return rows.indexOf(p);
    }

    @Override
    public int getRowCount() {
      return rows.size();
    }

    @Override
    public int getColumnCount() {
      return 7;
    }

    @Override
    public String getColumnName(int c) {
      String[] keys = {
        "colDate",
        "rating.colColour",
        "rating.colOpponent",
        "rating.colLevel",
        "rating.colFirstChoice",
        "colResult",
        "rating.colNote"
      };
      return text.apply(keys[c]);
    }

    /** The sorter compares cells by their text unless it is told they are comparable. */
    @Override
    public Class<?> getColumnClass(int c) {
      return switch (c) {
        case 0 -> DateCell.class;
        case 1 -> Colour.class;
        case 3 -> Level.class;
        case 4 -> Share.class;
        case 5 -> Outcome.class;
        default -> String.class;
      };
    }

    @Override
    public Object getValueAt(int r, int c) {
      PlayerRatings.Performance p = rows.get(r);
      return switch (c) {
        case 0 -> new DateCell(p.game().date(), sortKey(p, r));
        case 1 -> new Colour(p.black());
        case 2 -> p.opponent();
        case 3 -> new Level(p.rank());
        case 4 -> new Share(p.side().firstChoice());
        case 5 -> new Outcome(p.outcome());
        default -> note(p);
      };
    }

    private String sortKey(PlayerRatings.Performance p, int r) {
      // newest first in the model: a later row sorts as older among equal dates
      return PlayerRatings.dateKey(p.game().date())
          + String.format(Locale.ROOT, "|%08d", rows.size() - r);
    }

    private String note(PlayerRatings.Performance p) {
      List<String> notes = new ArrayList<>();
      if (p.aiLike()) notes.add(text.apply("rating.aiLike"));
      if (p.game().partial()) notes.add(text.apply("rating.partial"));
      return String.join(", ", notes);
    }
  }

  // ---- engine

  /**
   * Starts the KataGo set up for analysis in its analysis mode, one thread per position: every turn
   * of every game is a search of its own.
   */
  static GameEngine startKataGo(Config config) throws IOException {
    return GameEngine.start(
        HuntEngineCommand.oneThreadPerSearch(command(config), HuntEngineCommand.FILES));
  }

  /** The network's file name, as stored with each rating. */
  static String networkName(Config config) {
    try {
      List<String> parts = command(config);
      int at = parts.indexOf("-model");
      return at >= 0 && at + 1 < parts.size()
          ? Path.of(parts.get(at + 1)).getFileName().toString()
          : "";
    } catch (IOException | RuntimeException e) {
      return "";
    }
  }

  private static List<String> command(Config config) throws IOException {
    AnalysisEngineCommandHelper.Result r =
        AnalysisEngineCommandHelper.resolveHumanSlCommand(config);
    if (!r.isSuccess()) throw new IOException(r.getMessage());
    List<String> parts = new ArrayList<>(Utils.splitCommand(r.getCommand()));
    for (int i = 0; i < parts.size(); i++) {
      if ("gtp".equalsIgnoreCase(parts.get(i))) parts.set(i, "analysis");
    }
    return parts;
  }

  // ---- for tests

  JComponent content() {
    return content;
  }

  JList<PlayerRatings.Player> players() {
    return players;
  }

  JTable gamesTable() {
    return gamesTable;
  }

  JButton analyseButton() {
    return analyse;
  }

  JLabel counts() {
    return counts;
  }

  JButton samePlayerButton() {
    return samePlayer;
  }

  String tileValue(int i) {
    return tileValues[i].getText();
  }

  PlayerStrengthKifus kifus() {
    return kifus;
  }

  JLabel progressText() {
    return progressText;
  }
}
