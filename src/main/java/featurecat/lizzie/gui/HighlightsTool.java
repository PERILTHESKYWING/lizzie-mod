package featurecat.lizzie.gui;

import featurecat.lizzie.highlights.GifWriter;
import featurecat.lizzie.highlights.Moment;
import featurecat.lizzie.highlights.Reel;
import featurecat.lizzie.highlights.Scene;
import featurecat.lizzie.rules.BoardHistoryNode;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/**
 * "Highlights": the few most dramatic moments of the game as a short film, to copy into a chat or
 * to save as an animated picture.
 */
final class HighlightsTool implements StudyTool {
  /** Where a finished film goes. */
  interface Outlet {
    /** Puts the file on the clipboard. */
    void copy(Path file);

    /** Whether there is a place to save it to besides that. */
    default boolean saves() {
      return true;
    }

    /** Asks where to save a file called {@code name}; empty when the user thought better of it. */
    java.util.Optional<Path> saveAs(String name);
  }

  /** The film's width in pixels: sharp on a phone, small enough to send. */
  static final int WIDTH = 560;

  private static final int LOOK_MILLIS = 700;

  private final StudyDesk desk;
  private final Path folder;
  private final Outlet outlet;
  private final JPanel view = new JPanel(new BorderLayout());
  private final StudyNotice notice;
  private final ReelPreview preview = new ReelPreview(this::running);
  private final StudyColumn list = new StudyColumn(StudyUi.PAD - 8);
  private final StudyText said = StudyText.muted("");
  private final StudyButton copy;
  private final StudyButton save;
  private final StudyRow buttons;
  private final Timer lookLater;

  private BoardHistoryNode root;

  /** The game the film is of. */
  private BoardHistoryNode filmed;

  private List<BoardHistoryNode> nodes = List.of();
  private final Map<Moment, StudyMoveRow> rows = new IdentityHashMap<>();
  private Reel reel;
  private ReelPainter painter;
  private String seen = "";
  private boolean open;

  HighlightsTool(StudyDesk desk, Path folder, Outlet outlet) {
    this.desk = desk;
    this.folder = folder;
    this.outlet = outlet;
    this.notice = new StudyNotice(desk);
    copy = StudyButton.main(StudyTexts.get("Study.reel.copy"), this::copy);
    save = StudyButton.plain(StudyTexts.get("Study.reel.save"), this::save);
    buttons = outlet.saves() ? StudyRow.equal(8, copy, save) : StudyRow.equal(8, copy);
    lookLater = new Timer(LOOK_MILLIS, event -> look());
    lookLater.setRepeats(false);
    view.setOpaque(false);
    StudyColumn head = new StudyColumn(StudyUi.PAD);
    head.put(notice.view(), 0);
    head.put(preview, 0);
    view.add(head, BorderLayout.NORTH);
    list.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
    view.add(list.scrolling(), BorderLayout.CENTER);
    StudyColumn foot = new StudyColumn(StudyUi.PAD);
    foot.put(said, 10);
    foot.put(buttons, 12);
    foot.setBorder(BorderFactory.createEmptyBorder(0, 0, 16, 0));
    view.add(foot, BorderLayout.SOUTH);
    buttons.setVisible(false);
  }

  @Override
  public String title() {
    return StudyTexts.get("Study.reel");
  }

  @Override
  public JComponent view() {
    return view;
  }

  @Override
  public void opened() {
    open = true;
    seen = "";
    look();
  }

  @Override
  public void closed() {
    open = false;
    lookLater.stop();
    preview.stop();
  }

  @Override
  public void boardChanged() {
    if (open && !lookLater.isRunning()) lookLater.start();
  }

  /** Reads the game again; a film that would be the same goes on running. */
  void look() {
    if (!open || desk.boardTaken()) return;
    root = desk.game().root();
    List<Scene> scenes =
        root == null
            ? List.of()
            : Scene.of(root, desk.game().boardWidth(), desk.game().boardHeight());
    List<Moment> moments = Moment.of(scenes);
    ProblemListSnapshot problems = desk.game().problems();
    boolean running = problems != null && problems.analysisRunning;
    long known = scenes.stream().filter(s -> !Double.isNaN(s.lead())).count();
    // Looked at here and there: that says nothing about the whole game.
    boolean partial = 2 * known < scenes.size();
    String state = running + " " + partial + " " + scenes.size() + " " + moments;
    if (state.equals(seen) && root == filmed) return;
    seen = state;
    boolean ready = known > 0 && !running && !moments.isEmpty();
    if (!ready || root != filmed) said.setText("");
    preview.setVisible(ready);
    buttons.setVisible(ready);
    list.clear();
    if (ready) {
      notice.hide();
      show(scenes, moments);
    } else {
      preview.stop();
      reel = null;
      if (running) notice.show(StudyTexts.get("Study.analysing"));
      else if (!partial) notice.show(StudyTexts.get("Study.reel.none"));
    }
    if (partial && !running) offerAnalysis();
    filmed = root;
    StudyPanel.refresh(list);
  }

  private void offerAnalysis() {
    notice.show(
        StudyTexts.get("Study.noAnalysis"),
        StudyTexts.get("Study.analyse"),
        () -> {
          desk.game().analyseGame();
          boardChanged();
        });
  }

  private void show(List<Scene> scenes, List<Moment> moments) {
    List<BoardHistoryNode> line = new ArrayList<>();
    for (BoardHistoryNode n = root; n != null; n = n.next().orElse(null)) line.add(n);
    nodes = line;
    reel = Reel.of(scenes, moments);
    painter =
        new ReelPainter(
            desk.game().playerName(true),
            desk.game().playerName(false),
            result(desk.result()),
            desk::stone);
    rows.clear();
    for (Moment moment : moments) {
      StudyMoveRow row =
          new StudyMoveRow(scenes.get(moment.at()).number(), "", () -> clicked(moment));
      row.setWord(ReelPainter.caption(moment), StudyUi.TEXT);
      row.write(false);
      list.put(row, 2);
      rows.put(moment, row);
    }
    // While KataGo thinks on, the same film goes on with new numbers.
    if (root == filmed) preview.change(reel, painter);
    else preview.show(reel, painter);
  }

  /** Lights up the row of the moment that is running. */
  private void running(Moment moment) {
    rows.forEach((each, row) -> row.setOpen(each == moment));
  }

  private void clicked(Moment moment) {
    preview.jump(moment);
    desk.game().show(nodes.get(moment.at()));
    desk.game().refreshBoard();
  }

  /** How the game ended in words, from a record's "B+3.5" or "W+R"; "" when unknown. */
  static String result(String record) {
    String value = record == null ? "" : record.trim().toUpperCase(Locale.ROOT);
    if (value.equals("0") || value.startsWith("DRAW") || value.startsWith("JIGO")) {
      return StudyTexts.get("Study.count.draw");
    }
    boolean black = value.startsWith("B+");
    if (!black && !value.startsWith("W+")) return "";
    String by = value.substring(2).trim();
    if (by.matches("\\d+(\\.\\d+)?")) {
      return StudyTexts.get(
          black ? "Study.count.black" : "Study.count.white",
          new BigDecimal(by).stripTrailingZeros().toPlainString());
    }
    String who = StudyTexts.get(black ? "Study.black" : "Study.white");
    boolean resigned = by.equals("R") || by.startsWith("RES");
    return StudyTexts.get(resigned ? "Study.reel.resigned" : "Study.reel.won", who);
  }

  // Sharing

  private void copy() {
    make(
        reel,
        painter,
        folder.resolve(fileName()),
        file -> {
          outlet.copy(file);
          said.setText(StudyTexts.get("Study.reel.copied"));
        });
  }

  private void save() {
    Reel film = reel; // the board may show another game once the place is chosen
    ReelPainter own = painter;
    outlet
        .saveAs(fileName())
        .ifPresent(
            to ->
                make(
                    film,
                    own,
                    to,
                    file ->
                        said.setText(
                            StudyTexts.get("Study.reel.saved", file.getFileName().toString()))));
  }

  private String fileName() {
    String names = desk.game().playerName(true) + " - " + desk.game().playerName(false);
    return names.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").trim() + ".gif";
  }

  private void make(Reel film, ReelPainter own, Path target, Consumer<Path> done) {
    own.prepare(film, WIDTH);
    said.setText(StudyTexts.get("Study.reel.making"));
    copy.setEnabled(false);
    save.setEnabled(false);
    CompletableFuture.runAsync(
            () -> {
              try {
                write(film, own, WIDTH, target);
              } catch (IOException e) {
                throw new CompletionException(e);
              }
            })
        .whenComplete(
            (written, failure) ->
                SwingUtilities.invokeLater(
                    () -> {
                      copy.setEnabled(true);
                      save.setEnabled(true);
                      try {
                        if (failure != null) said.setText(why(failure, target));
                        else done.accept(target);
                      } catch (IllegalStateException e) { // another program holds the clipboard
                        said.setText(StudyTexts.get("Study.fox.failed", e.getLocalizedMessage()));
                      }
                    }));
  }

  private static String why(Throwable failure, Path target) {
    Throwable cause = failure.getCause() == null ? failure : failure.getCause();
    return cause instanceof IOException
        ? StudyTexts.get("Study.reel.failed", target.toAbsolutePath().getParent())
        : StudyTexts.get("Study.fox.failed", cause);
  }

  /** Paints the film into {@code target}; the file is there only once it is complete. */
  static void write(Reel reel, ReelPainter painter, int width, Path target) throws IOException {
    Path folder = target.toAbsolutePath().getParent();
    Files.createDirectories(folder);
    Path unfinished = Files.createTempFile(folder, "film", ".part");
    try {
      List<BufferedImage> samples = new ArrayList<>();
      List<Reel.Frame> frames = reel.frames();
      for (Reel.Frame frame : frames) {
        boolean telling = frame.mark() != Reel.Mark.NONE || frame.part() != Reel.Part.MOMENT;
        if (telling) samples.add(picture(painter, width, frame));
      }
      try (OutputStream out = new BufferedOutputStream(Files.newOutputStream(unfinished));
          GifWriter gif = new GifWriter(out, samples)) {
        for (Reel.Frame frame : frames) gif.add(picture(painter, width, frame), frame.millis());
      }
      Files.move(unfinished, target, StandardCopyOption.REPLACE_EXISTING);
    } finally {
      Files.deleteIfExists(unfinished);
    }
  }

  private static BufferedImage picture(ReelPainter painter, int width, Reel.Frame frame) {
    Dimension size = ReelPainter.size(width);
    BufferedImage picture = new BufferedImage(size.width, size.height, BufferedImage.TYPE_INT_RGB);
    Graphics2D g = picture.createGraphics();
    try {
      painter.paint(g, width, frame);
    } finally {
      g.dispose();
    }
    return picture;
  }

  // For tests

  StudyNotice notice() {
    return notice;
  }

  ReelPreview preview() {
    return preview;
  }

  StudyColumn list() {
    return list;
  }

  StudyButton copyButton() {
    return copy;
  }

  StudyButton saveButton() {
    return save;
  }

  String said() {
    return said.text();
  }
}
