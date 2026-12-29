package featurecat.lizzie.boss;

import featurecat.lizzie.practice.Puzzle;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * An offer of the Fox: a position of a real game and the move it would like the player to make.
 *
 * @param puzzle the position and what is right there
 * @param bait the move on offer: the one players of the rank like best
 * @param cost the points it loses, 0 when the offer is honest
 * @param punished what happens after it, the bait first; empty when it is honest
 * @param own whether the player fell for it in a game of their own
 */
public record Trick(Puzzle puzzle, int bait, double cost, List<String> punished, boolean own) {
  public Trick {
    punished = List.copyOf(punished);
  }

  /** Whether the move on offer is a good one: now and then the Fox tells the truth. */
  public boolean isHonest() {
    return puzzle.right().contains(bait);
  }

  /** What tells this offer from every other. */
  public String id() {
    return puzzle.id();
  }

  public JSONObject json() {
    JSONObject json =
        puzzle.json().put("bait", bait).put("cost", cost).put("punished", new JSONArray(punished));
    if (own) json.put("own", true);
    return json;
  }

  /** The offer {@link #json} wrote. */
  public static Trick read(JSONObject json) {
    List<String> punished = new ArrayList<>();
    JSONArray line = json.getJSONArray("punished");
    for (int i = 0; i < line.length(); i++) punished.add(line.getString(i));
    return new Trick(
        Puzzle.read(json),
        json.getInt("bait"),
        json.getDouble("cost"),
        punished,
        json.optBoolean("own"));
  }
}
