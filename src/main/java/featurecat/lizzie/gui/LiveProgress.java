package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import featurecat.lizzie.Lizzie;
import featurecat.lizzie.explorer.FoxLinks;
import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.OpeningDatabase;
import featurecat.lizzie.explorer.OpeningExplorerService;
import featurecat.lizzie.explorer.OpeningFilter;
import featurecat.lizzie.explorer.OpeningImporter;
import featurecat.lizzie.progress.Earned;
import featurecat.lizzie.progress.PlayDays;
import featurecat.lizzie.progress.Progress;
import featurecat.lizzie.progress.Training;
import featurecat.lizzie.rating.PlayerDirectory;
import featurecat.lizzie.rating.PlayerNames;
import featurecat.lizzie.rating.RatingStore;
import featurecat.lizzie.study.AnswerLog;
import featurecat.lizzie.util.StoneSound;
import java.awt.KeyboardFocusManager;
import java.awt.Window;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.JLayeredPane;
import javax.swing.RootPaneContainer;
import javax.swing.SwingUtilities;

/**
 * Opens the progress window on the Opening Explorer's library, with KataGo as set up for analysis.
 */
final class LiveProgress {
  /** Records fetched from Fox at once. */
  private static final int DOWNLOADS = 4;

  /** The file of the {@link AnswerLog} in the study folder. */
  static final String ANSWERS = "answers.jsonl";

  private LiveProgress() {}

  /** Where the player's book, the wall and training days are kept, in the library's folder. */
  static Path folder(Path library) {
    return library.resolve(Progress.FOLDER);
  }

  private static Path folder() {
    return folder(Config.resolvedWorkDirPath().resolve("opening-explorer"));
  }

  /** Something was trained today: the day counts for the streak. */
  static void trained() {
    PlayDays.open(folder()).add(LocalDate.now());
  }

  /**
   * Looks after the training what it earned, and shows that where the player is.
   *
   * @param answers every answer in training
   * @param main the main window's layers, for when no other window is in front
   * @param open shows a page of the progress window
   */
  static Earnings earnings(
      Supplier<List<AnswerLog.Answer>> answers,
      Supplier<JLayeredPane> main,
      Consumer<ProgressNav.Place> open) {
    ExecutorService worker = worker("progress-earned");
    EarnedCard[] card = {null};
    return new Earnings(
        () ->
            Earned.by(
                folder(), new Training.Log(answers.get(), ZoneId.systemDefault()), LocalDate.now()),
        worker,
        SwingUtilities::invokeLater,
        news -> {
          if (card[0] == null) {
            card[0] =
                new EarnedCard(
                    new ProgressTexts(Lizzie.resourceBundle),
                    () -> front(main),
                    new StudyMotion(),
                    open);
          }
          card[0].show(news);
        });
  }

  private static JLayeredPane front(Supplier<JLayeredPane> main) {
    Window active = KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow();
    if (active instanceof RootPaneContainer c && active.getWidth() > 2 * EarnedCard.WIDTH) {
      return c.getLayeredPane();
    }
    return main.get();
  }

  static ExecutorService worker(String name) {
    return Executors.newSingleThreadExecutor(r -> thread(r, name));
  }

  private static Thread thread(Runnable work, String name) {
    Thread t = new Thread(work, name);
    t.setDaemon(true);
    t.setPriority(Thread.MIN_PRIORITY);
    return t;
  }

  /** What the window needs of the app besides the library. */
  interface Around {
    /** Opens the window with the drills. */
    void train();

    /** The game on the main board as a record, "" when there is none. */
    String board();

    void opponents(boolean on);

    void depth(int depth);
  }

  /** The window that was opened, and what fills it. */
  record Opened(ProgressWindow window, ProgressFeed feed) {}

  /**
   * @param foxNicknames the user's list of Fox accounts, read when names are joined
   * @param fox where Fox games come from
   * @param grades where the grades are kept
   * @param open shows a record on the main board at a move
   * @param first the page to begin with
   */
  static Opened open(
      Window owner,
      OpeningExplorerService library,
      Supplier<String> foxNicknames,
      Supplier<OpeningImporter.FoxSource> fox,
      Supplier<RatingStore> grades,
      BiConsumer<String, Integer> open,
      Supplier<Config> config,
      ProgressNav.Place first,
      Around around) {
    ExecutorService worker = worker("progress");
    ProgressWindow window =
        new ProgressWindow(
            app(library, open, config, around),
            new ProgressTexts(Lizzie.resourceBundle),
            ProgressSeen.open(folder(library.directory())));
    ProgressFeed feed =
        feed(
            library,
            foxNicknames,
            fox,
            grades,
            config,
            worker,
            SwingUtilities::invokeLater,
            window);
    window.show(owner, worker::shutdown);
    window.begin(feed, first);
    return new Opened(window, feed);
  }

  /**
   * @param worker reads the library and has games graded
   * @param post tells the view
   */
  static ProgressFeed feed(
      OpeningExplorerService library,
      Supplier<String> foxNicknames,
      Supplier<OpeningImporter.FoxSource> fox,
      Supplier<RatingStore> grades,
      Supplier<Config> config,
      Executor worker,
      Consumer<Runnable> post,
      ProgressFeed.View view) {
    return new ProgressFeed(
        source(library, fox, Lizzie.resourceBundle.getString("OpeningExplorer.foxCollection")),
        () -> people(library.directory(), foxNicknames.get()),
        LiveProgress::training,
        new ProgressFeed.Grading(
            () -> RatingEngine.start(config.get()),
            () -> RatingEngine.network(config.get()),
            grades),
        LocalDate::now,
        System::currentTimeMillis,
        worker,
        post,
        view);
  }

  /**
   * Progress for the player's phone, which speaks English.
   *
   * @param library the library, or null while there is none
   * @param answers what was answered in training
   */
  static ProgressForPhone forPhone(
      Supplier<ProgressForPhone.Library> library, Supplier<AnswerLog> answers) {
    return new ProgressForPhone(
        library,
        answers,
        new ProgressTexts(ResourceBundle.getBundle("l10n.DisplayStrings", Locale.US)),
        Executors.newSingleThreadScheduledExecutor(r -> thread(r, "phone-progress")),
        System::currentTimeMillis);
  }

  private static ProgressWindow.App app(
      OpeningExplorerService library,
      BiConsumer<String, Integer> open,
      Supplier<Config> config,
      Around around) {
    return new ProgressWindow.App() {
      @Override
      public void openGame(int gameId) {
        library.record(
            gameId,
            record -> {
              if (record != null) open.accept(record, 0);
            });
      }

      @Override
      public void record(int gameId, Consumer<String> then) {
        library.record(gameId, then);
      }

      @Override
      public void knock() {
        if (config.get().playSound) StoneSound.play();
      }

      @Override
      public void train() {
        around.train();
      }

      @Override
      public String board() {
        return around.board();
      }

      @Override
      public void opponents(boolean on) {
        around.opponents(on);
      }

      @Override
      public void opponentsDepth(int depth) {
        around.depth(depth);
      }

      @Override
      public String names() {
        return PlayerNames.read(library.directory());
      }
    };
  }

  /** Every answer ever given in training. */
  static Training.Log training() {
    Path file = LiveStudyDesk.folder().resolve(ANSWERS);
    return new Training.Log(AnswerLog.read(file), ZoneId.systemDefault());
  }

  /** Who is who: the user's own list, their Fox nicknames, and the links Fox imports found. */
  static PlayerDirectory people(Path folder, String foxNicknames) {
    return PlayerDirectory.of(
        List.of(PlayerNames.read(folder)),
        List.of(foxNicknames == null ? "" : foxNicknames, FoxLinks.read(folder)));
  }

  /** The library as the feed's worker reads it: it waits for the library's own thread. */
  static ProgressFeed.Source source(
      OpeningExplorerService library, Supplier<OpeningImporter.FoxSource> fox, String collection) {
    return new ProgressFeed.Source() {
      @Override
      public Path folder() {
        return library.directory();
      }

      @Override
      public int changes() {
        return library.changes();
      }

      @Override
      public List<OpeningDatabase.Collection> collections() throws IOException {
        CompletableFuture<List<OpeningDatabase.Collection>> list = new CompletableFuture<>();
        library.collections(list::complete);
        return LiveProgress.await(list);
      }

      @Override
      public List<OpeningDatabase.GameRef> games(Set<Integer> collections) throws IOException {
        CompletableFuture<List<OpeningDatabase.GameRef>> list = new CompletableFuture<>();
        library.games(OpeningFilter.ALL.withCollections(collections), list::complete);
        return LiveProgress.await(list);
      }

      @Override
      public ProgressFeed.Fetch add(
          List<Path> files, String collection, OpeningImporter.Progress progress) {
        CompletableFuture<OpeningImporter.Report> report = new CompletableFuture<>();
        return coming(
            library.importFiles(
                files,
                collection,
                false,
                progress,
                report::complete,
                message -> report.completeExceptionally(new IOException(message))),
            report);
      }

      @Override
      public ProgressFeed.Fetch take(String record, String label, String collection) {
        CompletableFuture<OpeningImporter.Report> report = new CompletableFuture<>();
        return coming(
            library.importRecords(
                List.of(record),
                label,
                collection,
                report::complete,
                message -> report.completeExceptionally(new IOException(message))),
            report);
      }

      @Override
      public void describe(int id, GameMetadata metadata) throws IOException {
        library.now(
            games -> {
              games.describe(id, metadata);
              games.commit();
              return id;
            });
      }

      @Override
      public void remove(Set<Integer> ids) throws IOException {
        library.now(
            games -> {
              games.removeGames(ids);
              return ids;
            });
      }

      @Override
      public String load(int gameId) throws IOException {
        return library.recordNow(gameId);
      }

      @Override
      public ProgressFeed.Fetch fetch(
          List<String> accounts, int games, LocalDate from, OpeningImporter.Progress progress) {
        CompletableFuture<OpeningImporter.Report> report = new CompletableFuture<>();
        return coming(
            library.importFox(
                accounts,
                collection,
                new OpeningImporter.FoxOptions(games, from, null, 0, false, DOWNLOADS),
                fox.get(),
                progress,
                report::complete,
                message -> report.completeExceptionally(new IOException(message))),
            report);
      }
    };
  }

  private static ProgressFeed.Fetch coming(
      OpeningExplorerService.ImportHandle handle,
      CompletableFuture<OpeningImporter.Report> report) {
    return new ProgressFeed.Fetch() {
      @Override
      public OpeningImporter.Report await() throws IOException {
        return LiveProgress.await(report);
      }

      @Override
      public void cancel() {
        handle.cancel();
      }
    };
  }

  private static <T> T await(CompletableFuture<T> answer) throws IOException {
    try {
      return answer.get();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IOException("Interrupted while waiting for the library", e);
    } catch (ExecutionException e) {
      throw e.getCause() instanceof IOException io ? io : new IOException(e.getCause());
    }
  }
}
