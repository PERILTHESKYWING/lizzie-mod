package featurecat.lizzie.boss;

import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.explorer.PlayedGameJson;
import featurecat.lizzie.practice.Chain;
import featurecat.lizzie.study.StudyQuery;
import java.util.LinkedHashSet;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Where a fight on the board starts: a position of a real game.
 *
 * @param game the game up to the position; nothing after it is kept
 * @param black the player's colour
 * @param blackFirst whether Black plays the first move of the fight
 * @param target the group the fight is about, empty when it is about points
 * @param komi what White gets. In a fight for a group it is chosen so that the group decides the
 *     game: then KataGo fights for it like for the game
 * @param level the rank it was made for, as in {@link featurecat.lizzie.study.StudyRank}
 * @param chance how many of 100 players of that rank win it, by games the human network played
 *     against itself; 0 when nobody tried
 * @param own whether it is from a game of the player's
 */
public record Challenge(
    Boss boss,
    PlayedGame game,
    boolean black,
    boolean blackFirst,
    Set<Integer> target,
    double komi,
    boolean japanese,
    int level,
    int chance,
    boolean own) {
  public Challenge {
    target = Set.copyOf(target);
  }

  public GoPosition position() {
    GoPosition position = game.after(game.length());
    position.setBlackToMove(blackFirst);
    return position;
  }

  /** The question for KataGo about the position, for whoever plays first. */
  public StudyQuery query() {
    return StudyQuery.of(position(), japanese ? "japanese" : "chinese", komi);
  }

  /**
   * The same start for a player of another rank, who the boss is then as strong as. What was found
   * out about its chance holds for the rank it was made for only.
   */
  public Challenge at(int level) {
    if (level == this.level) return this;
    return new Challenge(
        boss, game, black, blackFirst, target, komi, japanese, level, 0, own);
  }

  /** The stone played last, or {@link GoPosition#PASS} for none. */
  public int last() {
    return game.length() == 0 ? GoPosition.PASS : game.moves()[game.length() - 1];
  }

  /**
   * The group the fight is about as it is in a later position: every chain that one of its first
   * stones belongs to. Empty when it was captured.
   */
  public Set<Integer> group(GoPosition now) {
    Set<Integer> group = new LinkedHashSet<>();
    if (target.isEmpty()) return group;
    GoPosition start = position();
    for (int stone : target) {
      if (now.get(stone) == GoPosition.EMPTY || now.get(stone) != start.get(stone)) continue;
      if (group.contains(stone)) continue;
      group.addAll(Chain.at(now, stone).stones());
    }
    return group;
  }

  /** What tells this start from every other. */
  public String id() {
    return boss.id() + ":" + game.id() + ":" + game.length();
  }

  public JSONObject json() {
    JSONObject json =
        PlayedGameJson.write(game)
            .put("boss", boss.id())
            .put("komi", komi)
            .put("level", level)
            .put("chance", chance);
    if (!black) json.put("playerWhite", true);
    if (!blackFirst) json.put("whiteStarts", true);
    if (!target.isEmpty()) json.put("target", new JSONArray(target.stream().sorted().toList()));
    if (japanese) json.put("japanese", true);
    if (own) json.put("own", true);
    return json;
  }

  /** The start {@link #json} wrote, or null when it is of a boss this version does not know. */
  public static Challenge read(JSONObject json) {
    Boss boss = Boss.of(json.getString("boss"));
    if (boss == null) return null;
    boolean japanese = json.optBoolean("japanese");
    Set<Integer> target = new LinkedHashSet<>();
    JSONArray stones = json.optJSONArray("target");
    for (int i = 0; stones != null && i < stones.length(); i++) target.add(stones.getInt(i));
    return new Challenge(
        boss,
        PlayedGameJson.read(json, japanese ? "Japanese" : "Chinese"),
        !json.optBoolean("playerWhite"),
        !json.optBoolean("whiteStarts"),
        target,
        json.getDouble("komi"),
        japanese,
        json.optInt("level"),
        json.optInt("chance"),
        json.optBoolean("own"));
  }
}
