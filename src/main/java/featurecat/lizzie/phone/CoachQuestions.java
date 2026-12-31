package featurecat.lizzie.phone;

import featurecat.lizzie.study.StudyQuery;
import featurecat.lizzie.training.CoachLevel;
import featurecat.lizzie.training.HumanSlPlaySettings;
import featurecat.lizzie.training.PlayStrength;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * What the phone's AI Coach asks of this computer: the search of the AI's turn at one of the
 * coach's levels, and the review of a position. The phone chooses and rates the moves itself, so it
 * hears what KataGo said in KataGo's own words, without what it has no use for.
 */
final class CoachQuestions {
  private static final int MOST_REVIEW_VISITS = 2000;
  private static final double LONGEST_REVIEW = 5;

  private static final List<String> OF_ROOT =
      List.of("visits", "winrate", "scoreLead", "humanScoreStdev");
  private static final List<String> OF_MOVE =
      List.of(
          "visits",
          "winrate",
          "scoreLead",
          "scoreStdev",
          "utility",
          "playSelectionValue",
          "humanPrior");

  private CoachQuestions() {}

  /**
   * The search of a turn of {@code level}, which gives {@code handicap} stones. A ghost says its
   * own {@code strength}, and its level for computers that know nothing of that.
   */
  static StudyQuery turn(StudyQuery position, JSONObject question) {
    CoachLevel level = CoachLevel.named(question.getString("level"), null);
    if (level == null) throw new IllegalArgumentException("level");
    JSONObject own = question.optJSONObject("strength");
    HumanSlPlaySettings play = own == null ? level.play() : PlayStrength.read(own).play();
    play = play.givingHandicap(question.optInt("handicap"));
    return with(position.visits(play.maxVisits()).policy(), play.searchOverrides());
  }

  /**
   * The review of a position for a player of {@code profile}. With {@code ahead} the moves people
   * play are looked at closely as well, since the review is asked for them.
   */
  static StudyQuery review(StudyQuery position, String profile, JSONObject question) {
    int visits = Math.max(1, Math.min(MOST_REVIEW_VISITS, question.getInt("visits")));
    double seconds = Math.max(0.1, Math.min(LONGEST_REVIEW, question.getDouble("seconds")));
    StudyQuery query =
        with(
            position.visits(visits).human(profile),
            Map.of(
                "ignorePreRootHistory",
                false,
                "humanSLRootExploreProbWeightless",
                0.5,
                "rootNumSymmetriesToSample",
                1,
                "maxTime",
                seconds));
    return question.optBoolean("ahead") ? query.setting("humanSLCpuctPermanent", 2.0) : query;
  }

  private static StudyQuery with(StudyQuery query, Map<String, Object> settings) {
    StudyQuery next = query;
    for (Map.Entry<String, Object> setting : settings.entrySet()) {
      next = next.setting(setting.getKey(), setting.getValue());
    }
    return next;
  }

  /** KataGo's {@code answer} for the phone. */
  static JSONObject answer(JSONObject answer) {
    JSONArray moves = new JSONArray();
    JSONArray infos = answer.optJSONArray("moveInfos");
    for (int i = 0; infos != null && i < infos.length(); i++) {
      JSONObject info = infos.getJSONObject(i);
      JSONObject move = some(info, OF_MOVE).put("move", info.getString("move"));
      move.put("order", info.optInt("order", i));
      if (info.has("isSymmetryOf")) move.put("isSymmetryOf", info.getString("isSymmetryOf"));
      moves.put(move);
    }
    JSONObject said =
        new JSONObject()
            .put("rootInfo", some(answer.getJSONObject("rootInfo"), OF_ROOT))
            .put("moveInfos", moves);
    JSONArray human = answer.optJSONArray("humanPolicy");
    if (human == null) return said;
    JSONArray odds = new JSONArray();
    for (int i = 0; i < human.length(); i++) odds.put(rounded(human.optDouble(i, -1)));
    return said.put("humanPolicy", odds);
  }

  private static JSONObject some(JSONObject from, List<String> keys) {
    JSONObject some = new JSONObject();
    for (String key : keys) {
      double value = from.optDouble(key, Double.NaN);
      if (Double.isFinite(value)) some.put(key, rounded(value));
    }
    return some;
  }

  private static double rounded(double value) {
    return Math.rint(value * 1e5) / 1e5;
  }
}
