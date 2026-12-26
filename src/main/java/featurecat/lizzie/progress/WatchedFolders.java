package featurecat.lizzie.progress;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The folders whose new kifus come into the library by themselves, such as the one another Go
 * program saves its games in, each with the time it was looked at last. Belongs to one thread.
 */
public final class WatchedFolders {
  private static final Logger LOG = LoggerFactory.getLogger(WatchedFolders.class);
  static final String FILE = "folders.json";

  /**
   * A folder.
   *
   * @param seen when it was looked at last, in milliseconds since 1970
   */
  public record Folder(Path path, long seen) {
    /** Whether it can be reached: a stick may be out, a folder may have moved. */
    public boolean there() {
      return Files.isDirectory(path);
    }

    public String name() {
      Path name = path.getFileName();
      return name == null ? path.toString() : name.toString();
    }
  }

  private final Path file;
  private final List<Folder> folders = new ArrayList<>();

  private WatchedFolders(Path file) {
    this.file = file;
  }

  /** The folders kept in {@code folder}. */
  public static WatchedFolders open(Path folder) {
    WatchedFolders all = new WatchedFolders(folder.resolve(FILE));
    if (!Files.isRegularFile(all.file)) return all;
    try {
      JSONArray a =
          new JSONObject(Files.readString(all.file, StandardCharsets.UTF_8))
              .getJSONArray("folders");
      for (int i = 0; i < a.length(); i++) {
        JSONObject f = a.getJSONObject(i);
        all.folders.add(new Folder(Path.of(f.getString("path")), f.optLong("seen")));
      }
    } catch (IOException | JSONException | InvalidPathException e) {
      LOG.warn("Could not read {}", all.file, e);
    }
    return all;
  }

  public List<Folder> all() {
    return List.copyOf(folders);
  }

  /** Looks into a folder from now on, or notes that it was looked at. */
  public void looked(Path path, long at) {
    Path plain = path.toAbsolutePath().normalize();
    Folder now = new Folder(plain, at);
    int i = 0;
    while (i < folders.size() && !folders.get(i).path().equals(plain)) i++;
    if (i < folders.size()) folders.set(i, now);
    else folders.add(now);
    save();
  }

  public void forget(Path path) {
    if (folders.removeIf(f -> f.path().equals(path.toAbsolutePath().normalize()))) save();
  }

  private void save() {
    JSONArray a = new JSONArray();
    for (Folder f : folders) {
      a.put(new JSONObject().put("path", f.path().toString()).put("seen", f.seen()));
    }
    try {
      Files.createDirectories(file.getParent());
      Path tmp = file.resolveSibling(FILE + ".tmp");
      Files.writeString(
          tmp, new JSONObject().put("folders", a).toString(2), StandardCharsets.UTF_8);
      Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
    } catch (IOException e) {
      LOG.warn("Could not save {}", file, e);
    }
  }
}
