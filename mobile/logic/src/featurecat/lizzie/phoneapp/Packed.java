package featurecat.lizzie.phoneapp;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.NavigableMap;
import org.teavm.jso.JSBody;

/** The files the desktop's classes read from their own jar: the page brings them. */
public final class Packed {
  private Packed() {}

  /** The file, or null; for a font or a picture its name, as the page has them itself. */
  public static InputStream open(String path) {
    boolean named = path.startsWith("/fonts/") || path.startsWith("/assets/");
    String text = named ? path : text(path);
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

  /** {@code LocalDate.ofInstant}, which TeaVM's library has not. */
  public static LocalDate day(Instant at, ZoneId zone) {
    return at.atZone(zone).toLocalDate();
  }

  /** {@code Collections.unmodifiableNavigableMap}: here nobody changes it either. */
  public static <K, V> NavigableMap<K, V> fixed(NavigableMap<K, V> map) {
    return map;
  }

  @JSBody(
      params = "path",
      script = "var t = (globalThis.lizzieFiles || {})[path]; return t === undefined ? null : t;")
  private static native String text(String path);
}
