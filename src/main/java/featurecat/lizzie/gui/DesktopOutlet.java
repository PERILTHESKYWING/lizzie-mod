package featurecat.lizzie.gui;

import java.awt.Component;
import java.awt.FileDialog;
import java.awt.Frame;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;
import javax.swing.SwingUtilities;

/** The system's clipboard and its own save dialog. */
final class DesktopOutlet implements HighlightsTool.Outlet {
  private final Supplier<Component> over;

  /**
   * @param over a part of the window the dialog belongs to
   */
  DesktopOutlet(Supplier<Component> over) {
    this.over = over;
  }

  @Override
  public void copy(Path file) {
    Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new FileCopy(file), null);
  }

  @Override
  public Optional<Path> saveAs(String name) {
    Frame window = (Frame) SwingUtilities.getAncestorOfClass(Frame.class, over.get());
    FileDialog dialog = new FileDialog(window, StudyTexts.get("Study.reel.save"), FileDialog.SAVE);
    dialog.setFile(name);
    dialog.setVisible(true);
    String chosen = dialog.getFile();
    String folder = dialog.getDirectory();
    dialog.dispose();
    if (chosen == null) return Optional.empty();
    if (!chosen.toLowerCase(Locale.ROOT).endsWith(".gif")) chosen += ".gif";
    return Optional.of(folder == null ? Path.of(chosen) : Path.of(folder, chosen));
  }

  /** A file on the clipboard, as a file manager puts it there. */
  record FileCopy(Path file) implements Transferable {
    @Override
    public DataFlavor[] getTransferDataFlavors() {
      return new DataFlavor[] {DataFlavor.javaFileListFlavor};
    }

    @Override
    public boolean isDataFlavorSupported(DataFlavor flavor) {
      return DataFlavor.javaFileListFlavor.equals(flavor);
    }

    @Override
    public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException {
      if (!isDataFlavorSupported(flavor)) throw new UnsupportedFlavorException(flavor);
      return List.of(file.toFile());
    }
  }
}
