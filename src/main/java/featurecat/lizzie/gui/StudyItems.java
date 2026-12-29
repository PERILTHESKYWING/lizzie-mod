package featurecat.lizzie.gui;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * What the Train menu holds: the tools that study the game on the board, and the drills. The phone
 * app makes its menu of the same list (PhoneStudy in mobile/logic), so a tool added here is on
 * both.
 */
final class StudyItems {
  /**
   * One item.
   *
   * @param id the function-search id ({@code TrainingFunctions})
   * @param key the string with its words
   * @param shortcut written after the words, or ""
   * @param state whether a switch is on; null for an item that is no switch
   */
  record Item(
      String id,
      String key,
      String shortcut,
      Predicate<StudyHome> state,
      Consumer<StudyHome> action) {
    Item(String id, String key, String shortcut, Consumer<StudyHome> action) {
      this(id, key, shortcut, null, action);
    }
  }

  static final List<Item> ALL =
      List.of(
          new Item("study.progress", "Progress.title", "", StudyHome::progress),
          new Item("study.boss", "Study.boss", "", StudyHome::bosses),
          new Item("study.howHard", "Study.howHard", "", StudyHome::howHard),
          new Item("study.worth", "Study.worth", "", StudyHome::worth),
          new Item("study.ask", "Study.ask", "", StudyHome::ask),
          new Item("study.proverbs", "Study.proverbs", "", StudyHome::proverbs),
          new Item("study.reel", "Study.reel", "", StudyHome::highlights),
          new Item("study.ages", "Study.ages", "", StudyHome::ages),
          new Item("study.live", "Study.live", "", StudyHome::guess),
          new Item("study.ghost", "Study.ghost", "", StudyHome::ghost),
          new Item("study.fox", "Study.fox", "", StudyHome::myGames),
          new Item("study.practice", "Study.practice", "", StudyHome::practice),
          new Item(
              "study.nextCritical",
              "Study.nextCritical",
              "Alt+\u2193",
              home -> home.critical(true)),
          new Item(
              "study.previousCritical",
              "Study.previousCritical",
              "Alt+\u2191",
              home -> home.critical(false)),
          new Item(
              "study.thinkFirst",
              "Study.thinkFirst",
              "",
              home -> home.thinkFirst().isOn(),
              home -> home.thinkFirst().setOn(!home.thinkFirst().isOn())),
          new Item(
              "study.music",
              "Study.music",
              "",
              home -> home.music().isOn(),
              home -> home.music().setOn(!home.music().isOn())));

  private StudyItems() {}

  static Item of(String id) {
    for (Item item : ALL) if (item.id().equals(id)) return item;
    throw new IllegalArgumentException(id);
  }
}
