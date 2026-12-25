package featurecat.lizzie.gui;

import java.awt.Component;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.function.Supplier;
import org.teavm.jso.JSBody;
import org.teavm.jso.JSByRef;

/** The phone's stand-in for the clipboard and the save dialog: the page's share sheet. */
final class DesktopOutlet implements HighlightsTool.Outlet {
  DesktopOutlet(Supplier<Component> over) {}

  @Override
  public void copy(Path file) {
    try {
      share(file.getFileName().toString(), Files.readAllBytes(file));
      Files.delete(file);
    } catch (IOException e) {
      featurecat.lizzie.util.Utils.showMsg(e.getMessage());
    }
  }

  @JSBody(
      params = {"name", "bytes"},
      script = "window.lizzieShare(name, bytes);")
  private static native void share(String name, @JSByRef byte[] bytes);

  @Override
  public boolean saves() {
    return false;
  }

  @Override
  public Optional<Path> saveAs(String name) {
    return Optional.empty();
  }
}
