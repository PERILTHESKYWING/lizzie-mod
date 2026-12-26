package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import featurecat.lizzie.Lizzie;
import featurecat.lizzie.explorer.OpeningExplorerService;
import featurecat.lizzie.explorer.OpeningImporter;
import featurecat.lizzie.progress.OpponentLog;
import featurecat.lizzie.rating.RatingStore;
import java.awt.Window;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * Progress in the app: the window while it is open, and the search in the opponents' games that
 * goes on without it. Event thread only.
 */
final class ProgressHome {
  /** How often it is looked whether something else needs the engine. */
  private static final int LOOK_MILLIS = 2000;

  private final OpeningExplorerService library;
  private final Supplier<String> foxNicknames;
  private final Supplier<OpeningImporter.FoxSource> fox;
  private final BiConsumer<String, Integer> openGame;
  private final Runnable train;
  private final Supplier<RatingStore> grades;

  private Supplier<Config> config = () -> null;
  private Supplier<String> board = () -> "";
  private BooleanSupplier busy = () -> false;
  private ProgressWindow window;
  private ProgressFeed feed;
  private OpponentScout scout;
  private volatile ScoutState known;
  private Timer looking;

  /**
   * @param foxNicknames the user's list of Fox accounts, read when names are joined
   * @param fox where Fox games come from
   * @param openGame shows a record on the main board at a move
   * @param train opens the window with the drills
   */
  ProgressHome(
      OpeningExplorerService library,
      Supplier<String> foxNicknames,
      Supplier<OpeningImporter.FoxSource> fox,
      BiConsumer<String, Integer> openGame,
      Runnable train) {
    this.library = library;
    this.foxNicknames = foxNicknames;
    this.fox = fox;
    this.openGame = openGame;
    this.train = train;
    Path ratings = library.directory().resolve(RatingEngine.FOLDER);
    this.grades =
        new Supplier<>() {
          private RatingStore store;

          @Override
          public synchronized RatingStore get() {
            if (store == null) store = RatingStore.open(ratings);
            return store;
          }
        };
  }

  /** The grades: everything that reads or writes them has the same ones. */
  Supplier<RatingStore> grades() {
    return grades;
  }

  /**
   * The app has started: the opponents are looked into when the player wants that.
   *
   * @param board the game on the main board as a record, "" when there is none
   * @param busy whether something the user looks at needs the engine
   */
  void begin(Supplier<Config> config, Supplier<String> board, BooleanSupplier busy) {
    this.config = config;
    this.board = board;
    this.busy = busy;
    if (OpponentLog.open(LiveProgress.folder(library.directory())).on()) scout();
  }

  /** Opens the window at a page, or brings it to the front. */
  void open(Window owner, ProgressNav.Place at) {
    if (window != null && window.isOpen()) {
      window.toFront(at == ProgressNav.Place.OVERVIEW ? null : at);
      return;
    }
    LiveProgress.Opened opened =
        LiveProgress.open(
            owner,
            library,
            foxNicknames,
            fox,
            grades,
            openGame,
            this::settings,
            at,
            new LiveProgress.Around() {
              @Override
              public void train() {
                train.run();
              }

              @Override
              public String board() {
                return board.get();
              }

              @Override
              public void opponents(boolean on) {
                scout().on(on);
              }

              @Override
              public void depth(int depth) {
                scout().depth(depth);
              }
            });
    window = opened.window();
    feed = opened.feed();
    window.opponents(known == null ? off() : known);
  }

  /**
   * The search in the opponents' games as the player's phone has it; it asks from its own thread.
   */
  GamesForPhone.Scout forPhone() {
    return new GamesForPhone.Scout() {
      @Override
      public ScoutState state() {
        ScoutState now = known;
        return now == null ? off() : now;
      }

      @Override
      public void on(boolean on) {
        SwingUtilities.invokeLater(() -> scout().on(on));
      }

      @Override
      public void depth(int depth) {
        SwingUtilities.invokeLater(() -> scout().depth(depth));
      }
    };
  }

  private Config settings() {
    return config.get();
  }

  /** Takes only some of the library's collections for the list of players. */
  void tick(Set<Integer> collections) {
    if (window != null) window.tick(collections);
  }

  /** The state of a search that was never started. */
  private ScoutState off() {
    OpponentLog log = OpponentLog.open(LiveProgress.folder(library.directory()));
    return new ScoutState(
        false, PlayerStrengthChoices.depthOf(log.visits()), 0, 0, ScoutState.Doing.OFF, "");
  }

  /** The search, which gets its thread when it is needed first. */
  private OpponentScout scout() {
    if (scout != null) return scout;
    Path folder = LiveProgress.folder(library.directory());
    scout =
        new OpponentScout(
            new OpponentScout.Desk(
                LiveProgress.source(
                    library, fox, Lizzie.resourceBundle.getString("Progress.games.opponentsOnFox")),
                new ProgressFeed.Grading(
                    () -> RatingEngine.startQuietly(settings()),
                    () -> RatingEngine.network(settings()),
                    grades),
                () -> LiveProgress.people(library.directory(), foxNicknames.get()),
                () -> ProgressSeen.open(folder).player()),
            OpponentLog.open(folder),
            LocalDate::now,
            System::currentTimeMillis,
            new OpponentScout.Listener() {
              @Override
              public void state(ScoutState state) {
                SwingUtilities.invokeLater(
                    () -> {
                      known = state;
                      if (isOpen()) window.opponents(state);
                    });
              }

              @Override
              public void graded() {
                SwingUtilities.invokeLater(
                    () -> {
                      if (isOpen()) feed.refresh();
                    });
              }
            });
    Thread thread = new Thread(scout, "opponents");
    thread.setDaemon(true);
    thread.setPriority(Thread.MIN_PRIORITY);
    thread.start();
    looking = new Timer(LOOK_MILLIS, e -> scout.hold(taken()));
    looking.start();
    return scout;
  }

  private boolean taken() {
    return scout.isOn() && (busy.getAsBoolean() || isOpen() && feed.grading());
  }

  private boolean isOpen() {
    return window != null && window.isOpen();
  }

  /** The app closes. */
  void close() {
    if (looking != null) looking.stop();
    if (scout != null) scout.close();
  }
}
