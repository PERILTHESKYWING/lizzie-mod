package featurecat.lizzie.gui;

import featurecat.lizzie.house.Houses;
import featurecat.lizzie.rating.PlayerRatings;
import featurecat.lizzie.rating.SkillTrack;
import java.util.Map;
import java.util.Set;

/** The one player the computer sent, where the desktop has everybody of the library. */
record ProgressPeople(
    Person one, String me, Set<String> hung, Map<String, SkillTrack> tracks, Houses houses) {
  record Person(String id, String name, int games, int waiting, PlayerRatings.Player rated) {
    double level() {
      return rated == null ? Double.NEGATIVE_INFINITY : rated.strength();
    }
  }

  Person person(String id) {
    return one.id().equals(id) ? one : null;
  }
}
