package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.GameDates;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Window;
import java.io.File;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.filechooser.FileNameExtensionFilter;

/** What the progress window asks in a window of its own: names, and files. */
final class ProgressAsk {
  /** Where the folder of the kifus picked last is remembered. */
  private static final String FOLDER = "kifus";

  private final ProgressTexts texts;
  private final ProgressSeen seen;

  ProgressAsk(ProgressTexts texts, ProgressSeen seen) {
    this.texts = texts;
    this.seen = seen;
  }

  /** Opens where kifus were found last time, or in the user's own folder. */
  private JFileChooser chooser(String title) {
    String last = seen.text(FOLDER);
    JFileChooser chooser = new JFileChooser(last.isEmpty() ? null : last);
    chooser.setDialogTitle(texts.get(title));
    return chooser;
  }

  private boolean picked(JFileChooser chooser, Component over) {
    if (chooser.showOpenDialog(over) != JFileChooser.APPROVE_OPTION) return false;
    seen.put(FOLDER, chooser.getCurrentDirectory().getPath());
    return true;
  }

  /**
   * Asks for a list of players, or for a folder of kifus to find them in.
   *
   * @param kifus called with the files and the name of their collection
   */
  void players(Component over, Consumer<List<String>> names, BiConsumer<List<Path>, String> kifus) {
    Sheet sheet = new Sheet(over, texts.get("wall.add"), texts.get("wall.addAbout"), "", 520, 420);
    sheet.button(
        texts.get("wall.folder"),
        false,
        () -> {
          sheet.close();
          files(over, kifus);
        });
    sheet.button(
        texts.get("wall.hang"),
        true,
        () -> {
          List<String> written = featurecat.lizzie.progress.Rivals.names(sheet.text());
          sheet.close();
          if (!written.isEmpty()) names.accept(written);
        });
    sheet.open();
  }

  /** Shows the list of who is who, to be changed. */
  void names(Component over, String list, Consumer<String> save) {
    Sheet sheet =
        new Sheet(over, texts.get("people.names"), texts.get("people.namesAbout"), list, 620, 520);
    sheet.button(texts.get("cancel"), false, sheet::close);
    sheet.button(
        texts.get("save"),
        true,
        () -> {
          String written = sheet.text();
          sheet.close();
          if (!written.equals(list)) save.accept(written);
        });
    sheet.open();
  }

  /** Asks for SGF files, archives and folders; the collection is named after where they lie. */
  void files(Component over, BiConsumer<List<Path>, String> then) {
    JFileChooser chooser = chooser("people.add");
    chooser.setMultiSelectionEnabled(true);
    chooser.setFileSelectionMode(JFileChooser.FILES_AND_DIRECTORIES);
    chooser.setFileFilter(new FileNameExtensionFilter("SGF / ZIP", "sgf", "zip"));
    if (!picked(chooser, over)) return;
    File[] picked = chooser.getSelectedFiles();
    if (picked == null || picked.length == 0) return;
    then.accept(Arrays.stream(picked).map(File::toPath).toList(), collection(picked[0]));
  }

  /** Asks for SGF files, archives and folders. */
  void kifus(Component over, Consumer<List<Path>> then) {
    files(over, (files, collection) -> then.accept(files));
  }

  /** Asks for one folder. */
  void folder(Component over, Consumer<Path> then) {
    JFileChooser chooser = chooser("games.addFolder");
    chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
    if (!picked(chooser, over)) return;
    if (chooser.getSelectedFile() != null) then.accept(chooser.getSelectedFile().toPath());
  }

  /** Asks for the player's name on Fox. */
  void name(Component over, Consumer<String> then) {
    Slip slip = new Slip(over, texts, texts.get("games.addFox"), texts.get("games.addFoxAbout"));
    slip.ask("", written -> "", name -> name.isBlank() ? null : name.strip(), then);
  }

  /**
   * Asks for the day of a game, written in any way.
   *
   * @param game what the player knows it by
   * @param day the day it has now, or null: then today is offered
   */
  void date(Component over, String game, LocalDate day, Consumer<LocalDate> then) {
    LocalDate today = LocalDate.now();
    GameDates.Order order = GameDates.order(List.of(), today, GameDates.country());
    Slip slip = new Slip(over, texts, texts.get("games.when"), texts.get("games.whenAbout"));
    slip.about(game);
    slip.ask(
        (day == null ? today : day).toString(),
        written -> {
          LocalDate read = GameDates.typed(written, order, today);
          return read == null
              ? texts.get("games.noDay")
              : texts.dayName(read) + ", " + texts.dayAndYear(read);
        },
        written -> GameDates.typed(written, order, today),
        then);
  }

  /** A folder gives its name, an archive its own without the ending, a file that of its folder. */
  static String collection(File picked) {
    String name = picked.getName();
    if (picked.isDirectory()) return name;
    if (name.toLowerCase(java.util.Locale.ROOT).endsWith(".zip")) {
      return name.substring(0, name.length() - 4);
    }
    File folder = picked.getAbsoluteFile().getParentFile();
    return folder == null || folder.getName().isEmpty() ? name : folder.getName();
  }

  /** A sheet of paper with a line that says what goes on it, and buttons under it. */
  private static final class Sheet {
    private final JDialog dialog;
    private final JTextArea area;
    private final JPanel buttons = new JPanel();
    private final Component over;

    Sheet(Component over, String title, String about, String text, int width, int height) {
      this.over = over;
      Window owner = over == null ? null : SwingUtilities.getWindowAncestor(over);
      dialog = new JDialog(owner, title, Dialog.ModalityType.APPLICATION_MODAL);
      area = new JTextArea(text);
      area.setFont(StudyUi.font(text + "\u6C38", false, 20));
      area.setForeground(ProgressStyle.TEXT);
      area.setBackground(ProgressStyle.CARD);
      area.setCaretColor(ProgressStyle.JADE);
      area.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));
      area.putClientProperty(
          RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      area.getAccessibleContext().setAccessibleName(about);
      JScrollPane scroll = new ProgressScroll(area);
      JPanel content = new JPanel(new BorderLayout(0, 18));
      content.setBackground(ProgressStyle.GROUND);
      content.setBorder(BorderFactory.createEmptyBorder(24, 26, 24, 26));
      content.add(new Words(about, false, width - 60), BorderLayout.NORTH);
      content.add(scroll, BorderLayout.CENTER);
      buttons.setOpaque(false);
      buttons.setLayout(new BoxLayout(buttons, BoxLayout.X_AXIS));
      content.add(buttons, BorderLayout.SOUTH);
      dialog.setContentPane(content);
      dialog.setSize(width, height);
      dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
      dialog
          .getRootPane()
          .registerKeyboardAction(
              e -> close(),
              javax.swing.KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_ESCAPE, 0),
              JComponent.WHEN_IN_FOCUSED_WINDOW);
    }

    void button(String words, boolean main, Runnable press) {
      StudyButton b =
          main
              ? StudyButton.main(words, press)
                  .surface(ProgressStyle.UP, ProgressStyle.JADE)
                  .inks(java.awt.Color.WHITE, java.awt.Color.WHITE)
              : StudyButton.plain(words, press)
                  .surface(ProgressStyle.TRACK, ProgressStyle.RAISED)
                  .inks(ProgressStyle.TEXT, ProgressStyle.TEXT);
      if (main) buttons.add(Box.createHorizontalGlue());
      b.setMaximumSize(b.getPreferredSize());
      buttons.add(b);
    }

    String text() {
      return area.getText();
    }

    void open() {
      dialog.setLocationRelativeTo(over);
      dialog.setVisible(true);
    }

    void close() {
      dialog.dispose();
    }
  }

  /** A few lines of words. */
  static final class Words extends JComponent {
    private final String words;
    private final boolean bold;
    private final int width;

    Words(String words, boolean bold, int width) {
      this.words = words;
      this.bold = bold;
      this.width = width;
    }

    @Override
    public Dimension getPreferredSize() {
      java.awt.FontMetrics fm = getFontMetrics(StudyUi.font(words, bold, ProgressStyle.BODY));
      int lines = ProgressStyle.wrap(words, fm::stringWidth, width).size();
      return new Dimension(width, lines * 26 + 2);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
      Graphics2D g = (Graphics2D) graphics.create();
      StudyUi.smooth(g);
      ProgressStyle.lines(
          g, words, bold, ProgressStyle.BODY, ProgressStyle.TEXT, 0, 19, getWidth());
      g.dispose();
    }
  }
}
