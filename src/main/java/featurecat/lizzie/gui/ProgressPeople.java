package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.OpeningDatabase;
import featurecat.lizzie.house.Houses;
import featurecat.lizzie.rating.PlayerRatings;
import featurecat.lizzie.rating.SkillTrack;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Everybody in the library, worked out on the feed's thread and shown on the event thread.
 *
 * @param all most games first
 * @param kifus the library's collections
 * @param ticked the collections that count, none for all of them
 * @param depth the place of the visits in {@link PlayerStrengthChoices#DEPTHS}
 * @param sort the place of the order in {@link Sort}
 * @param games games in those collections, {@code graded} of them graded
 * @param waiting games a run at this depth would look at
 * @param noRecord games whose moves were never stored
 * @param joined games left out because the list of names makes both sides one person
 * @param me who the player is, "" when they have not said
 * @param hung the ids of those the player hung on the wall themself
 * @param tracks the level over time of everybody with a graded game
 * @param houses everybody with a house, whichever collections count
 */
record ProgressPeople(
    List<Person> all,
    List<OpeningDatabase.Collection> kifus,
    Set<Integer> ticked,
    int depth,
    int sort,
    int games,
    int graded,
    int waiting,
    int noRecord,
    int joined,
    String me,
    Set<String> hung,
    Map<String, SkillTrack> tracks,
    Houses houses) {

  /** The orders of the list. */
  enum Sort {
    GAMES,
    LEVEL,
    NAME
  }

  /**
   * Somebody in the library.
   *
   * @param games their games here, {@code waiting} of them not looked at yet at this depth
   * @param rated what their graded games say, or null while there is none
   */
  record Person(String id, String name, int games, int waiting, PlayerRatings.Player rated) {
    double level() {
      return rated == null ? Double.NEGATIVE_INFINITY : rated.strength();
    }
  }

  /** The same in another order. */
  ProgressPeople in(Sort by) {
    return new ProgressPeople(
        all,
        kifus,
        ticked,
        depth,
        by.ordinal(),
        games,
        graded,
        waiting,
        noRecord,
        joined,
        me,
        hung,
        tracks,
        houses);
  }

  Person person(String id) {
    for (Person p : all) if (p.id().equals(id)) return p;
    return null;
  }

  /**
   * Those whose name, or one of whose other names, contains what is written, in the order asked.
   */
  List<Person> found(String written) {
    String key = plain(written.trim());
    List<Person> found = new ArrayList<>();
    for (Person p : all) {
      if (key.isEmpty()
          || plain(p.name()).contains(key)
          || p.rated() != null
              && p.rated().names().stream().anyMatch(n -> plain(n).contains(key))) {
        found.add(p);
      }
    }
    switch (Sort.values()[sort]) {
      case GAMES -> {}
      case LEVEL -> found.sort(Comparator.comparingDouble((Person p) -> -p.level()));
      case NAME -> {
        // thousands of names: each is written plainly once, not at every comparison
        Map<Person, String> names = new IdentityHashMap<>();
        for (Person p : found) names.put(p, plain(p.name()));
        found.sort(Comparator.comparing(names::get));
      }
    }
    return found;
  }

  private static String plain(String s) {
    return Normalizer.normalize(s, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
  }
}
