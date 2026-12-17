package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import featurecat.lizzie.explorer.FoxLinks;
import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.OpeningDatabase;
import featurecat.lizzie.explorer.SgfGameIndexer;
import featurecat.lizzie.rating.GameEngine;
import featurecat.lizzie.rating.GameRater;
import featurecat.lizzie.rating.GameRating;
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
import javax.swing.BoxLayout;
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
 * Player strength from the Opening Explorer's games (its ⋯ menu): every game in the explorer's
 * selection is graded once by the strength model trained on 涨棋网 grades ("played at about 5 dan this
 * game"), and each player's games are pooled under one name, whatever spelling or account the
 * records use. Players on the left; the picked player's figures, level per game and games on the
 * right.
 */
final class PlayerStrengthWindow {
  /** Search depths offered, in visits per position; the middle one is the default. */
  static final int[] DEPTHS = {64, 200, 500};

  static final String NAMES_FILE = "player-names.txt";
  static final String FOLDER = "ratings";

  private final Path folder;
  private final List<OpeningDatabase.GameRef> games;
  private final RatingRun.Records records;
  private final RatingRun.EngineStarter starter;
  private final Supplier<String> network;
  private final String foxNicknames;
  private final BiConsumer<String, Integer> open;
  private final Function<String, String> text;
  private final Executor background;
  private final Consumer<Runnable> post;
  private final RatingStore store;
  private final java.util.ResourceBundle bundle =
      java.util.ResourceBundle.getBundle("l10n.DisplayStrings");

  // State, on the event thread only.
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
  private final Timer refresh;

  // Components.
  private final JLabel counts = new JLabel(" ");
  private PlayerStrengthStyle.Choice depth;
  private final JButton analyse = new JButton();
  private final JProgressBar progress = new JProgressBar();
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
  private final JLabel playerAliases = new JLabel(" ");
  private final JLabel[] tileValues = new JLabel[5];
  private final JLabel[] tileNotes = new JLabel[5];
  private final PlayerStrengthChart chart;
  private final GamesModel gamesModel;
  private final JTable gamesTable;
  private final JLabel footer = new JLabel(" ");
  private final JPanel content = new JPanel(new BorderLayout());
  private JDialog dialog;
  private Runnable onClose = () -> {};

  PlayerStrengthWindow(
      Window owner,
      Path folder,
      List<OpeningDatabase.GameRef> games,
      RatingRun.Records records,
      RatingRun.EngineStarter starter,
      Supplier<String> network,
      String foxNicknames,
      BiConsumer<String, Integer> open,
      Function<String, String> text,
      Executor background,
      Consumer<Runnable> post) {
    this.folder = folder;
    this.games = List.copyOf(games);
    this.records = records;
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
    refresh = new Timer(300, e -> rebuild());
    refresh.setRepeats(false);
    build();
    if (!java.awt.GraphicsEnvironment.isHeadless()) {
      dialog =
          new JDialog(owner, text.apply("rating.title"), java.awt.Dialog.ModalityType.MODELESS);
      dialog.setContentPane(content);
      dialog.setSize(1040, 700);
      dialog.setMinimumSize(new Dimension(760, 480));
      dialog.setLocationRelativeTo(owner);
      dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
      dialog.addWindowListener(
          new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosed(java.awt.event.WindowEvent e) {
              stop();
              onClose.run();
            }
          });
      dialog.setVisible(true);
      // the list, not the search field, has the keys at first (no caret in an empty search)
      players.requestFocusInWindow();
    }
    scan();
  }

  /** Opens the window on the explorer's games, with KataGo as set up for analysis. */
  static PlayerStrengthWindow open(
      Window owner,
      featurecat.lizzie.explorer.OpeningExplorerService service,
      List<OpeningDatabase.GameRef> games,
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
            service.directory(),
            games,
            service::recordNow,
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

  /** Brings the window to the front (the menu opens one window at a time). */
  void toFront() {
    if (dialog != null) dialog.toFront();
  }

  boolean isOpen() {
    return dialog == null || dialog.isDisplayable();
  }

  // ---- runs

  private int visits() {
    return DEPTHS[depth == null ? 1 : depth.selected()];
  }

  /** Sorts the games into rated, still to analyse and cannot be rated, without the engine. */
  private void scan() {
    start(false, games.stream().map(OpeningDatabase.GameRef::id).toList());
  }

  /** Games still to analyse at the chosen depth, newest first (the selection's order). */
  List<Integer> toAnalyse() {
    List<Integer> ids = new ArrayList<>();
    for (int id : ratable) {
      GameRating r = ratings.get(id);
      if (r == null || r.visits() < visits()) ids.add(id);
    }
    return ids;
  }

  private void start(boolean withEngine, List<Integer> ids) {
    analysing = withEngine;
    runTotal = ids.size();
    runVisits = visits();
    runDone = 0;
    runStart = System.nanoTime();
    runError = null;
    RatingRun current =
        new RatingRun(
            ids, records, store, starter, visits(), withEngine ? network.get() : "", listener());
    run = current;
    updateHeader();
    background.execute(() -> current.run(withEngine));
  }

  private RatingRun.Listener listener() {
    return new RatingRun.Listener() {
      @Override
      public void rated(int gameId, GameRating rating, boolean wasAnalysed) {
        post.accept(
            () -> {
              ratings.put(gameId, rating);
              ratable.add(gameId);
              if (wasAnalysed || !analysing && rating.visits() >= runVisits) runDone++;
              changed();
            });
      }

      @Override
      public void unrated(int gameId, GameRater.Unrated why) {
        post.accept(
            () -> {
              unrated.put(gameId, why);
              ratable.remove(gameId);
              runDone++;
              changed();
            });
      }

      @Override
      public void pending(int gameId) {
        post.accept(
            () -> {
              ratable.add(gameId);
              runDone++;
              changed();
            });
      }

      @Override
      public void finished(String error) {
        post.accept(
            () -> {
              run = null;
              scanned = true;
              runError = error;
              analysing = false;
              rebuild();
            });
      }
    };
  }

  private void changed() {
    updateHeader();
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
    if (!ids.isEmpty()) start(true, ids);
  }

  // ---- players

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
    fillPlayers();
  }

  private void fillPlayers() {
    String keep = shown == null ? null : shown.id();
    String keepName = shown == null ? null : shown.name();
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
    if (index < 0 && !list.isEmpty() && keep == null) index = 0;
    if (index >= 0) {
      players.setSelectedIndex(index);
      players.ensureIndexIsVisible(index);
    }
    showPlayer(index >= 0 ? list.get(index) : null);
  }

  private void showPlayer(PlayerRatings.Player p) {
    shown = p;
    if (p == null) {
      emptyText.setText(emptyMessage());
      cards.show(right, "empty");
      chart.show(null);
      gamesModel.show(List.of());
      return;
    }
    playerName.setText(p.name());
    List<String> others = new ArrayList<>(p.names());
    others.remove(p.name());
    String aliases =
        others.isEmpty()
            ? ""
            : MessageFormat.format(text.apply("rating.alsoKnownAs"), join(others));
    if (!p.declared().isEmpty()) {
      String declared = MessageFormat.format(text.apply("rating.declared"), p.declared());
      aliases = aliases.isEmpty() ? declared : aliases + "   ·   " + declared;
    }
    playerAliases.setText(aliases.isEmpty() ? " " : aliases);
    tile(
        0,
        PlayerStrengthRankFormatter.format(p.strength(), bundle),
        Double.isFinite(p.margin())
            ? "± " + PlayerStrengthRows.one(p.margin())
            : text.apply("rating.smallSample"));
    tile(
        1,
        Double.isFinite(p.low())
            ? PlayerStrengthRows.shortRank(p.low(), text)
                + " – "
                + PlayerStrengthRows.shortRank(p.high(), text)
            : "–",
        text.apply("rating.rangeNote"));
    tile(
        2,
        Double.isFinite(p.recent()) ? PlayerStrengthRows.shortRank(p.recent(), text) : "–",
        Double.isFinite(p.recent())
            ? trend(p.recent() - p.strength())
            : MessageFormat.format(
                text.apply("rating.recentNeeds"), PlayerRatings.RECENT_MIN_GAMES));
    tile(
        3,
        Math.round(p.firstChoice() * 100) + "%",
        p.aiLike() > 0
            ? MessageFormat.format(text.apply("rating.aiLikeGames"), p.aiLike())
            : text.apply("rating.firstChoiceNote"));
    tile(
        4,
        p.wins() + " – " + p.losses(),
        p.partial() > 0
            ? MessageFormat.format(text.apply("rating.partialGames"), p.partial())
            : MessageFormat.format(text.apply("rating.games"), p.games().size()));
    chart.show(p);
    List<PlayerRatings.Performance> newestFirst = new ArrayList<>(p.games());
    java.util.Collections.reverse(newestFirst);
    gamesModel.show(newestFirst);
    cards.show(right, "player");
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
    if (games.isEmpty()) return html(text.apply("rating.noGames"));
    if (!scanned && run != null) return html(text.apply("rating.reading"));
    if (table.players().isEmpty()) {
      return html(
          ratable.isEmpty() ? text.apply("rating.nothingToRate") : text.apply("rating.empty"));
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
    rebuild();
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
    String count =
        MessageFormat.format(
            text.apply("rating.counts"), games.size(), ratings.size(), toDo, unrated.size());
    counts.setText(count);
    counts.setToolTipText(unratedReasons());
    boolean running = run != null;
    if (running) {
      analyse.setText(text.apply("rating.stop"));
      analyse.setEnabled(true);
    } else {
      analyse.setText(MessageFormat.format(text.apply("rating.analyse"), toDo));
      analyse.setEnabled(toDo > 0);
    }
    if (depth != null) depth.setEnabled(!running);
    progress.setVisible(running);
    progress.setMaximum(Math.max(1, runTotal));
    progress.setValue(runDone);
    if (running && analysing) {
      progressText.setText(
          runDone == 0
              ? MessageFormat.format(text.apply("rating.starting"), runTotal)
              : MessageFormat.format(
                  text.apply("rating.progress"), Math.min(runDone + 1, runTotal), runTotal, eta()));
    } else if (running) {
      progressText.setText(MessageFormat.format(text.apply("rating.scanning"), runDone, runTotal));
    } else if (runError != null) {
      progressText.setText(MessageFormat.format(text.apply("rating.failed"), runError));
    } else {
      progressText.setText(" ");
    }
    progressText.setVisible(running || runError != null);
    String note = text.apply("rating.note");
    if (!table.samePlayerGames().isEmpty()) {
      note +=
          " "
              + MessageFormat.format(
                  text.apply("rating.samePlayerGames"), table.samePlayerGames().size());
    }
    footer.setText("<html>" + note.replace("&", "&amp;").replace("<", "&lt;") + "</html>");
    footer.setToolTipText(
        "<html><div style='width:420px'>" + text.apply("rating.noteTip") + "</div></html>");
    samePlayer.setEnabled(players.getSelectedValuesList().size() >= 2);
  }

  private String eta() {
    double perGame = (System.nanoTime() - runStart) / 1e9 / Math.max(1, runDone);
    long minutes = Math.max(1, Math.round(perGame * (runTotal - runDone) / 60));
    return minutes < 60
        ? MessageFormat.format(text.apply("rating.minutes"), minutes)
        : MessageFormat.format(text.apply("rating.hours"), minutes / 60, minutes % 60);
  }

  private String unratedReasons() {
    if (unrated.isEmpty()) return null;
    Map<GameRater.Unrated, Integer> byReason = new EnumMap<>(GameRater.Unrated.class);
    for (GameRater.Unrated why : unrated.values()) byReason.merge(why, 1, Integer::sum);
    StringBuilder tip = new StringBuilder("<html>").append(text.apply("rating.unratedTitle"));
    for (Map.Entry<GameRater.Unrated, Integer> e : byReason.entrySet()) {
      tip.append("<br>")
          .append(e.getValue())
          .append(" · ")
          .append(text.apply("rating.unrated." + e.getKey().name().toLowerCase(Locale.ROOT)));
    }
    return tip.append("</html>").toString();
  }

  // ---- layout

  private void build() {
    content.setBackground(ExplorerTheme.SURFACE);
    content.add(buildHeader(), BorderLayout.NORTH);
    JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, buildLeft(), buildRight());
    split.setDividerLocation(320);
    split.setResizeWeight(0);
    split.setBorder(BorderFactory.createEmptyBorder());
    split.setDividerSize(1);
    split.setBackground(ExplorerTheme.BORDER);
    content.add(split, BorderLayout.CENTER);
    footer.setBorder(
        BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(1, 0, 0, 0, ExplorerTheme.BORDER),
            BorderFactory.createEmptyBorder(8, 14, 8, 14)));
    ExplorerTheme.label(footer, true, 12.5f, Font.PLAIN);
    footer.setOpaque(true);
    footer.setBackground(ExplorerTheme.HEADER);
    content.add(footer, BorderLayout.SOUTH);
    updateHeader();
    showPlayer(null);
  }

  private JComponent buildHeader() {
    JPanel header = new JPanel(new BorderLayout(12, 0));
    header.setBackground(ExplorerTheme.HEADER);
    header.setBorder(BorderFactory.createEmptyBorder(12, 16, 10, 16));
    JPanel titles = new JPanel(new BorderLayout(0, 3));
    titles.setOpaque(false);
    JLabel title = new JLabel(text.apply("rating.title"));
    ExplorerTheme.label(title, false, 18f, Font.BOLD);
    titles.add(title, BorderLayout.NORTH);
    ExplorerTheme.label(counts, true, 13f, Font.PLAIN);
    titles.add(counts, BorderLayout.CENTER);
    header.add(titles, BorderLayout.CENTER);

    JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
    actions.setOpaque(false);
    JLabel depthLabel = new JLabel(text.apply("rating.depth"));
    ExplorerTheme.label(depthLabel, true, 13f, Font.PLAIN);
    depth =
        new PlayerStrengthStyle.Choice(
            new String[] {
              text.apply("rating.depthFast"),
              text.apply("rating.depthNormal"),
              text.apply("rating.depthPrecise")
            },
            1,
            i -> updateHeader());
    depth.setToolTipText(text.apply("rating.depthTip"));
    PlayerStrengthStyle.primary(analyse);
    analyse.addActionListener(e -> analyseOrStop());
    actions.add(depthLabel);
    actions.add(depth);
    actions.add(analyse);
    header.add(actions, BorderLayout.EAST);

    JPanel running = new JPanel(new BorderLayout(10, 0));
    running.setOpaque(false);
    running.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
    progress.setPreferredSize(new Dimension(220, 6));
    progress.setBorderPainted(false);
    progress.setForeground(PlayerStrengthRows.ACCENT);
    progress.setBackground(ExplorerTheme.TRACK);
    ExplorerTheme.label(progressText, true, 13f, Font.PLAIN);
    running.add(progress, BorderLayout.WEST);
    running.add(progressText, BorderLayout.CENTER);
    header.add(running, BorderLayout.SOUTH);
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
                fillPlayers();
              }

              @Override
              public void removeUpdate(DocumentEvent e) {
                fillPlayers();
              }

              @Override
              public void changedUpdate(DocumentEvent e) {
                fillPlayers();
              }
            });
    sort =
        new PlayerStrengthStyle.Choice(
            new String[] {
              text.apply("rating.sortGames"),
              text.apply("rating.sortStrength"),
              text.apply("rating.sortName")
            },
            0,
            i -> fillPlayers());
    tools.add(search, BorderLayout.CENTER);
    tools.add(sort, BorderLayout.EAST);
    left.add(tools, BorderLayout.NORTH);

    players.setCellRenderer(new PlayerStrengthRows(text));
    players.setFixedCellHeight(PlayerStrengthRows.HEIGHT);
    players.setBackground(ExplorerTheme.SURFACE);
    players.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
    players.addListSelectionListener(
        e -> {
          if (e.getValueIsAdjusting()) return;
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
    ExplorerTheme.label(emptyText, true, 14f, Font.PLAIN);
    empty.add(emptyText, BorderLayout.CENTER);
    right.add(empty, "empty");

    JPanel player = new JPanel(new BorderLayout(0, 10));
    player.setBackground(ExplorerTheme.SURFACE);
    player.setBorder(BorderFactory.createEmptyBorder(14, 18, 12, 18));
    JPanel top = new JPanel();
    top.setLayout(new BoxLayout(top, BoxLayout.Y_AXIS));
    top.setOpaque(false);
    ExplorerTheme.label(playerName, false, 22f, Font.BOLD);
    ExplorerTheme.label(playerAliases, true, 13f, Font.PLAIN);
    playerName.setAlignmentX(Component.LEFT_ALIGNMENT);
    playerAliases.setAlignmentX(Component.LEFT_ALIGNMENT);
    // full width, whatever text comes later
    playerName.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
    playerAliases.setMaximumSize(new Dimension(Integer.MAX_VALUE, 22));
    top.add(playerName);
    top.add(Box.createVerticalStrut(2));
    top.add(playerAliases);
    top.add(Box.createVerticalStrut(12));
    JPanel tiles = new JPanel(new GridLayout(1, 5, 8, 0));
    tiles.setOpaque(false);
    tiles.setAlignmentX(Component.LEFT_ALIGNMENT);
    String[] captions = {"strength", "range", "recent", "firstChoice", "record"};
    for (int i = 0; i < captions.length; i++) {
      tiles.add(buildTile(i, text.apply("rating." + captions[i]), captions[i]));
    }
    top.add(tiles);
    player.add(top, BorderLayout.NORTH);

    JPanel middle = new JPanel(new BorderLayout(0, 10));
    middle.setOpaque(false);
    chart.setBorder(BorderFactory.createLineBorder(ExplorerTheme.BORDER));
    chart.onPick(this::pickGame);
    middle.add(chart, BorderLayout.NORTH);
    buildGamesTable();
    JScrollPane scroll = PlayerStrengthStyle.scroll(new JScrollPane(gamesTable));
    scroll.setBorder(BorderFactory.createLineBorder(ExplorerTheme.BORDER));
    scroll.setPreferredSize(new Dimension(400, 160));
    JLabel hint = new JLabel(text.apply("rating.openHint"));
    ExplorerTheme.label(hint, true, 12.5f, Font.PLAIN);
    hint.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
    middle.add(
        PlayerStrengthStyle.wholeRows(
            scroll,
            gamesTable.getRowHeight(),
            () -> gamesTable.getTableHeader().getPreferredSize().height,
            hint),
        BorderLayout.CENTER);
    player.add(middle, BorderLayout.CENTER);
    right.add(player, "player");
    return right;
  }

  private JComponent buildTile(int i, String caption, String key) {
    JPanel tile = new JPanel();
    tile.setLayout(new BoxLayout(tile, BoxLayout.Y_AXIS));
    tile.setBackground(ExplorerTheme.SURFACE_ALT);
    tile.setBorder(
        BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(ExplorerTheme.BORDER),
            BorderFactory.createEmptyBorder(8, 10, 8, 10)));
    tile.setToolTipText(text.apply("rating." + key + "Tip"));
    JLabel c = new JLabel(caption);
    ExplorerTheme.label(c, true, 12.5f, Font.PLAIN);
    tileValues[i] = new JLabel(" ");
    ExplorerTheme.label(tileValues[i], false, i == 0 ? 17f : 15f, Font.BOLD);
    if (i == 0) tileValues[i].setForeground(PlayerStrengthRows.ACCENT);
    tileNotes[i] = new JLabel(" ");
    ExplorerTheme.label(tileNotes[i], true, 12.5f, Font.PLAIN);
    tile.add(c);
    tile.add(Box.createVerticalStrut(3));
    tile.add(tileValues[i]);
    tile.add(Box.createVerticalStrut(1));
    tile.add(tileNotes[i]);
    return tile;
  }

  private void tile(int i, String value, String note) {
    tileValues[i].setText(value);
    tileNotes[i].setText(note);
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
              color = o.value() > 0 ? PlayerStrengthRows.ACCENT : new Color(0xFF, 0x8A, 0x80);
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
            record = records.load(id);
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
      return p.game().date() + String.format(Locale.ROOT, "|%08d", rows.size() - r);
    }

    private String note(PlayerRatings.Performance p) {
      List<String> notes = new ArrayList<>();
      if (p.aiLike()) notes.add(text.apply("rating.aiLike"));
      if (p.game().partial()) notes.add(text.apply("rating.partial"));
      return String.join(", ", notes);
    }
  }

  // ---- engine

  /** Starts the KataGo set up for analysis in its analysis mode, as the problem hunt does. */
  static GameEngine startKataGo(Config config) throws IOException {
    return GameEngine.start(HuntEngineCommand.tuned(command(config), HuntEngineCommand.FILES));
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
}
