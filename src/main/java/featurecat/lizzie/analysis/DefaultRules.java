package featurecat.lizzie.analysis;

import featurecat.lizzie.Config;
import featurecat.lizzie.rules.BoardHistoryList;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.SwingUtilities;
import org.json.JSONObject;

/**
 * The default rules: the rules KataGo starts with and the rules of every game that names none of
 * its own (a new game, a file without RU). They are stored as the startup rules ({@code
 * auto-load-kata-rules} and {@code kata-rules}) together with the rule set they came from ({@code
 * rule-preset}), so the rules caption's Default rules menu and the rules dialog's "also make these
 * the default" box edit the same setting. Chinese out of the box: KataGo's own config starts in
 * Tromp-Taylor.
 */
public final class DefaultRules {
  /** The rule set a config without default rules gets once. */
  public static final RulePreset OUT_OF_THE_BOX = RulePreset.CHINESE;

  /** uiConfig key set once a config has been given the out-of-the-box default. */
  static final String ADOPTED_KEY = "default-rules-adopted";

  private DefaultRules() {}

  /** The default rules, or empty when KataGo is left with its own config's rules. */
  public static Optional<KataGoRules> of(Config config) {
    if (config == null || !config.autoLoadKataRules) {
      return Optional.empty();
    }
    return KataGoRules.parse(config.kataRules);
  }

  /**
   * The komi of the next even game. A new game gets the default rules, whatever the game before it
   * was played under: a Japanese record on the board does not make it 6.5, nor a problem 0.
   *
   * @param komi the komi on the board, and {@code recordOnBoard} whether it belongs to a game or a
   *     position there rather than to the empty board, where the player may have set it
   */
  public static double nextEvenGameKomi(
      Config config, double komi, boolean handicapGame, boolean recordOnBoard) {
    KataGoRules defaults = of(config).orElse(null);
    if (defaults == null
        || !recordOnBoard
            && defaults.semanticallyEquals(
                KataGoRules.parse(config.currentKataGoRules).orElse(defaults))) {
      return RulePreset.evenGameKomi(config, komi, handicapGame);
    }
    return RulePreset.chosen(config)
        .map(RulePreset::komi)
        .orElseGet(() -> defaults.defaultKomi().orElse(komi));
  }

  /**
   * Gives a config that has no default rules the out-of-the-box default, once: a config edited by
   * hand to have none afterwards keeps none. Returns whether {@code ui} changed.
   */
  public static boolean adoptOutOfTheBoxDefault(JSONObject ui) {
    if (ui == null || ui.optBoolean(ADOPTED_KEY, false)) {
      return false;
    }
    ui.put(ADOPTED_KEY, true);
    boolean hasDefault =
        ui.optBoolean("auto-load-kata-rules", false)
            && KataGoRules.parse(ui.optString("kata-rules", "")).isPresent();
    if (!hasDefault) {
      ui.put("auto-load-kata-rules", true);
      ui.put("kata-rules", OUT_OF_THE_BOX.rules().toGtpArgument());
      ui.put(RulePreset.CHOSEN_KEY, OUT_OF_THE_BOX.name());
    }
    return true;
  }

  /**
   * Whether an engine in state {@code current} has to be told {@code defaults} for a game that
   * names no rules: not when it already has them, nor while rules are on their way to it (the
   * startup's, or rules just picked for the game), nor when it turned them down or cannot take
   * rules at all (it would only be asked again for every new game).
   */
  public static boolean engineNeeds(EngineRulesResult current, KataGoRules defaults) {
    if (defaults == null) {
      return false;
    }
    if (current == null) {
      return true;
    }
    if (current.isConfirmed()) {
      return current.observed() == null || !current.observed().semanticallyEquals(defaults);
    }
    boolean sameRules = defaults.semanticallyEquals(current.requested());
    switch (current.status()) {
      case PENDING:
        return false;
      case UNCONFIRMED:
        return !sameRules;
      case SET_FAILED:
        return current.reason() != EngineRulesResult.Reason.SET_UNSUPPORTED
            && !(sameRules && current.reason() == EngineRulesResult.Reason.SET_REJECTED);
      default:
        return true;
    }
  }

  /**
   * Returns the step that gives a new game the default rules on the event thread, once the caller
   * that cleared the board is done: a game that is only being rotated or recoloured gets its own
   * rules back first, and is then left alone. It applies to whichever game is {@code shown} by then
   * (an AI Coach handicap game replaces the cleared one), as long as that game names no rules and
   * no file is {@code loading}.
   */
  public static Runnable laterForNewGame(
      Leelaz engine,
      KataGoRules defaults,
      Supplier<BoardHistoryList> shown,
      BooleanSupplier loading) {
    BooleanSupplier stillWithoutRules =
        () -> {
          BoardHistoryList game = shown.get();
          return !loading.getAsBoolean()
              && game != null
              && game.captureSessionRules().kind() == BoardHistoryList.SessionRulesKind.UNSPECIFIED;
        };
    return () ->
        SwingUtilities.invokeLater(
            () -> {
              if (stillWithoutRules.getAsBoolean()) {
                applyToGameWithoutRules(
                    engine, defaults, stillWithoutRules, SwingUtilities::invokeLater);
              }
            });
  }

  /**
   * Tells {@code engine} and the engine it is compared with the default rules for a game that names
   * none, each unless it has them, is busy or is not a KataGo engine that has started. A rules
   * command stops KataGo's analysis, so once an engine has answered, its analysis starts again on
   * {@code onEventThread} if {@code stillCurrent} says that game is still on the board and the
   * analysis is not paused.
   */
  public static void applyToGameWithoutRules(
      Leelaz engine,
      KataGoRules defaults,
      BooleanSupplier stillCurrent,
      Consumer<Runnable> onEventThread) {
    Leelaz comparison = engine == null ? null : engine.activeComparisonEngine();
    applyTo(engine, defaults, stillCurrent, onEventThread);
    if (comparison != null && comparison != engine) {
      applyTo(comparison, defaults, stillCurrent, onEventThread);
    }
  }

  private static void applyTo(
      Leelaz engine,
      KataGoRules defaults,
      BooleanSupplier stillCurrent,
      Consumer<Runnable> onEventThread) {
    if (engine == null
        || !engine.isKatago
        || !engine.isLoaded()
        || !engine.isRulesCapabilityDiscoveryComplete()
        || engine.isRulesMutationOccupied()) {
      return;
    }
    EngineRulesResult current = engine.engineRulesResult();
    Leelaz.EngineRulesOperation inFlight = engine.engineRulesOperation();
    if (current != null
        && current.status() == EngineRulesResult.Status.PENDING
        && inFlight != null
        && !defaults.semanticallyEquals(current.requested())) {
      // Other rules are on their way (a file's, or rules picked for the game just left): look again
      // once the engine has answered them.
      inFlight.onComplete(
          result ->
              onEventThread.accept(
                  () -> {
                    if (stillCurrent.getAsBoolean()) {
                      applyTo(engine, defaults, stillCurrent, onEventThread);
                    }
                  }));
      return;
    }
    if (!engineNeeds(current, defaults)) {
      return;
    }
    engine
        .applyEngineRulesOperation(defaults)
        .onComplete(
            result ->
                onEventThread.accept(
                    () -> {
                      if (stillCurrent.getAsBoolean() && engine.isPondering()) engine.ponder();
                    }));
  }
}
