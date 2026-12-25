package featurecat.lizzie.progress;

import java.util.Locale;

/**
 * The badges a player can earn, called seals here and "Badges" in the window. A badge is given once
 * and stays; every one asks for something that happened in a game or in the level estimate, never
 * for luck or for opening the app. Their pictures lie on the pin sheet in this order.
 */
public enum Seal {
  // the dan grades, given when the level reaches them
  DAN_1(Kind.LEVEL),
  DAN_2(Kind.LEVEL),
  DAN_3(Kind.LEVEL),
  DAN_4(Kind.LEVEL),
  DAN_5(Kind.LEVEL),
  DAN_6(Kind.LEVEL),
  DAN_7(Kind.LEVEL),
  DAN_8(Kind.LEVEL),
  DAN_9(Kind.LEVEL),

  // games
  STRONGER(Kind.GAME),
  DRAGON(Kind.GAME),
  COMEBACK(Kind.GAME),
  HALF_POINT(Kind.GAME),
  CLEAN(Kind.GAME),
  PEAK(Kind.GAME),
  NINE(Kind.GAME),
  WIRE(Kind.GAME),

  // rows and long roads
  WINS_3(Kind.ROAD),
  WINS_5(Kind.ROAD),
  WINS_10(Kind.ROAD),
  DAYS_7(Kind.ROAD),
  DAYS_30(Kind.ROAD),
  GAMES_100(Kind.ROAD),
  GAMES_1000(Kind.ROAD);

  public enum Kind {
    LEVEL,
    GAME,
    ROAD
  }

  public final Kind kind;

  Seal(Kind kind) {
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
