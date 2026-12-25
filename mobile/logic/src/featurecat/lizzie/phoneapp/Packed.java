package featurecat.lizzie.phoneapp;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.teavm.jso.JSBody;

/** The files the desktop's classes read from their own jar: the page brings them. */
public final class Packed {
  private Packed() {}

  /** The file, or null; for a font its name, as the page has the letters. */
  public static InputStream open(String path) {
    String text = path.startsWith("/fonts/") ? path : text(path);
    return text == null ? null : new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
  }

  /** {@code Files.readString}, which TeaVM's library cannot do. */
  public static String read(Path file) throws IOException {
    return new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
  }

  public static String read(Path file, Charset letters) throws IOException {
    return read(file);
  }

  /** {@code Files.createDirectories}, which in TeaVM's library fails where there is one. */
  public static Path folders(Path folder) throws IOException {
    File place = folder.toFile();
    if (!place.isDirectory() && !place.mkdirs()) throw new IOException(folder.toString());
    return folder;
  }

  @JSBody(
      params = "path",
      script = "var t = (globalThis.lizzieFiles || {})[path]; return t === undefined ? null : t;")
  private static native String text(String path);
}
