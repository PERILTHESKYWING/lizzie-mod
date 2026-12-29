package featurecat.lizzie.gui;

/**
 * The sounds of the mountain by name: "stone" is the app's own click, "take" and "takes" are its
 * sounds for one or two and for more captured stones, all others are {@link
 * featurecat.lizzie.music.Phrases}, one for each boss. Names nobody knows are silent.
 */
interface BossSound {
  BossSound NONE = name -> {};

  /** Returns at once. */
  void play(String name);

  /** Whether this is a stone on the board, not a phrase. */
  static boolean isStone(String name) {
    return name.equals("stone") || name.equals("take") || name.equals("takes");
  }

  /** A stone lands and takes so many others. */
  default void stone(int captured) {
    play(captured >= 3 ? "takes" : captured > 0 ? "take" : "stone");
  }
}
