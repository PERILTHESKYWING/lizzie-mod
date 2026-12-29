package featurecat.lizzie.explorer;

import org.json.JSONObject;

/**
 * SGF game information kept for every indexed game. Missing values are empty strings; numeric
 * values that are absent are {@code NaN} (komi) or 0 (handicap, year).
 */
public record GameMetadata(
    String blackPlayer,
    String whitePlayer,
    String blackRank,
    String whiteRank,
    String date,
    String event,
    String round,
    String place,
    String result,
    int width,
    int height,
    String rules,
    double komi,
    int handicap,
    String source) {

  public GameMetadata {
    blackPlayer = clean(blackPlayer);
    whitePlayer = clean(whitePlayer);
    blackRank = clean(blackRank);
    whiteRank = clean(whiteRank);
    date = clean(date);
    event = clean(event);
    round = clean(round);
    place = clean(place);
    result = clean(result);
    rules = clean(rules);
    source = clean(source);
  }

  /** What the root node of a record says about its game. */
  public static GameMetadata of(SgfReader.Node root, String source) {
    int[] size = SgfGameIndexer.parseSize(root.first("SZ"));
    return new GameMetadata(
        root.first("PB"),
        root.first("PW"),
        root.first("BR"),
        root.first("WR"),
        root.first("DT"),
        SgfGameIndexer.firstNonBlank(root.first("EV"), root.first("GN")),
        root.first("RO"),
        root.first("PC"),
        root.first("RE"),
        size[0],
        size[1],
        root.first("RU"),
        SgfGameIndexer.parseDouble(root.first("KM")),
        SgfGameIndexer.parseInt(root.first("HA")),
        source);
  }

  public GameMetadata withDate(String day) {
    return new GameMetadata(
        blackPlayer,
        whitePlayer,
        blackRank,
        whiteRank,
        day,
        event,
        round,
        place,
        result,
        width,
        height,
        rules,
        komi,
        handicap,
        source);
  }

  public GameMetadata withPlayers(String black, String white, String outcome) {
    return new GameMetadata(
        black, white, blackRank, whiteRank, date, event, round, place, outcome, width, height,
        rules, komi, handicap, source);
  }

  GameMetadata withSource(String from) {
    return new GameMetadata(
        blackPlayer,
        whitePlayer,
        blackRank,
        whiteRank,
        date,
        event,
        round,
        place,
        result,
        width,
        height,
        rules,
        komi,
        handicap,
        from);
  }

  /** The same with what only another record of the game says. */
  GameMetadata filledFrom(GameMetadata other) {
    return new GameMetadata(
        name(blackPlayer, other.blackPlayer, whitePlayer),
        name(whitePlayer, other.whitePlayer, blackPlayer),
        or(blackRank, other.blackRank),
        or(whiteRank, other.whiteRank),
        or(date, other.date),
        or(event, other.event),
        or(round, other.round),
        or(place, other.place),
        or(result, other.result),
        width,
        height,
        or(rules, other.rules),
        Double.isNaN(komi) ? other.komi : komi,
        handicap == 0 ? other.handicap : handicap,
        source);
  }

  /** Nobody plays both sides: when the records disagree on them, a side stays without a name. */
  private static String name(String own, String other, String opponent) {
    return own.isEmpty() && !other.equalsIgnoreCase(opponent) ? other : own;
  }

  private static String or(String own, String other) {
    return own.isEmpty() ? other : own;
  }

  private static String clean(String s) {
    if (s == null) return "";
    String t = s.trim().replace('\n', ' ').replace('\r', ' ');
    return t.length() > 200 ? t.substring(0, 200) : t;
  }

  /** The first plausible four-digit year in DT, or 0. */
  public int year() {
    for (int i = 0; i + 4 <= date.length(); i++) {
      boolean digits = true;
      for (int j = i; j < i + 4; j++) digits &= Character.isDigit(date.charAt(j));
      if (digits && (i + 4 == date.length() || !Character.isDigit(date.charAt(i + 4)))) {
        int y = Integer.parseInt(date.substring(i, i + 4));
        if (y >= 1000 && y <= 2999) return y;
      }
      while (i < date.length() && Character.isDigit(date.charAt(i))) i++;
    }
    return 0;
  }

  public JSONObject toJson() {
    JSONObject o = new JSONObject();
    o.put("pb", blackPlayer);
    o.put("pw", whitePlayer);
    o.put("br", blackRank);
    o.put("wr", whiteRank);
    o.put("dt", date);
    o.put("ev", event);
    o.put("ro", round);
    o.put("pc", place);
    o.put("re", result);
    o.put("w", width);
    o.put("h", height);
    o.put("ru", rules);
    if (!Double.isNaN(komi)) o.put("km", komi);
    o.put("ha", handicap);
    o.put("src", source);
    return o;
  }

  public static GameMetadata fromJson(JSONObject o) {
    return new GameMetadata(
        o.optString("pb"),
        o.optString("pw"),
        o.optString("br"),
        o.optString("wr"),
        o.optString("dt"),
        o.optString("ev"),
        o.optString("ro"),
        o.optString("pc"),
        o.optString("re"),
        o.optInt("w", 19),
        o.optInt("h", 19),
        o.optString("ru"),
        o.has("km") ? o.optDouble("km", Double.NaN) : Double.NaN,
        o.optInt("ha", 0),
        o.optString("src"));
  }
}
