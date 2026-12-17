package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.OpeningDatabase;
import featurecat.lizzie.explorer.OpeningExplorerService;
import featurecat.lizzie.explorer.OpeningFilter;
import featurecat.lizzie.explorer.OpeningImporter;
import featurecat.lizzie.rating.RatingRun;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Where the player strength window finds its kifus: the same library as the Opening Explorer (K),
 * so games imported in either place are there for both. Answers arrive on the event thread.
 */
interface PlayerStrengthLibrary extends RatingRun.Records {
  /** The library's folder; ratings, the names list and the window's choices are kept in it. */
  Path directory();

  void collections(Consumer<List<OpeningDatabase.Collection>> result);

  /**
   * @param collections the collections to take, or empty for all of them
   */
  void games(Set<Integer> collections, Consumer<List<OpeningDatabase.GameRef>> result);

  /**
   * Imports SGF files, ZIP archives and whole folders into the collection {@code name}.
   *
   * @return a cancel action
   */
  Runnable importKifus(
      List<Path> files,
      String name,
      OpeningImporter.Progress progress,
      Consumer<OpeningImporter.Report> done,
      Consumer<String> failed);

  /** The explorer's library, read through its service (one owner thread). */
  static PlayerStrengthLibrary of(OpeningExplorerService service) {
    return new PlayerStrengthLibrary() {
      @Override
      public Path directory() {
        return service.directory();
      }

      @Override
      public void collections(Consumer<List<OpeningDatabase.Collection>> result) {
        service.collections(result);
      }

      @Override
      public void games(Set<Integer> collections, Consumer<List<OpeningDatabase.GameRef>> result) {
        service.games(OpeningFilter.ALL.withCollections(collections), result);
      }

      @Override
      public Runnable importKifus(
          List<Path> files,
          String name,
          OpeningImporter.Progress progress,
          Consumer<OpeningImporter.Report> done,
          Consumer<String> failed) {
        return service.importFiles(files, name, false, progress, done, failed)::cancel;
      }

      @Override
      public String load(int gameId) throws IOException {
        return service.recordNow(gameId);
      }
    };
  }
}
