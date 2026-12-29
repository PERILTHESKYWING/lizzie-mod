package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import featurecat.lizzie.Lizzie;
import featurecat.lizzie.analysis.remote.PhoneVault;
import featurecat.lizzie.logging.CrashHandlers;
import featurecat.lizzie.logging.LogCategories;
import featurecat.lizzie.logging.LoggingRuntime;
import featurecat.lizzie.logging.StandardErrorCapture;
import featurecat.lizzie.logging.WorkDirectoryEnvironment;
import featurecat.lizzie.logging.WorkDirectoryResolution;
import featurecat.lizzie.phone.PhoneHost;
import featurecat.lizzie.phone.Turns;
import featurecat.lizzie.update.AtSignIn;
import featurecat.lizzie.update.BackgroundLizzie;
import featurecat.lizzie.util.ModUpdateManifest;
import featurecat.lizzie.util.ThisPc;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import java.util.stream.Stream;
import javax.swing.SwingUtilities;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Lizzie without a window, so the user's phone can use this computer whenever it is on. Windows
 * starts it at sign-in, and Lizzie starts it when it is missing. While a window of Lizzie is open
 * it only waits, as the window answers the phone then ({@link Turns}); when the last one closes it
 * takes over: the engine, the games, the player's progress ({@link PhoneService}), and new versions
 * of Lizzie ({@link QuietModUpdate}).
 *
 * <p>It lives for one turn. When a window opens or a new version is there, it starts the next
 * helper and ends, so the next turn begins with the settings and the version of its day, and a
 * waiting helper holds nothing.
 */
public final class PhoneHelper {
  /** What Lizzie is started with to be the helper; its working directory comes after it. */
  public static final String ARGUMENT = "--phone-helper";

  /** Why a helper ends. */
  enum End {
    /** Another helper is there. */
    ANOTHER,
    /** The user does not want it, or Lizzie's files are about to be replaced. */
    UNWANTED,
    /** A window opened, and answers the phone from now on. */
    WINDOW,
    /** While the window was open Lizzie became another version. */
    OLD,
    /** A new version of Lizzie is in place. */
    UPDATED
  }

  /** What is done for the phone during a turn. */
  interface Work {
    /** How many phones are there now. */
    int phones();

    /** Whether an engine runs. */
    boolean isBusy();

    /** When the phone last asked something, or 0. */
    long asked();

    /** Ends everything; the phone's line is free afterwards. */
    void close();

    /** Waits for what is still being written. */
    void settle() throws InterruptedException;
  }

  /** What the helper needs of the app and this computer. */
  interface Around {
    /** Reads the settings; whether the phone is to be answered while Lizzie is closed. */
    boolean isWanted() throws IOException;

    Work begin();

    /** Whether Lizzie's next start is another version than this process. */
    boolean isOld() throws IOException;

    /** Looks for a new version and puts it in place. Returns whether there is one now. */
    boolean update() throws Exception;

    /** Keeps this computer from falling asleep for a while. */
    void stayAwake();
  }

  private static final Logger LOG = LoggerFactory.getLogger(LogCategories.REMOTE);

  /** How often it looks whether a window opened or closed. */
  private static final long LOOK_MILLIS = 400;

  /** So long the one before may take to end. */
  private static final long PATIENCE_MILLIS = 30_000;

  /** The first look for a new version leaves the sign-in its peace. */
  static final long FIRST_UPDATE_MILLIS = 60_000;

  static final long UPDATE_MILLIS = 60 * 60_000;

  /** The phone's own app may be new when it comes, and want a new Lizzie here. */
  static final long UPDATE_FOR_PHONE_MILLIS = 10 * 60_000;

  /** A phone that asked nothing for so long does not mind when the line is gone for a moment. */
  static final long QUIET_MILLIS = 2 * 60_000;

  static final long AWAKE_MILLIS = 30_000;

  /** Lizzie's window starts without a second start at its side. */
  private static final long PAUSE_MILLIS = 5000;

  private static final long SETTLE_MILLIS = 15_000;

  /** One that worked for so long failed by accident, and the next may work as long. */
  private static final long TRUSTED_MILLIS = 10 * 60_000;

  /** Somebody who touched the mouse this lately is at the computer. */
  private static final long HERE_MILLIS = 5 * 60_000;

  private final Turns turns;
  private final Around around;
  private final LongSupplier clock;
  private final long look;
  private final ExecutorService updates = LiveProgress.worker("mod-update");

  // by the thread that updates
  private volatile boolean updated;
  private volatile boolean updating;

  PhoneHelper(Turns turns, Around around, LongSupplier clock, long look) {
    this.turns = turns;
    this.around = around;
    this.clock = clock;
    this.look = look;
  }

  /** Lizzie starts with a window: the helper gives way in the meantime. */
  public static void giveWay() {
    PhoneTurn.announce();
  }

  public static boolean isAsked(String[] args) {
    return args.length > 0 && ARGUMENT.equals(args[0]);
  }

  /**
   * The whole life of the process.
   *
   * @param args {@link #ARGUMENT}, the working directory, and the process that is to end once this
   *     one is there
   */
  public static void main(String[] args) {
    System.setProperty("java.awt.headless", "true");
    if (args.length > 1) System.setProperty(WorkDirectoryEnvironment.WORK_DIR_PROPERTY, args[1]);
    Path work = Config.resolvedWorkDirPath();
    BackgroundLizzie background = BackgroundLizzie.of(ARGUMENT, work);
    if (background == null) System.exit(1);
    if (!BackgroundLizzie.isSmall()) {
      becomeSmall(background);
      System.exit(1); // it ends this process as soon as it is there
    }
    if (args.length > 2) end(args[2]);
    Path folder = work.resolve(Turns.FOLDER);
    LoggingRuntime.initialize(new WorkDirectoryResolution(folder, List.of()));
    StandardErrorCapture.install();
    CrashHandlers.install();
    long began = System.nanoTime();
    int code = 0;
    try (Turns turns = new Turns(folder)) {
      serve(turns, background, work);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    } catch (Throwable e) { // whatever it is, nobody else may wait for this process then
      LOG.error("The helper for the phone stopped", e);
      code = 1;
    }
    boolean ran = System.nanoTime() - began > TimeUnit.MILLISECONDS.toNanos(TRUSTED_MILLIS);
    if (code != 0 && ran) startAnother(background);
    LoggingRuntime.current().ifPresent(LoggingRuntime::shutdown);
    System.exit(code);
  }

  private static void startAnother(BackgroundLizzie background) {
    try {
      background.start();
    } catch (IOException e) {
      LOG.error("There is no helper for the phone until Lizzie starts again", e);
    }
  }

  /** Windows started this with the options of the window; one with fewer takes its place. */
  private static void becomeSmall(BackgroundLizzie background) {
    try {
      background.start(String.valueOf(ProcessHandle.current().pid()));
      Thread.sleep(PATIENCE_MILLIS);
    } catch (IOException e) {
      System.err.println("The helper for the phone does not start: " + e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  /** Ends the process that started this one: hard, so it leaves the window's class cache alone. */
  private static void end(String process) {
    Optional<ProcessHandle> before = ProcessHandle.of(Long.parseLong(process));
    before.ifPresent(ProcessHandle::destroyForcibly);
  }

  private static void serve(Turns turns, BackgroundLizzie background, Path work)
      throws IOException, InterruptedException {
    QuietModUpdate update = new QuietModUpdate(work, ModUpdater.runningJar());
    String build = ModUpdateManifest.currentBuild().commit();
    LOG.info("The helper for the phone is there, build {}", build.isEmpty() ? "of its own" : build);
    Live live = new Live(work, update);
    End end = new PhoneHelper(turns, live, System::currentTimeMillis, LOOK_MILLIS).live();
    LOG.info("The helper for the phone ends: {}", end);
    if (end == End.WINDOW) Thread.sleep(PAUSE_MILLIS);
    turns.leaveHelper();
    switch (end) {
      case ANOTHER -> {}
      case UNWANTED -> {
        if (live.wanted) return; // it comes back with Lizzie's next start
        new AtSignIn(AtSignIn.PHONE_HELPER).stop();
      }
      case WINDOW, OLD -> background.start();
      case UPDATED -> {
        background.start();
        if (comes(turns)) return;
        LOG.error("The new version does not start, so Lizzie stays as it was");
        update.undo();
        background.start();
      }
    }
  }

  /** Whether the next helper is there in time. */
  private static boolean comes(Turns turns) throws IOException, InterruptedException {
    for (long left = PATIENCE_MILLIS; left > 0; left -= LOOK_MILLIS) {
      if (turns.isHelperThere()) return true;
      Thread.sleep(LOOK_MILLIS);
    }
    return false;
  }

  /** Waits for its turn and takes it. Returns why it is over. */
  End live() throws IOException, InterruptedException {
    try {
      return turn();
    } finally {
      updates.shutdownNow();
      if (!updates.awaitTermination(SETTLE_MILLIS, TimeUnit.MILLISECONDS)) {
        LOG.warn("Looking for a new version does not end");
      }
    }
  }

  private End turn() throws IOException, InterruptedException {
    long end = clock.getAsLong() + PATIENCE_MILLIS;
    while (!turns.beHelper()) {
      if (clock.getAsLong() > end) return End.ANOTHER;
      Thread.sleep(look);
    }
    boolean waited = false;
    while (turns.isWindowOpen()) {
      if (turns.isHelperUnwanted()) return End.UNWANTED;
      waited = true;
      Thread.sleep(look);
    }
    if (waited && around.isOld()) return End.OLD;
    if (turns.isHelperUnwanted() || !around.isWanted()) return End.UNWANTED;
    while (!turns.takePhone()) {
      if (turns.isWindowOpen()) return End.WINDOW;
      Thread.sleep(look);
    }
    Work work = around.begin();
    try {
      return during(work);
    } finally {
      work.close();
      turns.leavePhone();
      work.settle();
    }
  }

  private End during(Work work) throws IOException, InterruptedException {
    long updateAt = clock.getAsLong() + FIRST_UPDATE_MILLIS;
    long lookedAt = Long.MIN_VALUE / 2;
    long awakeAt = Long.MIN_VALUE / 2;
    int phones = 0;
    while (true) {
      if (turns.isHelperUnwanted()) return End.UNWANTED;
      if (turns.isWindowOpen()) return End.WINDOW;
      long now = clock.getAsLong();
      boolean asking = now - work.asked() <= QUIET_MILLIS;
      boolean came = work.phones() > phones;
      phones = work.phones();
      // without a phone the engine only looks into old games, and goes on with them afterwards
      if (updated && !asking && (phones == 0 || !work.isBusy())) return End.UPDATED;
      if (!updated && !updating) {
        if (now >= updateAt || came && now - lookedAt > UPDATE_FOR_PHONE_MILLIS) {
          updateAt = now + UPDATE_MILLIS;
          lookedAt = now;
          update();
        }
      }
      if (asking && now - awakeAt > AWAKE_MILLIS) {
        awakeAt = now;
        around.stayAwake();
      }
      Thread.sleep(look);
    }
  }

  private void update() {
    updating = true;
    updates.execute(
        () -> {
          try {
            if (around.update()) updated = true;
          } catch (Exception e) {
            LOG.info("No new version of Lizzie could be looked for: {}", e.toString());
          } finally {
            updating = false;
          }
        });
  }

  /** The app and this computer as they are. */
  private static final class Live implements Around {
    private final Path work;
    private final QuietModUpdate update;
    private Config config;
    private boolean wanted = true;

    Live(Path work, QuietModUpdate update) {
      this.work = work;
      this.update = update;
    }

    @Override
    public boolean isWanted() throws IOException {
      wanted = false;
      // without settings nobody uses this Lizzie, and reading them here would make some
      if (!Files.isRegularFile(work.resolve("config.txt"))) return false;
      config = Lizzie.loadSettings();
      StudySettings settings = new StudySettings(() -> config);
      wanted = settings.on(PhoneHome.ON, false) && settings.on(PhoneHome.ALWAYS, true);
      return wanted;
    }

    @Override
    public Work begin() {
      PhoneService[] made = {null};
      onEventThread(
          () -> {
            made[0] =
                new PhoneService(
                    work, () -> config, new PhoneVault(), PhoneHost::new, Live::isSomebodyHere);
            made[0].begin();
          });
      PhoneService service = made[0];
      LOG.info("Lizzie is closed, so the helper answers the phone");
      return new Work() {
        @Override
        public int phones() {
          return service.state().phones();
        }

        @Override
        public boolean isBusy() {
          return children().findAny().isPresent();
        }

        @Override
        public long asked() {
          return service.asked();
        }

        @Override
        public void close() {
          onEventThread(service::close);
          children().forEach(ProcessHandle::destroyForcibly);
        }

        @Override
        public void settle() throws InterruptedException {
          if (!service.settle(SETTLE_MILLIS)) LOG.warn("The library still writes");
        }
      };
    }

    /** The engines. */
    private static Stream<ProcessHandle> children() {
      return ProcessHandle.current().children().filter(ProcessHandle::isAlive);
    }

    private static boolean isSomebodyHere() {
      return ThisPc.untouchedMillis() < HERE_MILLIS || ThisPc.isScreenFull();
    }

    @Override
    public boolean isOld() throws IOException {
      return update.isReplaced();
    }

    @Override
    public boolean update() throws Exception {
      boolean installed = update.run();
      if (installed) LOG.info("A new version of Lizzie is in place");
      return installed;
    }

    @Override
    public void stayAwake() {
      ThisPc.stayAwake();
    }

    private static void onEventThread(Runnable task) {
      try {
        SwingUtilities.invokeAndWait(task);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      } catch (InvocationTargetException e) {
        throw new IllegalStateException("The helper for the phone failed", e.getCause());
      }
    }
  }
}
