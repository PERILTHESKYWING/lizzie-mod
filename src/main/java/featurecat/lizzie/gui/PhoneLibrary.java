package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import featurecat.lizzie.explorer.OpeningExplorerService;
import featurecat.lizzie.explorer.OpeningImporter;
import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The Opening Explorer's library for Progress on the user's phone.
 *
 * @param foxNicknames the user's list of Fox accounts, read when names are joined
 * @param fox where Fox games come from
 * @param home the search in the opponents' games, and the grades
 * @param worker reads the library and has games graded
 */
record PhoneLibrary(
    OpeningExplorerService service,
    Supplier<String> foxNicknames,
    Supplier<OpeningImporter.FoxSource> fox,
    ProgressHome home,
    Supplier<Config> config,
    Executor worker)
    implements ProgressForPhone.Library {

  @Override
  public Path folder() {
    return service.directory();
  }

  @Override
  public ProgressFeed feed(ProgressFeed.View view, Consumer<Runnable> post) {
    return LiveProgress.feed(service, foxNicknames, fox, home.grades(), config, worker, post, view);
  }

  @Override
  public String record(int gameId) throws IOException {
    return service.recordNow(gameId);
  }

  @Override
  public GamesForPhone.Scout scout() {
    return home.forPhone();
  }
}
