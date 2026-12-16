package featurecat.lizzie.tsumego;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Sample problems from what the user picks: SGF problems (the stones set up at the start of each
 * game), whole folders of them, or text files with one board per line in the form {@link
 * ShapeMiner#parseSamples} reads. XIAO looked for SGF files when asked to load samples: problem
 * collections come as SGF, so they can be samples without being converted first.
 */
public final class SampleFiles {
  private SampleFiles() {}

  /** Files read from one folder at most. */
  static final int MAX_FILES = 20_000;

  /** Rows and columns of a sample, from the corner. */
  static final int QUARTER = 10;

  /**
   * The sample lines in {@code picked}: an SGF file gives one line per game whose setup is a corner
   * problem, a folder everything in it (sub-folders too), and any other file its lines as they are.
   */
  public static List<String> read(List<Path> picked) throws IOException {
    List<String> out = new ArrayList<>();
    for (Path p : picked) {
      if (Files.isDirectory(p)) {
        List<Path> files;
        try (Stream<Path> walk = Files.walk(p)) {
          files =
              walk.filter(Files::isRegularFile)
                  .filter(f -> isSgf(f) || f.toString().toLowerCase(Locale.ROOT).endsWith(".txt"))
                  .sorted()
                  .limit(MAX_FILES)
                  .collect(Collectors.toList());
        }
        for (Path f : files) {
          out.addAll(readFile(f));
        }
      } else {
        out.addAll(readFile(p));
      }
    }
    return out;
  }

  private static List<String> readFile(Path f) throws IOException {
    if (!isSgf(f)) {
      return Files.readAllLines(f, StandardCharsets.UTF_8);
    }
    return fromSgf(decode(Files.readAllBytes(f)));
  }

  /**
   * The text of an SGF file in its own encoding: the one its CA names, else UTF-8, else GB18030.
   * Read byte by byte, a Shift-JIS or GBK character ending in a backslash would escape the closing
   * bracket of a comment and hide the stones after it.
   */
  static String decode(byte[] bytes) {
    String ascii = new String(bytes, StandardCharsets.ISO_8859_1);
    Matcher ca = CHARSET.matcher(ascii);
    if (ca.find()) {
      try {
        return new String(bytes, Charset.forName(ca.group(1).trim()));
      } catch (IllegalArgumentException e) {
        // unknown name: guess below
      }
    }
    try {
      return StandardCharsets.UTF_8
          .newDecoder()
          .onMalformedInput(CodingErrorAction.REPORT)
          .onUnmappableCharacter(CodingErrorAction.REPORT)
          .decode(ByteBuffer.wrap(bytes))
          .toString();
    } catch (CharacterCodingException e) {
      return new String(bytes, Charset.forName("GB18030"));
    }
  }

  private static final Pattern CHARSET = Pattern.compile("CA\\s*\\[([^\\]]{1,40})\\]");

  private static boolean isSgf(Path f) {
    return f.toString().toLowerCase(Locale.ROOT).endsWith(".sgf");
  }

  /**
   * One sample line per game in {@code sgf} whose setup stones (AB and AW of its first node) lie
   * within {@link #QUARTER} lines of one corner, turned so that corner is at the top right as
   * problem lists draw it. Games without setup stones of both colours, on boards smaller than the
   * quarter, or whose stones reach beyond it are left out.
   */
  static List<String> fromSgf(String sgf) {
    List<String> out = new ArrayList<>();
    for (Root root : roots(sgf)) {
      String line = corner(root);
      if (line != null) {
        out.add(line);
      }
    }
    return out;
  }

  /** The setup of a game's first node. */
  private static final class Root {
    int size = 19;
    boolean entered;
    final List<int[]> black = new ArrayList<>();
    final List<int[]> white = new ArrayList<>();
  }

  /** The first node of every game tree at the top level of the collection. */
  private static List<Root> roots(String sgf) {
    List<Root> roots = new ArrayList<>();
    int depth = 0;
    Root current = null;
    boolean inFirstNode = false;
    int i = 0;
    int n = sgf.length();
    while (i < n) {
      char c = sgf.charAt(i);
      if (c == '[') {
        // A value: skip it, escapes included.
        i = valueEnd(sgf, i);
        continue;
      }
      if (c == '(') {
        depth++;
        if (depth == 1) {
          current = new Root();
          roots.add(current);
          inFirstNode = false;
        }
        i++;
      } else if (c == ')') {
        depth--;
        inFirstNode = false;
        i++;
      } else if (c == ';') {
        // The first node of a top-level tree is its setup; later nodes are moves.
        inFirstNode = depth == 1 && current != null && !current.entered;
        if (inFirstNode) {
          current.entered = true;
        }
        i++;
      } else if (Character.isUpperCase(c) && inFirstNode) {
        int start = i;
        while (i < n && Character.isUpperCase(sgf.charAt(i))) {
          i++;
        }
        String id = sgf.substring(start, i);
        while (i < n && Character.isWhitespace(sgf.charAt(i))) {
          i++;
        }
        while (i < n && sgf.charAt(i) == '[') {
          int end = valueEnd(sgf, i);
          String value = sgf.substring(i + 1, Math.max(i + 1, end - 1));
          property(current, id, value);
          i = end;
          while (i < n && Character.isWhitespace(sgf.charAt(i))) {
            i++;
          }
        }
      } else {
        i++;
      }
    }
    return roots;
  }

  /** The index just past the value that opens at {@code open}. */
  private static int valueEnd(String sgf, int open) {
    int i = open + 1;
    while (i < sgf.length()) {
      char c = sgf.charAt(i);
      if (c == '\\') {
        i += 2;
      } else if (c == ']') {
        return i + 1;
      } else {
        i++;
      }
    }
    return sgf.length();
  }

  private static void property(Root r, String id, String value) {
    switch (id) {
      case "SZ":
        try {
          r.size = Integer.parseInt(value.split(":")[0].trim());
        } catch (NumberFormatException e) {
          // keep 19
        }
        break;
      case "AB":
        points(value, r.black);
        break;
      case "AW":
        points(value, r.white);
        break;
      default:
        break;
    }
  }

  /** A point ({@code cd}) or a compressed rectangle of points ({@code aa:cc}). */
  private static void points(String value, List<int[]> out) {
    String v = value.trim();
    String[] ends = v.split(":");
    if (ends[0].length() != 2 || (ends.length == 2 && ends[1].length() != 2) || ends.length > 2) {
      return;
    }
    int x0 = ends[0].charAt(0) - 'a';
    int y0 = ends[0].charAt(1) - 'a';
    int x1 = ends.length == 2 ? ends[1].charAt(0) - 'a' : x0;
    int y1 = ends.length == 2 ? ends[1].charAt(1) - 'a' : y0;
    for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) {
      for (int y = Math.min(y0, y1); y <= Math.max(y0, y1); y++) {
        out.add(new int[] {x, y});
      }
    }
  }

  /** The setup as a sample line with its corner at the top right, or null. */
  private static String corner(Root r) {
    int n = r.size;
    if (n < QUARTER || r.black.isEmpty() || r.white.isEmpty()) {
      return null;
    }
    int minX = n;
    int maxX = -1;
    int minY = n;
    int maxY = -1;
    List<int[]> all = new ArrayList<>(r.black);
    all.addAll(r.white);
    for (int[] p : all) {
      if (p[0] < 0 || p[1] < 0 || p[0] >= n || p[1] >= n) {
        return null;
      }
      minX = Math.min(minX, p[0]);
      maxX = Math.max(maxX, p[0]);
      minY = Math.min(minY, p[1]);
      maxY = Math.max(maxY, p[1]);
    }
    boolean right = n - 1 - maxX <= minX;
    boolean top = minY <= n - 1 - maxY;
    char[][] grid = new char[QUARTER][QUARTER];
    for (char[] row : grid) {
      Arrays.fill(row, '.');
    }
    for (int colour = 0; colour < 2; colour++) {
      for (int[] p : colour == 0 ? r.black : r.white) {
        int x = right ? p[0] : n - 1 - p[0];
        int y = top ? p[1] : n - 1 - p[1];
        int gx = x - (n - QUARTER);
        if (gx < 0 || y >= QUARTER) {
          return null;
        }
        grid[y][gx] = colour == 0 ? 'X' : 'O';
      }
    }
    StringBuilder sb = new StringBuilder();
    for (int y = 0; y < QUARTER; y++) {
      if (y > 0) {
        sb.append('/');
      }
      sb.append(grid[y]);
    }
    return sb.toString();
  }
}
