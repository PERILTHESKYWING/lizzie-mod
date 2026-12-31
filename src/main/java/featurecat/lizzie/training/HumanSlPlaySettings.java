package featurecat.lizzie.training;

import featurecat.lizzie.opponent.OpponentStyle;
import featurecat.lizzie.opponent.OpponentStyles;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * How KataGo picks the AI's moves at one AI 陪练 level. Every level makes one search that also looks
 * at the moves people play, takes the odds of the HumanSL profile, cuts those of moves the search
 * dislikes (PiKL, {@code humanSLChosenMovePiklLambda}), and draws one move.
 *
 * <p>There are two families. {@link #person} plays a Fox rank: the profile of that rank, whose odds
 * are nearly left alone, since they match what Fox players of the rank really play and how much
 * they lose by it. {@link #beyond} is for the levels above 9 dan, where no profile is strong enough
 * and the search decides more and more.
 *
 * @param profile the HumanSL profile, such as {@code rank_3d}, or {@code rank_1k_3d} for a White
 *     player of 3 dan who gives a handicap to a 1 kyu
 * @param maxVisits KataGo's visits per move
 * @param piklLambda utility a move may lose before its human odds are cut to a third
 * @param reading the lambda of each part of the game, or null when it is the same in all of them
 * @param rootExploreWeightless share of root visits spent on human moves, {@code
 *     humanSLRootExploreProbWeightless}
 * @param cpuctPermanent how far human moves are explored whatever they lose, {@code
 *     humanSLCpuctPermanent}
 * @param temperatureEarly the move temperature at the start, {@code chosenMoveTemperatureEarly}
 * @param temperature the move temperature later on, {@code chosenMoveTemperature}
 * @param temperatureOnlyBelowProb the temperature only damps moves rarer than this, {@code
 *     chosenMoveTemperatureOnlyBelowProb}
 * @param staticScoreUtility {@code staticScoreUtilityFactor}
 * @param dynamicScoreUtility {@code dynamicScoreUtilityFactor}
 * @param moveTimeFactor how many times the coach's time per move the level may search: the levels
 *     of 200 and 400 visits get twice as long, so that slower machines still reach their visits
 * @param style the AI's character
 */
public record HumanSlPlaySettings(
    String profile,
    int maxVisits,
    double piklLambda,
    Reading reading,
    double rootExploreWeightless,
    double cpuctPermanent,
    double temperatureEarly,
    double temperature,
    double temperatureOnlyBelowProb,
    double staticScoreUtility,
    double dynamicScoreUtility,
    int moveTimeFactor,
    OpponentStyle style) {
  /** Both families sample the root from two symmetries ({@code rootNumSymmetriesToSample}). */
  public static final int ROOT_SYMMETRIES = 2;

  /** Moves until the temperature is halfway to its later value. */
  public static final double TEMPERATURE_HALFLIFE = 50.0;

  /**
   * KataGo's advice for human-style search without noise pruning: at least this many visits for
   * each search thread, or the threads spread the visits over moves that deserve none.
   */
  static final int VISITS_PER_THREAD = 20;

  static final int MAX_THREADS = 8;

  private static final Pattern RANK_PROFILE = Pattern.compile("(rank|preaz)_(\\d+)([kd])");

  /**
   * A player of the Fox rank {@code profile} names. The temperature only damps moves under 1%: any
   * lower temperature on the usual moves plays unlike the rank.
   */
  static HumanSlPlaySettings person(String profile) {
    return new HumanSlPlaySettings(
        profile, 80, 2.0, null, 0.5, 2.0, 0.85, 0.70, 0.01, 0.1, 0.3, 1, OpponentStyles.NATURAL);
  }

  /** A level above 9 dan, with the values of gtp_human9d_search_example.cfg's family. */
  static HumanSlPlaySettings beyond(String profile) {
    return new HumanSlPlaySettings(
        profile, 100, 0.95, null, 0.8, 5.0, 0.70, 0.40, 1.0, 0.5, 0.5, 1, OpponentStyles.NATURAL);
  }

  HumanSlPlaySettings visits(int value) {
    return changed(draft -> draft.maxVisits = value);
  }

  /** The same with another lambda. */
  public HumanSlPlaySettings pikl(double value) {
    return changed(
        draft -> {
          draft.piklLambda = value;
          draft.reading = null;
        });
  }

  /** The same with a lambda for each part of the game. */
  HumanSlPlaySettings reading(Reading value) {
    if (value.isEven()) return pikl(value.usual());
    return changed(
        draft -> {
          draft.piklLambda = value.usual();
          draft.reading = value;
        });
  }

  /** The settings for the move with this number, counted from 1. */
  public HumanSlPlaySettings at(int move) {
    return reading == null ? this : pikl(reading.at(move));
  }

  HumanSlPlaySettings explore(double rootWeightless, double permanent) {
    return changed(
        draft -> {
          draft.rootExploreWeightless = rootWeightless;
          draft.cpuctPermanent = permanent;
        });
  }

  HumanSlPlaySettings moveTime(int factor) {
    return changed(draft -> draft.moveTimeFactor = factor);
  }

  /** The same level with another character. */
  public HumanSlPlaySettings inStyle(OpponentStyle value) {
    return changed(draft -> draft.style = value);
  }

  /**
   * The same level playing White against a player who needs {@code stones} handicap stones: a rank
   * weaker for each stone. Players who give a handicap play differently from an even game, and the
   * HumanSL model knows both ranks.
   */
  public HumanSlPlaySettings givingHandicap(int stones) {
    Matcher rank = RANK_PROFILE.matcher(profile);
    if (stones < 1 || !rank.matches()) {
      return this;
    }
    int number = Integer.parseInt(rank.group(2));
    // Dan ranks count up from 1, kyu ranks down from 0.
    int white = "d".equals(rank.group(3)) ? number : 1 - number;
    int black = Math.max(1 - 20, white - stones);
    String ranks = rank.group(1) + "_" + rankName(black) + "_" + rankName(white);
    return changed(draft -> draft.profile = ranks);
  }

  private static String rankName(int rank) {
    return rank > 0 ? rank + "d" : (1 - rank) + "k";
  }

  /** The search threads the visits are enough for. */
  int searchThreads() {
    return Math.max(1, Math.min(MAX_THREADS, maxVisits / VISITS_PER_THREAD));
  }

  /**
   * The search as KataGo config keys, for an analysis query's {@code overrideSettings}. KataGo's
   * analysis engine never chooses a move itself, so the chosen-move keys only order its moveInfos;
   * the AI's move is chosen from them the way genmove would. {@code wideRootNoise} stays at
   * genmove's default of 0, which the analysis engine would raise.
   */
  public Map<String, Object> searchOverrides() {
    Map<String, Object> settings = new LinkedHashMap<String, Object>();
    settings.put("maxVisits", maxVisits);
    settings.put("numSearchThreads", searchThreads());
    settings.put("humanSLProfile", profile);
    settings.put("humanSLChosenMoveProp", 1.0);
    settings.put("humanSLChosenMoveIgnorePass", true);
    settings.put("humanSLChosenMovePiklLambda", piklLambda);
    settings.put("humanSLRootExploreProbWeightless", rootExploreWeightless);
    settings.put("humanSLRootExploreProbWeightful", 0.0);
    // Below the root the search is KataGo's own: exploring there with the human model costs a
    // second network evaluation for every visit.
    settings.put("humanSLPlaExploreProbWeightless", 0.0);
    settings.put("humanSLPlaExploreProbWeightful", 0.0);
    settings.put("humanSLOppExploreProbWeightless", 0.0);
    settings.put("humanSLOppExploreProbWeightful", 0.0);
    settings.put("humanSLCpuctExploration", 0.5);
    settings.put("humanSLCpuctPermanent", cpuctPermanent);
    settings.put("ignorePreRootHistory", false);
    settings.put("rootNumSymmetriesToSample", ROOT_SYMMETRIES);
    settings.put("useLcbForSelection", false);
    settings.put("winLossUtilityFactor", 1.0);
    settings.put("staticScoreUtilityFactor", staticScoreUtility);
    settings.put("dynamicScoreUtilityFactor", dynamicScoreUtility);
    settings.put("useUncertainty", false);
    settings.put("subtreeValueBiasFactor", 0.0);
    settings.put("useNoisePruning", false);
    settings.put("wideRootNoise", 0.0);
    return settings;
  }

  private HumanSlPlaySettings changed(Consumer<Draft> change) {
    Draft draft = new Draft(this);
    change.accept(draft);
    return new HumanSlPlaySettings(
        draft.profile,
        draft.maxVisits,
        draft.piklLambda,
        draft.reading,
        draft.rootExploreWeightless,
        draft.cpuctPermanent,
        temperatureEarly,
        temperature,
        temperatureOnlyBelowProb,
        staticScoreUtility,
        dynamicScoreUtility,
        draft.moveTimeFactor,
        draft.style);
  }

  /** The values a level may change. */
  private static final class Draft {
    private String profile;
    private int maxVisits;
    private double piklLambda;
    private Reading reading;
    private double rootExploreWeightless;
    private double cpuctPermanent;
    private int moveTimeFactor;
    private OpponentStyle style;

    private Draft(HumanSlPlaySettings from) {
      profile = from.profile;
      maxVisits = from.maxVisits;
      piklLambda = from.piklLambda;
      reading = from.reading;
      rootExploreWeightless = from.rootExploreWeightless;
      cpuctPermanent = from.cpuctPermanent;
      moveTimeFactor = from.moveTimeFactor;
      style = from.style;
    }
  }
}
