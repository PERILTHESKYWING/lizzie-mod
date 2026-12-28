package featurecat.lizzie.rating;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

/**
 * Hands the graded games of a library to {@link SkillModel}. Every window that shows a player's
 * level gets it here, so the same games give the same level everywhere.
 */
public final class LibraryLevels {
  private LibraryLevels() {}

  /**
   * Every player's level over time.
   *
   * @param who the id of the player a name stands for, see {@link PlayerDirectory#id}
   */
  public static Map<String, SkillTrack> of(
      List<PlayerRatings.Game> games, UnaryOperator<String> who) {
    List<SkillModel.Game> in = new ArrayList<>();
    for (PlayerRatings.Game g : games) {
      String b = who.apply(g.black());
      String w = who.apply(g.white());
      if (!b.isEmpty() && b.equals(w)) continue;
      LocalDate day = day(g.date());
      in.add(
          new SkillModel.Game(
              g.id(),
              day == null ? SkillModel.NO_DAY : day.toEpochDay(),
              b,
              w,
              level(g.rating().black()),
              level(g.rating().white()),
              g.rating().black().moves(),
              g.rating().white().moves(),
              SkillModel.declared(g.blackRank()),
              SkillModel.declared(g.whiteRank()),
              PlayerRatings.outcome(g.result())));
    }
    in.sort(Comparator.comparingLong(SkillModel.Game::day).thenComparingInt(SkillModel.Game::id));
    return SkillModel.fit(in);
  }

  private static double level(GameRating.Side side) {
    return side.counts() ? side.rank() : Double.NaN;
  }

  /**
   * The day an SGF date names, or null when it names no single day. One that is still to come was
   * typed wrong: it is no day either, or the game would count as the newest for years.
   */
  public static LocalDate day(String date) {
    String key = PlayerRatings.dateKey(date);
    if (key.length() != 8) return null;
    try {
      LocalDate day =
          LocalDate.of(
              Integer.parseInt(key.substring(0, 4)),
              Integer.parseInt(key.substring(4, 6)),
              Integer.parseInt(key.substring(6)));
      return day.isAfter(LocalDate.now().plusDays(1)) ? null : day; // it may be tomorrow elsewhere
    } catch (DateTimeException | NumberFormatException e) {
      return null;
    }
  }
}
