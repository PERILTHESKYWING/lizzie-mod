package featurecat.lizzie.gui;

/**
 * The sounds of the mountain by name: "stone" is the app's own click, the others are plucked notes,
 * one phrase for each boss.
 */
interface BossSound {
  BossSound NONE = name -> {};

  void play(String name);
}
