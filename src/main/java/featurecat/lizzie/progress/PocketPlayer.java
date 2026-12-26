package featurecat.lizzie.progress;

import featurecat.lizzie.rating.GameRating;
import featurecat.lizzie.rating.PlayerRatings;
import featurecat.lizzie.rating.SkillTrack;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Somebody of the library on the player's phone, with their level and the games it is worked out
 * from. The computer sends one when the phone opens their page, see {@link Pocket}.
 */
public final class PocketPlayer {
  private PocketPlayer() {}

  public static JSONObject pack(PlayerRatings.Player p, SkillTrack track) {
    JSONArray games = new JSONArray();
    for (PlayerRatings.Performance g : p.games()) {
      GameRating.Side side = g.side();
      games.put(
          new JSONArray()
              .put(g.game().id())
              .put(g.game().date())
              .put(g.opponent())
              .put(g.black())
              .put(g.outcome())
              .put(g.game().partial())
              .put(Pocket.number(g.shown()))
              .put(Pocket.number(g.level()))
              .put(Pocket.number(side.rank()))
              .put(side.moves())
              .put(Pocket.number(side.firstChoice()))
              .put(Pocket.number(side.match()))
              .put(Pocket.number(side.weightedLoss()))
              .put(Pocket.number(side.mistakes())));
    }
    return new JSONObject()
        .put("id", p.id())
        .put("name", p.name())
        .put("names", new JSONArray(p.names()))
        .put("games", games)
        .put("strength", Pocket.number(p.strength()))
        .put("margin", Pocket.number(p.margin()))
        .put("low", Pocket.number(p.low()))
        .put("high", Pocket.number(p.high()))
        .put("earlier", Pocket.number(p.earlier()))
        .put("declared", p.declared())
        .put("firstChoice", Pocket.number(p.firstChoice()))
        .put("wins", p.wins())
        .put("losses", p.losses())
        .put("aiLike", p.aiLike())
        .put("partial", p.partial())
        .put("common", Pocket.number(track.common()))
        .put("track", Pocket.points(track));
  }

  public static PlayerRatings.Player player(JSONObject o) {
    List<String> names = new ArrayList<>();
    JSONArray all = o.getJSONArray("names");
    for (int i = 0; i < all.length(); i++) names.add(all.getString(i));
    List<PlayerRatings.Performance> games = new ArrayList<>();
    JSONArray played = o.getJSONArray("games");
    for (int i = 0; i < played.length(); i++) games.add(game(played.getJSONArray(i)));
    return new PlayerRatings.Player(
        o.getString("id"),
        o.getString("name"),
        List.copyOf(names),
        List.copyOf(games),
        o.optDouble("strength"),
        o.optDouble("margin"),
        o.optDouble("low"),
        o.optDouble("high"),
        o.optDouble("earlier"),
        o.getString("declared"),
        o.optDouble("firstChoice"),
        o.getInt("wins"),
        o.getInt("losses"),
        o.getInt("aiLike"),
        o.getInt("partial"));
  }

  public static SkillTrack track(JSONObject o) {
    return new SkillTrack(Pocket.points(o.getJSONArray("track")), o.optDouble("common", 0));
  }

  /** Only what the page says of a game: neither the names as written nor the other side's play. */
  private static PlayerRatings.Performance game(JSONArray a) {
    GameRating.Side side =
        new GameRating.Side(
            Pocket.number(a, 8),
            a.getInt(9),
            Pocket.number(a, 10),
            Pocket.number(a, 11),
            Pocket.number(a, 12),
            Pocket.number(a, 13));
    PlayerRatings.Game game =
        new PlayerRatings.Game(
            a.getInt(0), a.getString(1), "", "", "", "", "", a.getBoolean(5), null);
    return new PlayerRatings.Performance(
        game,
        a.getBoolean(3),
        a.getString(2),
        side,
        a.getInt(4),
        Pocket.number(a, 6),
        Pocket.number(a, 7));
  }
}
