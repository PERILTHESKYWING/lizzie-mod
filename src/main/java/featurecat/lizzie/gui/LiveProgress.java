package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import featurecat.lizzie.explorer.FoxLinks;
import featurecat.lizzie.explorer.OpeningDatabase;
import featurecat.lizzie.explorer.OpeningExplorerService;
import featurecat.lizzie.explorer.OpeningFilter;
import featurecat.lizzie.explorer.OpeningImporter;
import featurecat.lizzie.progress.PlayDays;
import featurecat.lizzie.progress.Progress;
import featurecat.lizzie.rating.PlayerDirectory;
import featurecat.lizzie.util.StoneSound;
import java.awt.Window;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.ResourceBundle;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.SwingUtilities;

/**
 * Opens the progress window on the Opening Explorer's library, with KataGo as set up for analysis.
 */
final class LiveProgress {
  /** Records fetched from Fox at once. */
  private static final int DOWNLOADS = 4;

  private LiveProgress() {}

  /** Where leagues, seals and training days are kept, in the library's folder. */
  static Path folder(Path library) {
    return library.resolve(Progress.FOLDER);
  }

  /** Something was trained today: the day counts for the streak. */
  static void trained() {
    PlayDays.open(folder(Config.resolvedWorkDirPath().resolve("opening-explorer")))
        .add(LocalDate.now());
  }

  /**
   * @param foxNicknames the user's list of Fox accounts, read when names are joined
   * @param fox where Fox games come from
   * @param collection the collection fetched games go to
   * @param open shows a record on the main board at a move
   */
  static ProgressWindow open(
      Window owner,
      OpeningExplorerService library,
      Supplier<String> foxNicknames,
      Supplier<OpeningImporter.FoxSource> fox,
      String collection,
      BiConsumer<String, Integer> open,
      Supplier<Config> config) {
    ExecutorService worker =
        Executors.newSingleThreadExecutor(
            r -> {
              Thread t = new Thread(r, "progress");
              t.setDaemon(true);
              t.setPriority(Thread.MIN_PRIORITY);
              return t;
            });
    Path folder = library.directory();
    ProgressWindow window =
        new ProgressWindow(
            app(library, open, config),
            new ProgressTexts(ResourceBundle.getBundle("l10n.DisplayStrings")),
            ProgressSeen.open(folder(folder)));
    ProgressFeed feed =
        new ProgressFeed(
            source(library, fox, collection),
            () -> people(folder, foxNicknames.get()),
            () ->
                new ProgressFeed.Grading(
                    PlayerStrengthChoices.DEPTHS[PlayerStrengthChoices.load(folder).depth()],
                    () -> PlayerStrengthWindow.startKataGo(config.get()),
                    () -> PlayerStrengthWindow.networkName(config.get())),
            LocalDate::now,
            System::currentTimeMillis,
            worker,
            SwingUtilities::invokeLater,
            window);
    window.show(owner, worker::shutdown);
    window.begin(feed);
    return window;
  }

  private static ProgressWindow.App app(
      OpeningExplorerService library, BiConsumer<String, Integer> open, Supplier<Config> config) {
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
    };
  }

  /** Who is who: the user's own list, their Fox nicknames, and the links Fox imports found. */
  static PlayerDirectory people(Path folder, String foxNicknames) {
    String names = "";
    try {
      Path file = folder.resolve(PlayerStrengthWindow.NAMES_FILE);
      if (Files.isRegularFile(file)) names = Files.readString(file, StandardCharsets.UTF_8);
    } catch (IOException e) {
      // without the list, spellings are still joined
    }
    return PlayerDirectory.of(
        List.of(names), List.of(foxNicknames == null ? "" : foxNicknames, FoxLinks.read(folder)));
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
      public List<OpeningDatabase.GameRef> games() throws IOException {
        CompletableFuture<List<OpeningDatabase.GameRef>> list = new CompletableFuture<>();
        library.games(OpeningFilter.ALL, list::complete);
        return await(list);
      }

      @Override
      public String load(int gameId) throws IOException {
        return library.recordNow(gameId);
      }

      @Override
      public ProgressFeed.Fetch fetch(
          List<String> accounts, int games, LocalDate from, OpeningImporter.Progress progress) {
        CompletableFuture<OpeningImporter.Report> report = new CompletableFuture<>();
        OpeningExplorerService.ImportHandle handle =
            library.importFox(
                accounts,
                collection,
                new OpeningImporter.FoxOptions(games, from, null, 0, false, DOWNLOADS),
                fox.get(),
                progress,
                report::complete,
                message -> report.completeExceptionally(new IOException(message)));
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
