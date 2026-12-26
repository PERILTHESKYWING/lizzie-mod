package featurecat.lizzie.gui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Window;
import java.awt.event.KeyEvent;
import java.util.function.Consumer;
import java.util.function.Function;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;

/** A slip of paper with one line to fill in, which says under it how that line was understood. */
final class Slip {
  private static final int WIDTH = 520;

  private final ProgressTexts texts;
  private final Component over;
  private final String title;
  private JDialog dialog;
  private final JPanel content = new JPanel();
  private final JPanel head = new JPanel(new BorderLayout(0, 6));
  private final Said said = new Said();
  private ProgressField field;
  private StudyButton save;

  Slip(Component over, ProgressTexts texts, String title, String about) {
    this.over = over;
    this.texts = texts;
    this.title = title;
    content.setLayout(new BorderLayout(0, 16));
    content.setBackground(ProgressStyle.GROUND);
    content.setBorder(
        BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(ProgressStyle.LIP),
            BorderFactory.createEmptyBorder(24, 26, 24, 26)));
    head.setOpaque(false);
    head.add(new ProgressAsk.Words(about, false, WIDTH - 52), BorderLayout.CENTER);
    content.add(head, BorderLayout.NORTH);
  }

  /** What the slip is for, in a line above the rest. */
  void about(String what) {
    head.add(new ProgressAsk.Words(what, true, WIDTH - 52), BorderLayout.NORTH);
  }

  /**
   * Shows the slip and waits until it is gone.
   *
   * @param show what the line is taken to mean
   * @param read what it means, or null while it means nothing: then it cannot be saved
   */
  <T> void ask(
      String written, Function<String, String> show, Function<String, T> read, Consumer<T> then) {
    fill(written, show, read, then);
    Window owner = over == null ? null : SwingUtilities.getWindowAncestor(over);
    dialog = new JDialog(owner, title, Dialog.ModalityType.APPLICATION_MODAL);
    dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
    dialog.setContentPane(content);
    dialog
        .getRootPane()
        .registerKeyboardAction(
            e -> close(),
            KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0),
            JComponent.WHEN_IN_FOCUSED_WINDOW);
    dialog.pack();
    dialog.setLocationRelativeTo(over);
    field.selectAll();
    dialog.setVisible(true);
  }

  /** Puts the line and the buttons on it. */
  <T> JComponent fill(
      String written, Function<String, String> show, Function<String, T> read, Consumer<T> then) {
    Runnable changed =
        () -> {
          if (save == null) return;
          said.say(show.apply(field.getText()), read.apply(field.getText()) != null);
          save.setEnabled(read.apply(field.getText()) != null);
        };
    field = new ProgressField("", 20, changed);
    field.setPreferredSize(new Dimension(WIDTH - 52, 48));
    field.setText(written);
    Runnable done =
        () -> {
          T meant = read.apply(field.getText());
          if (meant == null) return;
          close();
          then.accept(meant);
        };
    field.addActionListener(e -> done.run());
    StudyButton cancel =
        StudyButton.plain(texts.get("cancel"), this::close)
            .surface(ProgressStyle.TRACK, ProgressStyle.RAISED)
            .inks(ProgressStyle.TEXT, ProgressStyle.TEXT);
    save =
        StudyButton.main(texts.get("save"), done)
            .surface(ProgressStyle.UP, ProgressStyle.JADE)
            .inks(Color.WHITE, Color.WHITE);
    JPanel middle = new JPanel(new BorderLayout(0, 8));
    middle.setOpaque(false);
    middle.add(field, BorderLayout.NORTH);
    middle.add(said, BorderLayout.CENTER);
    JPanel buttons = new JPanel();
    buttons.setOpaque(false);
    buttons.setLayout(new BoxLayout(buttons, BoxLayout.X_AXIS));
    for (StudyButton b : new StudyButton[] {cancel, save}) b.setMaximumSize(b.getPreferredSize());
    buttons.add(cancel);
    buttons.add(Box.createHorizontalGlue());
    buttons.add(save);
    content.add(middle, BorderLayout.CENTER);
    content.add(buttons, BorderLayout.SOUTH);
    changed.run();
    return content;
  }

  private void close() {
    if (dialog != null) dialog.dispose();
  }

  /** How the line was understood. */
  private static final class Said extends JComponent {
    private String words = "";
    private boolean good;

    void say(String now, boolean understood) {
      words = now;
      good = understood;
      repaint();
    }

    @Override
    public Dimension getPreferredSize() {
      return new Dimension(WIDTH - 52, words.isEmpty() ? 0 : 30);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
      Graphics2D g = (Graphics2D) graphics.create();
      StudyUi.smooth(g);
      ProgressStyle.fitted(
          g,
          words,
          true,
          ProgressStyle.BODY,
          good ? ProgressStyle.UP : ProgressStyle.HONEY,
          18,
          20,
          getWidth() - 36);
      g.dispose();
    }
  }
}
