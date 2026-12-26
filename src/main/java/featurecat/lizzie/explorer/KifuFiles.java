package featurecat.lizzie.explorer;

import java.io.IOException;
import java.nio.file.FileVisitOption;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The kifu files behind what the user picked: files as they are, folders searched through their
 * subfolders (hidden ones left out) for SGF files and ZIP archives. Large collections come as
 * folders of folders, and a file chooser that only takes files left all but the top folder out.
 */
public final class KifuFiles {
  /** How deep folders are searched; deeper ones are almost always links going round in circles. */
  static final int MAX_DEPTH = 24;

  private KifuFiles() {}

  /**
   * @return the picked files, then each folder's kifu files in name order, each file once
   */
  public static List<Path> expand(List<Path> picked) {
    return new ArrayList<>(named(picked).keySet());
  }

  /**
   * The picked files like {@link #expand}, each with its name and the folders it was found in, from
   * the picked one on: "2025/03/Bob.sgf". What lies further up says nothing about the games.
   */
  static Map<Path, String> named(List<Path> picked) {
    Map<Path, String> files = new LinkedHashMap<>();
    for (Path p : picked) {
      if (!Files.isDirectory(p)) {
        files.putIfAbsent(p, name(p));
        continue;
      }
      for (Path file : inFolder(p)) {
        String inside = p.relativize(file).toString().replace('\\', '/');
        files.putIfAbsent(file, name(p) + "/" + inside);
      }
    }
    return files;
  }

  private static String name(Path p) {
    Path name = p.getFileName();
    return name == null ? "" : name.toString();
  }

  /**
   * The kifu files of a folder that came into it since {@code millis}: written or, copied from
   * elsewhere with their old time, created after it.
   */
  public static List<Path> since(Path folder, long millis) {
    List<Path> fresh = new ArrayList<>();
    for (Path file : inFolder(folder)) {
      try {
        BasicFileAttributes a = Files.readAttributes(file, BasicFileAttributes.class);
        if (Math.max(a.lastModifiedTime().toMillis(), a.creationTime().toMillis()) >= millis) {
          fresh.add(file);
        }
      } catch (IOException e) {
        // it is gone again
      }
    }
    return fresh;
  }

  /** True for the files an import reads: SGF files and ZIP archives. */
  public static boolean isKifu(Path file) {
    String name = file.getFileName() == null ? "" : file.getFileName().toString();
    String lower = name.toLowerCase(Locale.ROOT);
    return (lower.endsWith(".sgf") || lower.endsWith(".zip")) && !name.startsWith(".");
  }

  private static List<Path> inFolder(Path folder) {
    List<Path> found = new ArrayList<>();
    try {
      Files.walkFileTree(
          folder,
          EnumSet.noneOf(FileVisitOption.class),
          MAX_DEPTH,
          new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
              // hidden folders (.git, .Trash, macOS metadata) hold no one's games
              Path name = dir.getFileName();
              boolean hidden =
                  !dir.equals(folder) && name != null && name.toString().startsWith(".");
              return hidden ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
              if (attrs.isRegularFile() && isKifu(file)) found.add(file);
              return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFileFailed(Path file, IOException e) {
              return FileVisitResult.CONTINUE; // an unreadable folder skips only itself
            }
          });
    } catch (IOException e) {
      // walkFileTree reports per-file failures above; nothing else is thrown for a readable root
    }
    found.sort(null);
    return found;
  }
}
