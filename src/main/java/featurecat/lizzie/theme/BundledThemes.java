package featurecat.lizzie.theme;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.json.JSONArray;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Copies the themes that ship inside the jar (Hon-kaya, Bamboo, Shin-kaya) into the theme folder,
 * so they appear in Settings → Theme. A theme is (re)written only when its folder is missing or was
 * written by an older bundle; a folder the user made with the same name is left alone.
 */
public final class BundledThemes {
  private static final Logger LOGGER = LoggerFactory.getLogger(BundledThemes.class);
  static final String INDEX = "/themes/bundled.json";
  static final String MARKER = ".bundled-version";

  /** Marker content while files are being copied: the next start finishes an interrupted copy. */
  static final String INCOMPLETE = "incomplete";

  private BundledThemes() {}

  /** Installs into {@code themeRoot}; returns the names written. Never throws. */
  public static List<String> install(Path themeRoot) {
    try (InputStream in = BundledThemes.class.getResourceAsStream(INDEX)) {
      if (in == null) return new ArrayList<>();
      return install(
          themeRoot, new JSONObject(new String(in.readAllBytes(), StandardCharsets.UTF_8)));
    } catch (IOException | RuntimeException e) {
      LOGGER.warn("Could not install the bundled themes into {}", themeRoot, e);
      return new ArrayList<>();
    }
  }

  /** Installs the themes listed in {@code index} (the content of bundled.json). */
  static List<String> install(Path themeRoot, JSONObject index) {
    List<String> written = new ArrayList<>();
    String version = String.valueOf(index.optInt("version", 1));
    JSONObject themes = index.getJSONObject("themes");
    for (String name : themes.keySet()) {
      try {
        if (installTheme(themeRoot.resolve(name), name, themes.getJSONArray(name), version)) {
          written.add(name);
        }
      } catch (IOException | RuntimeException e) {
        LOGGER.warn("Could not install the bundled theme {} into {}", name, themeRoot, e);
      }
    }
    return written;
  }

  private static boolean installTheme(Path dir, String name, JSONArray files, String version)
      throws IOException {
    Path marker = dir.resolve(MARKER);
    if (Files.isDirectory(dir)) {
      if (!Files.isRegularFile(marker)) {
        if (!isEmptyDirectory(dir)) return false; // the user's own theme of that name
      } else if (version.equals(Files.readString(marker, StandardCharsets.UTF_8).trim())) {
        return false;
      }
    }
    Files.createDirectories(dir);
    // Claim the folder before copying, so a copy cut short (crash, full disk, locked file) is
    // finished at the next start instead of leaving a broken theme that looks like the user's.
    Files.writeString(marker, INCOMPLETE, StandardCharsets.UTF_8);
    for (int i = 0; i < files.length(); i++) {
      String file = files.getString(i);
      try (InputStream in =
          BundledThemes.class.getResourceAsStream("/themes/" + name + "/" + file)) {
        if (in == null) throw new IOException("missing bundled file " + name + "/" + file);
        if (file.equals(ThemePack.THEME_FILE) && writeWithSettings(dir.resolve(file), in)) continue;
        Files.copy(in, dir.resolve(file), StandardCopyOption.REPLACE_EXISTING);
      }
    }
    Files.writeString(marker, version, StandardCharsets.UTF_8);
    return true;
  }

  /**
   * Everything on the Settings window's theme page (fonts, colours, comment size) is saved into the
   * theme's own file. A newer bundle must not take that back: what the window saved stays, only
   * what it does not know (stone variants, light) comes new. False when it never saved this theme.
   */
  private static boolean writeWithSettings(Path file, InputStream bundled) throws IOException {
    if (!Files.isRegularFile(file)) return false;
    JSONObject saved;
    try {
      saved = new JSONObject(Files.readString(file, StandardCharsets.UTF_8));
    } catch (IOException | RuntimeException unreadable) {
      return false;
    }
    if (!saved.has("coordinate-size")) return false; // only the window writes it
    JSONObject merged = new JSONObject(new String(bundled.readAllBytes(), StandardCharsets.UTF_8));
    for (String key : saved.keySet()) {
      if (ThemePack.KNOWN_KEYS.contains(key)) merged.put(key, saved.get(key));
    }
    Files.writeString(file, merged.toString(2), StandardCharsets.UTF_8);
    return true;
  }

  private static boolean isEmptyDirectory(Path dir) throws IOException {
    try (Stream<Path> entries = Files.list(dir)) {
      return entries.findAny().isEmpty();
    }
  }
}
