package featurecat.lizzie.search;

import featurecat.lizzie.search.FunctionCatalog.Entry;
import featurecat.lizzie.search.FunctionCatalog.TargetType;
import java.util.List;
import java.util.stream.Stream;

/** The functions of the Tsumego and Train menus, and the phone, for {@link FunctionCatalog}. */
final class TrainingFunctions {
  private static final String TSUMEGO = "Menu.tsumeGoBtn";
  private static final String TRAIN = "Study.menu";

  private TrainingFunctions() {}

  static Stream<Entry> entries() {
    return Stream.of(
        entry("game.tsumego", TSUMEGO, "TsumegoSolve.button", ""),
        entry("tsumego.create", TSUMEGO, "TsumegoCreate.button", ""),
        entry("tsumego.hunt", TSUMEGO, "TsumegoHunt.button", ""),
        entry("menu.captureTsumeGo", TSUMEGO, "Menu.captureTsumeGo", ""),
        entry("study.progress", TRAIN, "Progress.title", ""),
        entry("study.howHard", TRAIN, "Study.howHard", ""),
        entry("study.worth", TRAIN, "Study.worth", ""),
        entry("study.ask", TRAIN, "Study.ask", ""),
        entry("study.proverbs", TRAIN, "Study.proverbs", ""),
        entry("study.reel", TRAIN, "Study.reel", ""),
        entry("study.ages", TRAIN, "Study.ages", ""),
        entry("study.live", TRAIN, "Study.live", ""),
        entry("study.ghost", TRAIN, "Study.ghost", ""),
        entry("study.fox", TRAIN, "Study.fox", ""),
        entry("study.boss", TRAIN, "Study.boss", ""),
        entry("study.practice", TRAIN, "Study.practice", ""),
        entry("study.nextCritical", TRAIN, "Study.nextCritical", "Alt+Down"),
        entry("study.previousCritical", TRAIN, "Study.previousCritical", "Alt+Up"),
        entry("study.thinkFirst", TRAIN, "Study.thinkFirst", ""),
        entry("study.music", TRAIN, "Study.music", ""),
        entry("engine.phone", "Menu.settings", "Phone.menu", ""));
  }

  private static Entry entry(String id, String menu, String title, String shortcut) {
    return new Entry(
        id,
        title,
        "FunctionSearch.description." + id,
        "FunctionSearch.category.analysis",
        TargetType.WINDOW,
        List.of(menu, title),
        shortcut,
        "FunctionSearch.aliases." + id,
        "");
  }
}
