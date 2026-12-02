package featurecat.lizzie.explorer;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Traditional to simplified Chinese characters, so a player's name written in traditional
 * characters (goratings.org writes Korean and Taiwanese names that way, for example 申眞諝) finds the
 * Fox account named in simplified ones (申真谞). Character by character, from OpenCC's table.
 */
public final class TraditionalChinese {
  private static final String TABLE = "/explorer/traditional-simplified.txt";

  private TraditionalChinese() {}

  /** {@code text} with each traditional character replaced by its simplified form. */
  public static String simplified(String text) {
    if (text == null || text.isEmpty()) return text;
    StringBuilder sb = new StringBuilder(text.length());
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      sb.append(Table.SIMPLIFIED.getOrDefault(c, c));
    }
    return sb.toString();
  }

  private static final class Table {
    static final Map<Character, Character> SIMPLIFIED = load();

    private static Map<Character, Character> load() {
      Map<Character, Character> map = new HashMap<>();
      try (InputStream in = TraditionalChinese.class.getResourceAsStream(TABLE)) {
        if (in == null) throw new IOException("missing " + TABLE);
        BufferedReader reader =
            new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        for (String line = reader.readLine(); line != null; line = reader.readLine()) {
          if (line.startsWith("#")) continue;
          for (int i = 0; i + 1 < line.length(); i += 2)
            map.put(line.charAt(i), line.charAt(i + 1));
        }
      } catch (IOException e) {
        throw new UncheckedIOException(e);
      }
      return map;
    }
  }
}
