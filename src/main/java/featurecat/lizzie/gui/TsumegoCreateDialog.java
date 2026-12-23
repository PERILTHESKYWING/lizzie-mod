package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import featurecat.lizzie.tsumego.CreatedProblem;
import featurecat.lizzie.tsumego.ProblemPool;
import featurecat.lizzie.tsumego.TsumegoCreator;
import featurecat.lizzie.tsumego.TsumegoOutcome;
import featurecat.lizzie.tsumego.TsumegoSgf;
import featurecat.lizzie.util.Utils;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Window;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.MessageFormat;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.ResourceBundle;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;
import javax.swing.BorderFactory;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * One click, one new life-and-death problem: takes a ready one from the pool at once, or makes one
 * with progress shown (several threads race; Cancel stops them). The problem is saved as an SGF
 * file under the work folder's {@code tsumego/created} and opened on the board; the pool then
 * refills in the background.
 */
public final class TsumegoCreateDialog extends JDialog {
  private static final Logger LOG = LoggerFactory.getLogger(TsumegoCreateDialog.class);

  /** Problems kept ready on disk. */
  static final int POOL_SIZE = 3;

  /** One pool for the whole app (event thread only): every dialog shares its folder. */
  private static ProblemPool pool;

  private final ResourceBundle bundle;
  private final Predicate<File> open;
  private final AtomicBoolean cancelled = new AtomicBoolean();
  private final AtomicLong attempts = new AtomicLong();
  private final long started = System.nanoTime();
  private final JFontLabel progress = new JFontLabel(" ");
  private final Timer ticker;

  private TsumegoCreateDialog(Window owner, ResourceBundle bundle, Predicate<File> open) {
    super(owner, bundle.getString("TsumegoCreate.title"), ModalityType.APPLICATION_MODAL);
    this.bundle = bundle;
    this.open = open;
    setDefaultCloseOperation(DISPOSE_ON_CLOSE);
    JFontLabel note = new JFontLabel(bundle.getString("TsumegoCreate.note"));
    note.setBorder(BorderFactory.createEmptyBorder(10, 12, 2, 12));
    progress.setBorder(BorderFactory.createEmptyBorder(6, 12, 8, 12));
    JFontButton cancel = new JFontButton(bundle.getString("TsumegoCreate.cancel"));
    cancel.addActionListener(e -> dispose());
    JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
    buttons.add(cancel);
    AppleStyleSupport.padDialogButtons(buttons);
    getContentPane().add(note, BorderLayout.NORTH);
    getContentPane().add(progress, BorderLayout.CENTER);
    getContentPane().add(buttons, BorderLayout.SOUTH);
    ticker = new Timer(250, e -> showProgress());
    addWindowListener(
        new WindowAdapter() {
          @Override
          public void windowClosed(WindowEvent e) {
            cancelled.set(true);
            ticker.stop();
          }
        });
    showProgress();
    ticker.start();
    pack();
    setLocationRelativeTo(owner);
  }

  /**
   * Opens a new problem on the board: a ready one at once, otherwise after making one.
   *
   * @param open loads a saved problem file onto the board; false when that failed
   */
  public static void open(Window owner, ResourceBundle bundle, Predicate<File> open) {
    ProblemPool p = pool(bundle);
    String ready = p.take();
    if (ready != null) {
      if (!deliver(ready, bundle, open)) {
        p.add(ready);
      }
      p.refill();
      return;
    }
    TsumegoCreateDialog dialog = new TsumegoCreateDialog(owner, bundle, open);
    dialog.makeInBackground(p);
    dialog.setVisible(true);
  }

  private static ProblemPool pool(ResourceBundle bundle) {
    if (pool == null) {
      Path dir = Config.resolvedWorkDirPath().resolve("tsumego").resolve("pool");
      pool =
          new ProblemPool(
              dir, POOL_SIZE, TsumegoCreator.maker(new Wording(bundle), "LizzieYzy Next"));
    }
    return pool;
  }

  private void makeInBackground(ProblemPool p) {
    int threads = Math.max(1, Runtime.getRuntime().availableProcessors() - 1);
    Thread worker =
        new Thread(
            () -> {
              String sgf = null;
              try {
                sgf =
                    p.makeNow(
                        threads, cancelled::get, n -> attempts.accumulateAndGet(n, Math::max));
              } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
              } catch (RuntimeException e) {
                LOG.warn("Making a tsumego failed", e);
              }
              String made = sgf;
              SwingUtilities.invokeLater(() -> finish(made, p));
            },
            "tsumego-create");
    worker.setDaemon(true);
    worker.start();
  }

  private void showProgress() {
    long seconds = (System.nanoTime() - started) / 1_000_000_000L;
    progress.setText(
        MessageFormat.format(bundle.getString("TsumegoCreate.making"), attempts.get(), seconds));
  }

  private void finish(String sgf, ProblemPool p) {
    boolean wanted = isDisplayable() && !cancelled.get();
    dispose();
    if (sgf != null && wanted) {
      if (!deliver(sgf, bundle, open)) {
        p.add(sgf);
      }
    } else if (sgf != null) {
      // Cancelled just as it finished: keep it for the next click.
      p.add(sgf);
    } else if (wanted) {
      Utils.showMsg(bundle.getString("TsumegoCreate.failed"));
    }
    p.refill();
  }

  /** Saves the problem under the work folder and opens it on the board; false if saving failed. */
  private static boolean deliver(String sgf, ResourceBundle bundle, Predicate<File> open) {
    Path dir = Config.resolvedWorkDirPath().resolve("tsumego").resolve("created");
    String name = "tsumego-" + new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date());
    try {
      Files.createDirectories(dir);
      Path file = dir.resolve(name + ".sgf");
      for (int i = 2; Files.exists(file); i++) {
        file = dir.resolve(name + "-" + i + ".sgf");
      }
      Files.write(file, sgf.getBytes(StandardCharsets.UTF_8));
      if (!open.test(file.toFile())) {
        Utils.showMsg(MessageFormat.format(bundle.getString("TsumegoCreate.openFailed"), file));
      }
      return true;
    } catch (IOException e) {
      LOG.warn("Could not save the new tsumego in {}", dir, e);
      Utils.showMsg(MessageFormat.format(bundle.getString("TsumegoCreate.saveFailed"), dir));
      return false;
    }
  }

  /** The comments written into the SGF, from the bundle. */
  static final class Wording implements TsumegoSgf.Wording {
    private final ResourceBundle bundle;

    Wording(ResourceBundle bundle) {
      this.bundle = bundle;
    }

    @Override
    public String task(CreatedProblem problem) {
      boolean ko = problem.outcome().kind() == TsumegoOutcome.Kind.KO;
      boolean kill = problem.goal() == TsumegoCreator.Goal.KILL;
      String key = kill ? (ko ? "task.koKill" : "task.kill") : (ko ? "task.koLive" : "task.live");
      return bundle.getString("TsumegoCreate." + key);
    }

    @Override
    public String correct(CreatedProblem problem) {
      switch (problem.outcome().kind()) {
        case KO:
          return bundle.getString("TsumegoCreate.correct.ko");
        case SEKI:
        case KO_FOR_SEKI:
          return bundle.getString("TsumegoCreate.correct.seki");
        default:
          return bundle.getString(
              problem.goal() == TsumegoCreator.Goal.KILL
                  ? "TsumegoCreate.correct.kill"
                  : "TsumegoCreate.correct.live");
      }
    }

    @Override
    public String wrong(CreatedProblem problem, CreatedProblem.Variation variation) {
      TsumegoOutcome.Kind kind = variation.result().kind();
      boolean kill = problem.goal() == TsumegoCreator.Goal.KILL;
      boolean koIsBest = problem.outcome().kind() == TsumegoOutcome.Kind.KO;
      String key;
      if (kind == TsumegoOutcome.Kind.CLEAN_LIFE && kill) {
        key = "wrong.lives";
      } else if (kind == TsumegoOutcome.Kind.CLEAN_KILL && !kill) {
        key = "wrong.dies";
      } else if (kind == TsumegoOutcome.Kind.SEKI || kind == TsumegoOutcome.Kind.KO_FOR_SEKI) {
        key = kill ? "wrong.seki" : "wrong.onlySeki";
      } else if (kind == TsumegoOutcome.Kind.KO) {
        key = koIsBest ? "wrong.koWorse" : "wrong.ko";
      } else {
        key = "wrong";
      }
      return bundle.getString("TsumegoCreate." + key);
    }
  }
}
