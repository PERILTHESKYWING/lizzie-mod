package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import featurecat.lizzie.explorer.OpeningExplorerService;
import featurecat.lizzie.explorer.OpeningExplorerSettings;
import featurecat.lizzie.phone.PhoneHost;
import featurecat.lizzie.phone.PhoneLink;
import featurecat.lizzie.study.AnswerLog;
import featurecat.lizzie.study.StudyEngine;
import java.nio.file.Path;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import javax.swing.SwingUtilities;

/**
 * Everything the user's phone may ask of this computer, without the window of Lizzie: the study
 * tools' engine, the games it saves, and the player's progress with the library behind it. The
 * window has the same parts for itself, see {@link LiveStudyDesk#home}. Event thread only.
 */
final class PhoneService {
  private final Path work;
  private final StudyEngine engine;
  private final OpeningExplorerService library;
  private final ProgressHome progress;
  private final Supplier<Config> config;
  private final BooleanSupplier taken;
  private final ProgressForPhone questions;
  private final PhoneHome phone;
  private final Supplier<AnswerLog> answers;
  private AnswerLog opened;

  /** When the phone last asked something, or 0; written by its line. */
  private volatile long asked;

  /**
   * @param work Lizzie's working directory
   * @param taken whether somebody at this computer needs its engine or its graphics card
   */
  PhoneService(
      Path work,
      Supplier<Config> config,
      PhoneHost.Vault vault,
      PhoneHost.Maker maker,
      BooleanSupplier taken) {
    this.work = work;
    this.config = config;
    this.taken = taken;
    this.engine = new StudyEngine(() -> LiveStudyDesk.start(config.get()));
    Path folder = work.resolve("opening-explorer");
    this.library = new OpeningExplorerService(folder, SwingUtilities::invokeLater);
    OpeningExplorerSettings settings = OpeningExplorerSettings.load(folder);
    this.progress =
        new ProgressHome(
            library,
            () -> settings.foxNicknames,
            FoxImportSource::new,
            (record, move) -> {},
            () -> {});
    PhoneLibrary games =
        new PhoneLibrary(
            library,
            () -> settings.foxNicknames,
            FoxImportSource::new,
            progress,
            config,
            LiveProgress.worker("phone-progress-feed"));
    this.answers = this::answers;
    this.questions = LiveProgress.forPhone(() -> games, answers);
    this.phone =
        new PhoneHome(
                new StudySettings(config),
                () -> engine,
                () -> LiveStudyDesk.phoneGames(work),
                vault,
                questions)
            .with(noting(maker));
  }

  private synchronized AnswerLog answers() {
    if (opened == null) {
      opened = new AnswerLog(LiveStudyDesk.folder(work).resolve(LiveProgress.ANSWERS));
    }
    return opened;
  }

  private PhoneHost.Maker noting(PhoneHost.Maker maker) {
    return (vault, port, questions, changed) ->
        maker.make(vault, port, about -> noting(questions.apply(about)), changed);
  }

  private PhoneLink.Questions noting(PhoneLink.Questions questions) {
    return (question, from) -> {
      asked = System.currentTimeMillis();
      questions.ask(question, from);
    };
  }

  void begin() {
    phone.begin();
    progress.begin(config, () -> "", taken);
  }

  PhoneHost.State state() {
    return phone.state();
  }

  /** When the phone last asked something, or 0. */
  long asked() {
    return asked;
  }

  /** Ends everything; {@link #settle} waits for what is still being written. */
  void close() {
    phone.close();
    questions.close();
    progress.close();
    engine.close();
    synchronized (this) {
      if (opened != null) opened.close();
    }
  }

  /** After {@link #close}, and not on the event thread: the library keeps what came in last. */
  boolean settle(long millis) throws InterruptedException {
    return library.finish(millis);
  }
}
