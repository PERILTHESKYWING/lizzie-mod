package featurecat.lizzie.progress;

import java.util.Locale;

/**
 * The seals a player can earn, each cut with its own characters. A seal is stamped once and stays;
 * every one asks for something that happened in a game or in the level estimate, never for luck or
 * for opening the app.
 */
public enum Seal {
  // the dan grades, stamped when the level reaches them
  DAN_1("初段", Kind.LEVEL),
  DAN_2("二段", Kind.LEVEL),
  DAN_3("三段", Kind.LEVEL),
  DAN_4("四段", Kind.LEVEL),
  DAN_5("五段", Kind.LEVEL),
  DAN_6("六段", Kind.LEVEL),
  DAN_7("七段", Kind.LEVEL),
  DAN_8("八段", Kind.LEVEL),
  DAN_9("九段", Kind.LEVEL),

  // games
  STRONGER("爆冷", Kind.GAME),
  DRAGON("屠龍", Kind.GAME),
  COMEBACK("逆轉", Kind.GAME),
  HALF_POINT("半目", Kind.GAME),
  CLEAN("無瑕", Kind.GAME),
  PEAK("登峰", Kind.GAME),
  NINE("神品", Kind.GAME),
  WIRE("到底", Kind.GAME),

  // rows and long roads
  WINS_3("三連", Kind.ROAD),
  WINS_5("五連", Kind.ROAD),
  WINS_10("十連", Kind.ROAD),
  DAYS_7("七日", Kind.ROAD),
  DAYS_30("一月", Kind.ROAD),
  GAMES_100("百局", Kind.ROAD),
  GAMES_1000("千局", Kind.ROAD);

  public enum Kind {
    LEVEL,
    GAME,
    ROAD
  }

  public final String characters;
  public final Kind kind;

  Seal(String characters, Kind kind) {
    this.characters = characters;
    this.kind = kind;
  }

  /** The dan grade of a level seal, 0 for the others. */
  public int dan() {
    return kind == Kind.LEVEL ? ordinal() + 1 : 0;
  }

  public String key() {
    return "Progress.seal." + name().toLowerCase(Locale.ROOT);
  }
}
