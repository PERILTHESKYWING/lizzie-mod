package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import featurecat.lizzie.tsumego.HuntEngineCommand;
import featurecat.lizzie.tsumego.HuntLibrary;
import featurecat.lizzie.tsumego.HuntedSgf;
import featurecat.lizzie.tsumego.KataGoJudge;
import featurecat.lizzie.tsumego.SampleFiles;
import featurecat.lizzie.tsumego.ShapeMiner;
import featurecat.lizzie.tsumego.TrapHunt;
import featurecat.lizzie.util.AnalysisEngineCommandHelper;
import featurecat.lizzie.util.Utils;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GraphicsEnvironment;
import java.awt.Window;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;
import java.util.function.Predicate;
import java.util.function.Supplier;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The big-problem hunt: KataGo plays new insides in sample walls and keeps the positions where its
 * own first instinct fails and one hidden move works. The hunt runs on in the background after the
 * window closes, and once started it comes back by itself a minute after the app starts, until the
 * user presses Stop; problems wait in the work folder's {@code tsumego/hunt/new} and open one at a
 * time.
 */
public final class TsumegoHuntDialog extends JDialog {
  private static final Logger LOG = LoggerFactory.getLogger(TsumegoHuntDialog.class);

  /** One hunt for the whole app (event thread only). */
  private static HuntLibrary library;

  private static TrapHunt.Stats lastStats = new TrapHunt.Stats();
  private static int lastFound;
  private static String lastError = "";
  private static int sampleCount;
  private static TsumegoHuntDialog showing;
  private static boolean resumeScheduled;

  /** How long after start-up a hunt left running resumes, so the app's own engine starts first. */
  static final int RESUME_DELAY_MS = 60_000;

  private final ResourceBundle bundle;
  private final Predicate<File> open;
  private final JFontLabel status = new JFontLabel(" ");
  private final JFontLabel samples = new JFontLabel(" ");
  private final JFontButton startStop = new JFontButton(" ");
  private final JFontButton next = new JFontButton(" ");

  private TsumegoHuntDialog(Window owner, ResourceBundle bundle, Predicate<File> open) {
    super(owner, bundle.getString("TsumegoHunt.title"), ModalityType.MODELESS);
    this.bundle = bundle;
    this.open = open;
    setDefaultCloseOperation(DISPOSE_ON_CLOSE);
    JFontLabel note =
        new JFontLabel(
            "<html><body style='width:380px'>"
                + bundle.getString("TsumegoHunt.note")
                + "</body></html>");
    JPanel text = new JPanel();
    text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
    text.setBorder(BorderFactory.createEmptyBorder(12, 14, 8, 14));
    text.add(note);
    text.add(Box.createVerticalStrut(12));
    text.add(samples);
    text.add(Box.createVerticalStrut(6));
    text.add(status);
    JFontButton load = new JFontButton(bundle.getString("TsumegoHunt.samples"));
    load.addActionListener(e -> loadSamples());
    startStop.addActionListener(e -> startOrStop());
    next.addActionListener(e -> openNext());
    JFontButton close = new JFontButton(bundle.getString("TsumegoSolve.close"));
    close.addActionListener(e -> dispose());
    JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
    buttons.add(load);
    buttons.add(startStop);
    buttons.add(next);
    buttons.add(close);
    getContentPane().add(text, BorderLayout.CENTER);
    getContentPane().add(buttons, BorderLayout.SOUTH);
    refresh();
    pack();
    setLocationRelativeTo(owner);
  }

  /**
   * Shows the hunt window. The first time it also starts the hunt; later it starts only a hunt the
   * user left running, so looking at the problems found does not put the GPU back to work.
   *
   * @param settings the app's settings, for the analysis engine command
   * @param open loads a problem file onto the board; false when that failed
   */
  public static void open(
      Window owner, ResourceBundle bundle, Supplier<Config> settings, Predicate<File> open) {
    if (showing != null && showing.isDisplayable()) {
      showing.toFront();
      return;
    }
    HuntLibrary lib = library(bundle, settings);
    TsumegoHuntDialog dialog = new TsumegoHuntDialog(owner, bundle, open);
    showing = dialog;
    if (!lib.running() && (lib.resumeWanted() || !lib.usedBefore())) {
      dialog.startOrStop();
    }
    dialog.setVisible(true);
  }

  /**
   * Starts the hunt a minute from now if it was running when the app last closed (the user did not
   * press Stop). Only the first call per app run counts.
   */
  public static void resumeLater(ResourceBundle bundle, Supplier<Config> settings) {
    if (resumeScheduled || GraphicsEnvironment.isHeadless()) {
      return;
    }
    resumeScheduled = true;
    Timer timer =
        new Timer(
            RESUME_DELAY_MS,
            e -> {
              if (Files.exists(folder().resolve(HuntLibrary.RESUME_MARK))) {
                HuntLibrary lib = library(bundle, settings);
                if (!lib.running()) {
                  lib.start(listener());
                  if (showing != null && showing.isDisplayable()) {
                    showing.refresh();
                  }
                }
              }
            });
    timer.setRepeats(false);
    timer.start();
  }

  static Path folder() {
    return Config.resolvedWorkDirPath().resolve("tsumego").resolve("hunt");
  }

  private static HuntLibrary library(ResourceBundle bundle, Supplier<Config> settings) {
    if (library == null) {
      library =
          new HuntLibrary(
              folder(),
              () -> startEngine(settings.get()),
              f ->
                  HuntedSgf.write(
                      f,
                      bundle.getString(
                          f.kill ? "TsumegoCreate.task.kill" : "TsumegoCreate.task.live"),
                      koNote(bundle, f.koLevel),
                      bundle.getString(
                          f.kill ? "TsumegoCreate.correct.kill" : "TsumegoCreate.correct.live"),
                      bundle.getString(
                          f.kill ? "TsumegoCreate.wrong.lives" : "TsumegoCreate.wrong.dies"),
                      "LizzieYzy Next"),
              TrapHunt.Settings.standard());
      List<byte[]> boards = readSamples();
      sampleCount = boards.size();
      library.setSamples(boards);
    }
    return library;
  }

  private static KataGoJudge startEngine(Config settings) throws IOException {
    AnalysisEngineCommandHelper.Result r =
        AnalysisEngineCommandHelper.resolveHumanSlCommand(settings);
    if (!r.isSuccess()) {
      throw new IOException(r.getMessage());
    }
    List<String> parts = Utils.splitCommand(r.getCommand());
    for (int i = 0; i < parts.size(); i++) {
      if ("gtp".equalsIgnoreCase(parts.get(i))) {
        parts.set(i, "analysis");
      }
    }
    // With the HumanSL model the hunt also rates each problem by the ranks whose instinct finds it.
    Path human = HumanSlGameController.resolveDefaultHumanModel();
    if (human != null && !parts.contains("-human-model") && !parts.contains("--human-model")) {
      parts.add("-human-model");
      parts.add(human.toAbsolutePath().toString());
    }
    return KataGoJudge.start(HuntEngineCommand.tuned(parts, HuntEngineCommand.FILES));
  }

  /** The root comment's second line: whether the answer works by ko or approach ko. */
  static String koNote(ResourceBundle bundle, int koLevel) {
    switch (koLevel) {
      case 0:
        return "";
      case 1:
        return bundle.getString("TsumegoHunt.ko");
      case 2:
        return bundle.getString("TsumegoHunt.approachKo1");
      default:
        return bundle.getString("TsumegoHunt.approachKo2");
    }
  }

  private static List<byte[]> readSamples() {
    Path file = folder().resolve("samples.txt");
    try {
      return Files.exists(file)
          ? ShapeMiner.parseSamples(Files.readAllLines(file, StandardCharsets.UTF_8))
          : List.of();
    } catch (IOException e) {
      LOG.warn("Could not read the hunt's samples {}", file, e);
      return List.of();
    }
  }

  private void loadSamples() {
    // SGF problems, folders of them or a text file of boards; several at once.
    JFileChooser chooser = new JFileChooser(Files.isDirectory(folder()) ? folder().toFile() : null);
    chooser.setFileSelectionMode(JFileChooser.FILES_AND_DIRECTORIES);
    chooser.setMultiSelectionEnabled(true);
    if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
      return;
    }
    try {
      List<Path> picked = new ArrayList<>();
      for (File f : chooser.getSelectedFiles()) {
        picked.add(f.toPath());
      }
      if (picked.isEmpty() && chooser.getSelectedFile() != null) {
        picked.add(chooser.getSelectedFile().toPath());
      }
      List<String> lines = SampleFiles.read(picked);
      List<byte[]> boards = ShapeMiner.parseSamples(lines);
      if (boards.isEmpty()) {
        Utils.showMsg(bundle.getString("TsumegoHunt.noSamples"));
        return;
      }
      Files.createDirectories(folder());
      Files.write(folder().resolve("samples.txt"), lines, StandardCharsets.UTF_8);
      // A running hunt switches to the new walls at its next batch.
      library.setSamples(boards);
      sampleCount = boards.size();
    } catch (IOException e) {
      LOG.warn("Could not load hunt samples", e);
      Utils.showMsg(e.getLocalizedMessage());
    }
    refresh();
  }

  private void startOrStop() {
    if (library.running()) {
      library.setResumeWanted(false);
      library.stop();
    } else {
      library.setResumeWanted(true);
      library.start(listener());
    }
    refresh();
  }

  /** Shows the background thread's counts in the window, if it is open. */
  private static HuntLibrary.Listener listener() {
    lastError = "";
    return (stats, found, error) ->
        SwingUtilities.invokeLater(
            () -> {
              lastStats = stats;
              lastFound = found;
              if (error != null) {
                lastError = error;
              }
              if (showing != null && showing.isDisplayable()) {
                showing.refresh();
              }
            });
  }

  private void openNext() {
    try {
      Path file = library.takeNext();
      if (file != null && !open.test(file.toFile())) {
        Utils.showMsg(MessageFormat.format(bundle.getString("TsumegoCreate.openFailed"), file));
      }
    } catch (IOException e) {
      LOG.warn("Could not open the next hunted problem", e);
      Utils.showMsg(e.getLocalizedMessage());
    }
    refresh();
  }

  static String statusText(ResourceBundle bundle, long positions, int found, String error) {
    String counts = MessageFormat.format(bundle.getString("TsumegoHunt.status"), positions, found);
    return error.isEmpty()
        ? counts
        : counts + " " + MessageFormat.format(bundle.getString("TsumegoHunt.stopped"), error);
  }

  private void refresh() {
    samples.setText(
        sampleCount == 0
            ? bundle.getString("TsumegoHunt.cornersOnly")
            : MessageFormat.format(bundle.getString("TsumegoHunt.samplesLoaded"), sampleCount));
    status.setText(statusText(bundle, lastStats.positions, lastFound, lastError));
    boolean running = library != null && library.running();
    boolean stopping = running && library.stopping(); // the engine finishes its search first
    startStop.setText(
        bundle.getString(
            stopping
                ? "TsumegoSolve.stopping"
                : running ? "TsumegoHunt.stop" : "TsumegoHunt.start"));
    startStop.setEnabled(!stopping);
    int waiting = library == null ? 0 : library.fresh().size();
    next.setText(MessageFormat.format(bundle.getString("TsumegoHunt.next"), waiting));
    next.setEnabled(waiting > 0);
    pack();
  }
}
