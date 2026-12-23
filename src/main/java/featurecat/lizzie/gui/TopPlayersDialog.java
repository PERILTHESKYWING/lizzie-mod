package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.GoRatings;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dialog;
import java.awt.FlowLayout;
import java.awt.Window;
import java.io.IOException;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.function.Function;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.UIManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * "Top players…" in the Fox accounts form: goratings.org's world ranking, loaded live, to tick
 * players from by clicking or swiping. The ticked players' names are added to the accounts; the
 * import then finds each one's professional Fox account (see {@code FoxPlayerLookup}).
 */
final class TopPlayersDialog {
  private static final Logger LOG = LoggerFactory.getLogger(TopPlayersDialog.class);

  /** Where the ranking comes from. */
  interface Source {
    /** The ranked players, best first. Blocking. */
    List<GoRatings.Player> load() throws IOException;
  }

  static final int DEFAULT_TOP = 30;

  private final Function<String, String> text;
  private final Source source;
  private final JPanel content = new JPanel(new BorderLayout(0, 6));
  private final JPanel center = new JPanel(new BorderLayout());
  private final JButton tickTop;
  private final JSpinner top = new JSpinner(new SpinnerNumberModel(DEFAULT_TOP, 1, 1000, 10));
  private final JButton clear;
  private SwipeTickList<GoRatings.Player> rows;

  /**
   * @param text looks up {@code OpeningExplorer.*} strings by their short key
   */
  TopPlayersDialog(Function<String, String> text, Source source) {
    this.text = text;
    this.source = source;
    JLabel hint = new JLabel("<html><div style='width:380px'>" + text.apply("topPlayersHint"));
    Color grey = UIManager.getColor("Label.disabledForeground");
    if (grey != null) hint.setForeground(grey);
    tickTop = new JFontButton(text.apply("topPlayersTickTop"));
    tickTop.addActionListener(e -> tickTop((Integer) top.getValue()));
    clear = new JFontButton(text.apply("topPlayersClear"));
    clear.addActionListener(e -> tickTop(0));
    JPanel tools = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
    tools.add(tickTop);
    tools.add(top);
    tools.add(clear);
    content.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
    content.add(hint, BorderLayout.NORTH);
    content.add(center, BorderLayout.CENTER);
    content.add(tools, BorderLayout.SOUTH);
    message(text.apply("topPlayersLoading"));
  }

  /**
   * Shows the ranking (loading it in the background) until OK or Cancel.
   *
   * @return the account names of the ticked players, best first; empty when cancelled
   */
  List<String> show(Component parent) {
    Window owner = parent == null ? null : SwingUtilities.getWindowAncestor(parent);
    JDialog dialog =
        new JDialog(owner, text.apply("topPlayersTitle"), Dialog.ModalityType.APPLICATION_MODAL);
    boolean[] ok = {false};
    JButton okButton = new JFontButton(UIManager.getString("OptionPane.okButtonText"));
    okButton.addActionListener(
        e -> {
          ok[0] = true;
          dialog.dispose();
        });
    JButton cancel = new JFontButton(UIManager.getString("OptionPane.cancelButtonText"));
    cancel.addActionListener(e -> dialog.dispose());
    JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
    buttons.add(okButton);
    buttons.add(cancel);
    JPanel root = new JPanel(new BorderLayout());
    root.add(content, BorderLayout.CENTER);
    root.add(buttons, BorderLayout.SOUTH);
    root.setBorder(BorderFactory.createEmptyBorder(0, 0, 8, 8));
    dialog.setContentPane(root);
    dialog.getRootPane().setDefaultButton(okButton);
    dialog.setSize(520, 600);
    dialog.setLocationRelativeTo(parent);
    load();
    dialog.setVisible(true);
    return ok[0] ? chosen() : List.of();
  }

  private void load() {
    new SwingWorker<List<GoRatings.Player>, Void>() {
      @Override
      protected List<GoRatings.Player> doInBackground() throws IOException {
        return source.load();
      }

      @Override
      protected void done() {
        try {
          loaded(get());
        } catch (ExecutionException e) {
          Throwable cause = e.getCause() == null ? e : e.getCause();
          LOG.warn("Could not load the goratings.org ranking", cause);
          failed(cause.getMessage() == null ? cause.toString() : cause.getMessage());
        } catch (InterruptedException e) {
          Thread.currentThread().interrupt();
        }
      }
    }.execute();
  }

  /** Shows the ranking, with the top {@link #DEFAULT_TOP} ticked. */
  void loaded(List<GoRatings.Player> players) {
    rows = new SwipeTickList<>(players, p -> false, TopPlayersDialog::label, () -> {});
    JList<GoRatings.Player> list = rows.component();
    list.setVisibleRowCount(16);
    center.removeAll();
    center.add(new JScrollPane(list), BorderLayout.CENTER);
    tickTop((Integer) top.getValue());
    center.revalidate();
    center.repaint();
  }

  void failed(String reason) {
    message(MessageFormat.format(text.apply("topPlayersFailed"), reason));
  }

  void tickTop(int n) {
    if (rows != null) rows.tickFirst(n);
  }

  /** The ticked players' names as Fox account names, best first. */
  List<String> chosen() {
    List<String> names = new ArrayList<>();
    if (rows == null) return names;
    for (GoRatings.Player p : rows.ticked()) {
      String name = p.accountName();
      if (!name.isEmpty() && !names.contains(name)) names.add(name);
    }
    return names;
  }

  JComponent content() {
    return content;
  }

  SwipeTickList<GoRatings.Player> rows() {
    return rows;
  }

  static String label(GoRatings.Player p) {
    return String.format(
        Locale.ROOT,
        "%d.  %s   %s   %s   %d",
        p.rank(),
        p.name(),
        p.englishName(),
        p.country().toUpperCase(Locale.ROOT),
        p.elo());
  }

  private void message(String message) {
    JLabel label = new JLabel("<html><div style='width:380px'>" + message, SwingConstants.CENTER);
    center.removeAll();
    center.add(label, BorderLayout.CENTER);
    center.revalidate();
    center.repaint();
  }
}
