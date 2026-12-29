package featurecat.lizzie.explorer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashSet;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Opening Explorer preferences, kept in the explorer's own folder ({@code explorer-settings.json})
 * so the application's config file format is untouched. Unknown or damaged files fall back to the
 * defaults.
 */
public final class OpeningExplorerSettings {
  private static final Logger LOGGER = LoggerFactory.getLogger(OpeningExplorerSettings.class);
  static final String FILE = "explorer-settings.json";

  public boolean visible;
  public boolean includeVariations;
  public boolean indexVariations;
  public boolean showOnBoard = true;
  public boolean showRawCounts;
  public Set<Integer> collections = new LinkedHashSet<>();
  public String player = "";
  public String rank = "";
  public String event = "";
  public int minYear;
  public int maxYear;
  public String lastFolder = "";

  /** Colours as #RRGGBB: board markers and bars, the selected move, the top bar. */
  public String markColor = DEFAULT_MARK;

  public String selectedColor = DEFAULT_SELECTED;
  public String barColor = DEFAULT_BAR;
  public String lastFoxAccounts = "";

  /** Fox import choices, as last used: games per account, dates (yyyy-mm-dd or ""), options. */
  public int foxGamesPerAccount = DEFAULT_FOX_GAMES;

  public String foxFrom = "";
  public String foxTo = "";
  public boolean foxFirstMovesOnly = true;
  public boolean foxCollectionPerYear;

  /** Fox import: also download the account Fox links to each player. */
  public boolean foxLinkedAccounts = true;

  /** Online nicknames, one player per line (see {@link FoxNicknames}). */
  public String foxNicknames = "";

  public static final int DEFAULT_FOX_GAMES = 200;

  public static final String DEFAULT_MARK = "#3478DC";
  public static final String DEFAULT_SELECTED = "#EB781E";
  public static final String DEFAULT_BAR = "#2F6FD6";

  /** Parses #RRGGBB, falling back to {@code fallback} for anything else. */
  public static java.awt.Color color(String hex, String fallback) {
    String v = hex == null ? "" : hex.trim();
    if (!v.matches("#[0-9A-Fa-f]{6}")) v = fallback;
    return new java.awt.Color(Integer.parseInt(v.substring(1), 16));
  }

  public static String hex(java.awt.Color c) {
    return String.format("#%02X%02X%02X", c.getRed(), c.getGreen(), c.getBlue());
  }

  public OpeningFilter filter() {
    return new OpeningFilter(collections, player, rank, event, minYear, maxYear);
  }

  public static OpeningExplorerSettings load(Path dir) {
    OpeningExplorerSettings s = new OpeningExplorerSettings();
    Path file = dir.resolve(FILE);
    if (!Files.exists(file)) return s;
    try {
      JSONObject o = new JSONObject(Files.readString(file, StandardCharsets.UTF_8));
      s.visible = o.optBoolean("visible", false);
      s.includeVariations = o.optBoolean("includeVariations", false);
      s.indexVariations = o.optBoolean("indexVariations", false);
      s.showOnBoard = o.optBoolean("showOnBoard", true);
      s.showRawCounts = o.optBoolean("showRawCounts", false);
      JSONArray a = o.optJSONArray("collections");
      if (a != null) for (int i = 0; i < a.length(); i++) s.collections.add(a.optInt(i));
      s.player = o.optString("player", "");
      s.rank = o.optString("rank", "");
      s.event = o.optString("event", "");
      s.minYear = o.optInt("minYear", 0);
      s.maxYear = o.optInt("maxYear", 0);
      s.lastFolder = o.optString("lastFolder", "");
      s.markColor = o.optString("markColor", DEFAULT_MARK);
      s.selectedColor = o.optString("selectedColor", DEFAULT_SELECTED);
      s.barColor = o.optString("barColor", DEFAULT_BAR);
      s.lastFoxAccounts = o.optString("lastFoxAccounts", "");
      s.foxGamesPerAccount = o.optInt("foxGamesPerAccount", DEFAULT_FOX_GAMES);
      s.foxFrom = o.optString("foxFrom", "");
      s.foxTo = o.optString("foxTo", "");
      s.foxFirstMovesOnly = o.optBoolean("foxFirstMovesOnly", true);
      s.foxCollectionPerYear = o.optBoolean("foxCollectionPerYear", false);
      s.foxLinkedAccounts = o.optBoolean("foxLinkedAccounts", true);
      s.foxNicknames = o.optString("foxNicknames", "");
    } catch (IOException | RuntimeException e) {
      LOGGER.warn("Ignoring unreadable opening explorer settings {}", file, e);
      keepAside(file);
      return new OpeningExplorerSettings();
    }
    return s;
  }

  /** The next save writes over the file, and the list of nicknames in it was typed by hand. */
  private static void keepAside(Path file) {
    try {
      Files.copy(
          file, file.resolveSibling(FILE + ".unreadable"), StandardCopyOption.REPLACE_EXISTING);
    } catch (IOException e) {
      LOGGER.warn("Could not keep a copy of {}", file, e);
    }
  }

  public void save(Path dir) {
    JSONObject o = new JSONObject();
    o.put("visible", visible);
    o.put("includeVariations", includeVariations);
    o.put("indexVariations", indexVariations);
    o.put("showOnBoard", showOnBoard);
    o.put("showRawCounts", showRawCounts);
    o.put("collections", new JSONArray(collections));
    o.put("player", player);
    o.put("rank", rank);
    o.put("event", event);
    o.put("minYear", minYear);
    o.put("maxYear", maxYear);
    o.put("lastFolder", lastFolder);
    o.put("markColor", markColor);
    o.put("selectedColor", selectedColor);
    o.put("barColor", barColor);
    o.put("lastFoxAccounts", lastFoxAccounts);
    o.put("foxGamesPerAccount", foxGamesPerAccount);
    o.put("foxFrom", foxFrom);
    o.put("foxTo", foxTo);
    o.put("foxFirstMovesOnly", foxFirstMovesOnly);
    o.put("foxCollectionPerYear", foxCollectionPerYear);
    o.put("foxLinkedAccounts", foxLinkedAccounts);
    o.put("foxNicknames", foxNicknames);
    try {
      Files.createDirectories(dir);
      Path tmp = dir.resolve(FILE + ".tmp");
      Files.writeString(tmp, o.toString(2), StandardCharsets.UTF_8);
      OpeningDatabase.sync(tmp);
      Files.move(tmp, dir.resolve(FILE), StandardCopyOption.REPLACE_EXISTING);
    } catch (IOException e) {
      LOGGER.warn("Could not save opening explorer settings", e);
    }
  }
}
