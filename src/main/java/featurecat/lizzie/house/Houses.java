package featurecat.lizzie.house;

import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Everybody who belongs to a house, as the page of the houses shows them. The computer packs it for
 * the player's phone, too.
 *
 * @param me the player's id, "" when they have not said who they are
 * @param games the player's games that can tell something, of {@link HouseSorter#FEWEST} needed
 * @param members most games first
 */
public record Houses(String me, int games, List<Member> members) {
  /**
   * @param house the one they belong to: for the player, who stays in a house, not always the one
   *     that fits best just now
   */
  public record Member(String id, String name, Sorting sorting, House house) {
    public Member(String id, String name, Sorting sorting) {
      this(id, name, sorting, sorting.house());
    }

    /** Whether this is their house for all that their games can tell. */
    public boolean isSure() {
      return sorting.isSure() && house == sorting.house();
    }

    /** Another house that their games fit just as well, or null. */
    public House other() {
      if (house != sorting.house()) return sorting.house();
      return sorting.isSure() ? null : sorting.neighbour();
    }
  }

  /** Nobody has a house yet. */
  public static final Houses EMPTY = new Houses("", 0, List.of());

  public Houses {
    members = List.copyOf(members);
  }

  public Member member(String id) {
    for (Member m : members) if (m.id().equals(id)) return m;
    return null;
  }

  /** The same with the player in {@code home}. */
  public Houses with(House home) {
    List<Member> all = new ArrayList<>();
    for (Member m : members) {
      all.add(m.id().equals(me) ? new Member(m.id(), m.name(), m.sorting(), home) : m);
    }
    return new Houses(me, games, all);
  }

  /** Those of one house, most games first. */
  public List<Member> of(House house) {
    return members.stream().filter(m -> m.house() == house).toList();
  }

  public JSONObject pack() {
    JSONArray all = new JSONArray();
    for (Member m : members) {
      // only the player's own way is shown there
      boolean own = m.id().equals(me);
      all.put(
          new JSONArray()
              .put(m.id())
              .put(m.name())
              .put(pack(m.sorting(), own))
              .put(m.house().name()));
    }
    return new JSONObject().put("me", me).put("games", games).put("members", all);
  }

  public static Houses open(JSONObject o) {
    List<Member> members = new ArrayList<>();
    JSONArray all = o.getJSONArray("members");
    for (int i = 0; i < all.length(); i++) {
      JSONArray m = all.getJSONArray(i);
      members.add(
          new Member(
              m.getString(0),
              m.getString(1),
              sorting(m.getJSONObject(2)),
              House.valueOf(m.getString(3))));
    }
    return new Houses(o.getString("me"), o.getInt("games"), members);
  }

  /**
   * One player's place among the houses.
   *
   * @param way with where they stood before
   */
  public static JSONObject pack(Sorting s, boolean way) {
    JSONObject o =
        new JSONObject()
            .put("reach", rounded(s.reach()))
            .put("height", rounded(s.height()))
            .put("doubt", rounded(s.doubt()))
            .put("games", s.games());
    return way ? o.put("way", pack(s.way())).put("walk", pack(s.walk())) : o;
  }

  public static Sorting sorting(JSONObject o) {
    return new Sorting(
        o.getDouble("reach"),
        o.getDouble("height"),
        o.getDouble("doubt"),
        o.getInt("games"),
        stands(o.optJSONArray("way")),
        stands(o.optJSONArray("walk")));
  }

  private static JSONArray pack(List<Sorting.Stand> stands) {
    JSONArray all = new JSONArray();
    for (Sorting.Stand s : stands) {
      all.put(new JSONArray().put(rounded(s.reach())).put(rounded(s.height())).put(s.at()));
    }
    return all;
  }

  private static List<Sorting.Stand> stands(JSONArray all) {
    List<Sorting.Stand> stands = new ArrayList<>();
    for (int i = 0; all != null && i < all.length(); i++) {
      JSONArray s = all.getJSONArray(i);
      stands.add(new Sorting.Stand(s.getDouble(0), s.getDouble(1), s.getLong(2)));
    }
    return stands;
  }

  private static double rounded(double v) {
    return Math.rint(1000 * v) / 1000;
  }
}
