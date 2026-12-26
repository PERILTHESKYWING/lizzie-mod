package featurecat.lizzie.gui;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.dnd.DropTargetAdapter;
import java.awt.dnd.DropTargetDragEvent;
import java.awt.dnd.DropTargetDropEvent;
import java.awt.dnd.DropTargetEvent;
import java.awt.geom.Ellipse2D;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.TooManyListenersException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import javax.swing.TransferHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Lets kifus be dropped anywhere on a window. While they are held over it, the window steps back
 * behind a corner of a board with a stone in the hand.
 */
final class ProgressDrop extends JComponent {
  private static final Logger LOG = LoggerFactory.getLogger(ProgressDrop.class);
  private static final int BOARD = 260;

  /** How every SGF begins. */
  private static final Pattern START = Pattern.compile("\\(\\s*;");

  /** What is brought: files and folders, or the text of a game. */
  interface Hands {
    void files(List<Path> files);

    void text(String record);
  }

  private final ProgressTexts texts;
  private final Hands hands;
  private Point held;

  ProgressDrop(ProgressTexts texts, Hands hands) {
    this.texts = texts;
    this.hands = hands;
    setVisible(false);
  }

  /** The mouse goes through to what is under it. */
  @Override
  public boolean contains(int x, int y) {
    return false;
  }

  /** Takes what is dropped on {@code window}; this component has to lie over it. */
  void on(JComponent window) {
    window.setTransferHandler(
        new TransferHandler() {
          @Override
          public boolean canImport(TransferSupport support) {
            return takes(support.getDataFlavors());
          }

          @Override
          public boolean importData(TransferSupport support) {
            hold(null);
            return canImport(support) && take(support.getTransferable());
          }
        });
    if (window.getDropTarget() == null) return; // no screen
    try {
      window
          .getDropTarget()
          .addDropTargetListener(
              new DropTargetAdapter() {
                @Override
                public void dragOver(DropTargetDragEvent e) {
                  boolean ours = takes(e.getCurrentDataFlavors());
                  hold(
                      ours
                          ? SwingUtilities.convertPoint(
                              e.getDropTargetContext().getComponent(),
                              e.getLocation(),
                              ProgressDrop.this)
                          : null);
                }

                @Override
                public void dragExit(DropTargetEvent e) {
                  hold(null);
                }

                @Override
                public void drop(DropTargetDropEvent e) {
                  hold(null);
                }
              });
    } catch (TooManyListenersException e) {
      LOG.warn("Dropping files shows no board", e);
    }
  }

  static boolean takes(DataFlavor[] flavors) {
    for (DataFlavor f : flavors) {
      if (f.equals(DataFlavor.javaFileListFlavor) || f.equals(DataFlavor.stringFlavor)) return true;
    }
    return false;
  }

  /** Hands over files, or a text that is a game; false when it is neither. */
  boolean take(Transferable what) {
    try {
      if (what.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
        List<Path> files =
            ((List<?>) what.getTransferData(DataFlavor.javaFileListFlavor))
                .stream().map(f -> ((File) f).toPath()).toList();
        if (files.isEmpty()) return false;
        hands.files(files);
        return true;
      }
      if (!what.isDataFlavorSupported(DataFlavor.stringFlavor)) return false;
      String text = game((String) what.getTransferData(DataFlavor.stringFlavor));
      if (text.isEmpty()) return false;
      hands.text(text);
      return true;
    } catch (IOException | UnsupportedFlavorException e) {
      LOG.info("Could not take what was dropped or pasted: {}", e.toString());
      return false;
    }
  }

  /** The game in a text, "" when there is none. */
  static String game(String text) {
    if (text == null) return "";
    Matcher start = START.matcher(text);
    int to = text.lastIndexOf(')');
    return start.find() && to > start.start() ? text.substring(start.start(), to + 1) : "";
  }

  /** Files are held at a point over the window, or not any more. */
  void hold(Point at) {
    if (Objects.equals(at, held)) return;
    held = at;
    setVisible(at != null);
    repaint();
  }

  boolean holds() {
    return held != null;
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    if (held == null) return;
    Graphics2D g = (Graphics2D) graphics.create();
    StudyUi.smooth(g);
    g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.9f));
    g.setColor(ProgressStyle.GROUND);
    g.fillRect(0, 0, getWidth(), getHeight());
    g.setComposite(AlphaComposite.SrcOver);
    double x = (getWidth() - BOARD) / 2.0;
    double y = (getHeight() - BOARD - 90) / 2.0;
    ProgressCorner.paint(g, x, y, BOARD, 0, 1);
    ProgressStyle.centred(
        g,
        texts.get("games.letGo"),
        true,
        34,
        ProgressStyle.TEXT,
        getWidth() / 2.0,
        y + BOARD + 66);
    double r = ProgressCorner.cell(BOARD) * 0.62;
    g.setColor(new Color(0x3A, 0x2C, 0x12, 50));
    g.fill(new Ellipse2D.Double(held.x - r + 7, held.y - r + 12, 2 * r, 2 * r));
    ProgressStyle.stone(g, held.x, held.y, r, true);
    g.dispose();
  }
}
