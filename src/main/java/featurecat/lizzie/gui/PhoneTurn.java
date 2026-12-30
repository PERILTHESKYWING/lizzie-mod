package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import featurecat.lizzie.logging.LogCategories;
import featurecat.lizzie.phone.Turns;
import featurecat.lizzie.update.AtSignIn;
import featurecat.lizzie.update.BackgroundLizzie;
import java.io.IOException;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import javax.swing.SwingUtilities;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The side of Lizzie's window in taking turns with {@link PhoneHelper}: the helper gives way while
 * the window is open, and is there, and started by Windows, when the user wants it. One thread does
 * it, as other processes are waited for.
 */
final class PhoneTurn implements PhoneHome.Relief {
  private static final Logger LOG = LoggerFactory.getLogger(LogCategories.REMOTE);

  private static final long LOOK_MILLIS = 100;

  /** What this process has said, once for its whole life. */
  private static final class Own {
    private static final Turns TURNS =
        new Turns(Config.resolvedWorkDirPath().resolve(Turns.FOLDER));
  }

  /** The helper as a program of this computer. */
  interface Program {
    void start() throws IOException;

    /** Whether Windows starts it at every sign-in. */
    void atSignIn(boolean wanted);
  }

  private final Turns turns;
  private final Program helper;
  private final Executor eventThread;

  /** So long the helper may take to give way; after that another window has the phone. */
  private final long patience;

  /** Starting it can wait until Lizzie itself has started. */
  private final long pause;

  private final ScheduledExecutorService worker =
      Executors.newSingleThreadScheduledExecutor(
          r -> {
            Thread thread = new Thread(r, "phone-turn");
            thread.setDaemon(true);
            return thread;
          });

  PhoneTurn(Turns turns, Program helper, Executor eventThread, long patience, long pause) {
    this.turns = turns;
    this.helper = helper;
    this.eventThread = eventThread;
    this.patience = patience;
    this.pause = pause;
    worker.execute(() -> within(turns::openWindow));
  }

  /** The one of the app, where this computer allows it. */
  static PhoneHome.Relief live() {
    BackgroundLizzie helper =
        BackgroundLizzie.of(PhoneHelper.ARGUMENT, Config.resolvedWorkDirPath());
    if (helper == null) return PhoneHome.Relief.NONE;
    AtSignIn windows = new AtSignIn(AtSignIn.PHONE_HELPER);
    Program program =
        new Program() {
          @Override
          public void start() throws IOException {
            helper.start();
          }

          @Override
          public void atSignIn(boolean wanted) {
            if (wanted) windows.run(helper.command());
            else windows.stop();
          }
        };
    return new PhoneTurn(Own.TURNS, program, SwingUtilities::invokeLater, 8000, 6000);
  }

  /** A window is about to open, so the helper may give way while Lizzie starts. */
  static void announce() {
    if (BackgroundLizzie.of(PhoneHelper.ARGUMENT, Config.resolvedWorkDirPath()) == null) return;
    try {
      Own.TURNS.openWindow(); // when the helper looks at the lock just now, the next try gets it
    } catch (IOException e) {
      LOG.warn("The helper for the phone does not hear of this window", e);
    }
  }

  /** Lizzie goes back to a version that may not know the helper; one that does has it again. */
  static void leave() {
    new AtSignIn(AtSignIn.PHONE_HELPER).stop();
    try {
      Own.TURNS.endHelper();
    } catch (IOException e) {
      LOG.warn("The helper for the phone goes on", e);
    }
  }

  @Override
  public boolean isPossible() {
    return true;
  }

  @Override
  public void take(Runnable then) {
    worker.execute(
        () -> {
          if (!within(turns::takePhone)) LOG.info("Another window of Lizzie answers the phone");
          eventThread.execute(then);
        });
  }

  @Override
  public void keep(boolean wanted) {
    worker.schedule(wanted ? this::have : this::end, wanted ? pause : 0, TimeUnit.MILLISECONDS);
  }

  private void have() {
    try {
      turns.welcomeHelper();
      helper.atSignIn(true);
      if (!turns.isHelperThere()) helper.start();
    } catch (IOException e) {
      LOG.warn("The phone is not answered while Lizzie is closed", e);
    }
  }

  private void end() {
    helper.atSignIn(false);
    try {
      turns.endHelper();
    } catch (IOException e) {
      LOG.warn("The helper for the phone goes on", e);
    }
  }

  private interface Attempt {
    boolean succeeds() throws IOException;
  }

  private boolean within(Attempt attempt) {
    long end = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(patience);
    try {
      while (!attempt.succeeds()) {
        if (System.nanoTime() > end) return false;
        Thread.sleep(LOOK_MILLIS);
      }
      return true;
    } catch (IOException e) {
      LOG.warn("Cannot tell who answers the phone", e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
    return false;
  }

  void close() {
    worker.shutdownNow();
  }
}
