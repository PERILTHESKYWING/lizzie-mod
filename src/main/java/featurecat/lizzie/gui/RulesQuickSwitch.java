package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import featurecat.lizzie.analysis.DefaultRules;
import featurecat.lizzie.analysis.GameInfo;
import featurecat.lizzie.analysis.KataGoRules;
import featurecat.lizzie.analysis.Leelaz;
import featurecat.lizzie.analysis.RulePreset;
import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardHistoryList;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.ResourceBundle;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;

/**
 * Switches the current game's rules and komi together from the rules caption's menu, and sets the
 * default rules from its submenu. The komi goes to the engine before the rules, so the game that is
 * re-sent once the engine confirms the rules already has it; in a handicap game the komi is left
 * alone. Rules picked for the current game stay with it; new games and files that name no rules get
 * the default rules, which are KataGo's startup rules, and their komi, which a cleared board gets
 * on every engine and the new-game dialogs offer.
 */
final class RulesQuickSwitch implements RulesQuickMenu.Actions {
  private final Leelaz engine;
  private final Iterable<Leelaz> engines;
  private final GameInfo game;
  private final Supplier<BoardHistoryList> history;
  private final Runnable markAnalysisStale;
  private final Config config;
  private final ManualRulesSelection selection;
  private final ResourceBundle strings;
  private final Consumer<String> showMessage;
  private final Runnable openRulesDialog;

  RulesQuickSwitch(
      Leelaz engine,
      Iterable<Leelaz> engines,
      GameInfo game,
      Supplier<BoardHistoryList> history,
      Runnable markAnalysisStale,
      Config config,
      ManualRulesSelection selection,
      ResourceBundle strings,
      Consumer<String> showMessage,
      Runnable openRulesDialog) {
    this.engine = engine;
    this.engines = engines == null ? List.of() : engines;
    this.game = game;
    this.history = history;
    this.markAnalysisStale = markAnalysisStale;
    this.config = config;
    this.selection = selection;
    this.strings = strings;
    this.showMessage = showMessage;
    this.openRulesDialog = openRulesDialog;
  }

  /** The menu for the main window's current engine and game; {@code engines} are all engines. */
  static JPopupMenu menuFor(
      Leelaz engine,
      Iterable<Leelaz> engines,
      Board board,
      Config config,
      LizzieFrame frame,
      ResourceBundle strings,
      Consumer<String> showMessage) {
    GameInfo game = board.getHistory().getGameInfo();
    RulesQuickSwitch actions =
        new RulesQuickSwitch(
            engine,
            engines,
            game,
            board::getHistory,
            () -> board.clearBestMovesAfter(board.getHistory().getStart()),
            config,
            new ManualRulesSelection(config, () -> board, () -> frame),
            strings,
            showMessage,
            frame::setRules);
    KataGoRules current = KataGoRules.parse(engine.recentRulesLine).orElse(null);
    Optional<RulePreset> defaultPreset = defaultPreset(config);
    String picked = board.getHistory().pickedRulePreset();
    return RulesQuickMenu.build(
        strings,
        RulePreset.of(current, game.getKomi(), RulePreset.recognisedFirst(config, picked)),
        defaultPreset,
        defaultName(strings, config, defaultPreset),
        game.getHandicap() > 0,
        actions);
  }

  /**
   * The default rule set: the one chosen in the Default rules menu, else the one the default rules
   * and the komi of new games are (rules saved by the rules dialog before it said which).
   */
  static Optional<RulePreset> defaultPreset(Config config) {
    Optional<RulePreset> chosen = RulePreset.chosen(config);
    if (chosen.isPresent()) {
      return chosen;
    }
    double komi = config.newGameKomi == null ? 7.5 : config.newGameKomi;
    return DefaultRules.of(config).flatMap(rules -> RulePreset.of(rules, komi, Optional.empty()));
  }

  /**
   * The default rules' short name: a rule set's caption, the rules' family, or the engine's own.
   */
  static String defaultName(
      ResourceBundle strings, Config config, Optional<RulePreset> defaultPreset) {
    if (defaultPreset.isPresent()) {
      return strings.getString(defaultPreset.get().captionKey());
    }
    return strings.getString(
        DefaultRules.of(config)
            .map(rules -> rules.summary().labelKey())
            .orElse("RulesQuickMenu.defaultRulesEngine"));
  }

  @Override
  public void apply(RulePreset preset) {
    if (engine.isRulesMutationOccupied()) {
      showMessage.accept(strings.getString("AnalysisSettings.reuseStatus.existing_lease"));
      return;
    }
    BoardHistoryList shown = history.get();
    if (shown != null) shown.pickRulePreset(preset.name());
    if (game.getHandicap() <= 0 && game.getKomi() != preset.komi()) {
      engine.komi(preset.komi());
      game.changeKomi();
    }
    selection.apply(
        engine,
        preset.rules(),
        this,
        () ->
            SwingUtilities.invokeLater(
                () -> showMessage.accept(strings.getString("SetKataRules.status.setFailed"))));
  }

  @Override
  public void makeDefault(RulePreset preset) {
    try {
      selection.saveAsDefault(preset);
    } catch (IOException failure) {
      showMessage.accept(strings.getString("Lizzie.save.error") + failure.getLocalizedMessage());
      return;
    }
    engine.orikomi = (float) preset.komi();
    for (Leelaz other : engines) {
      if (other != null) other.orikomi = engine.orikomi;
    }
    BoardHistoryList shown = history.get();
    if (shown != null
        && shown.captureSessionRules().kind() == BoardHistoryList.SessionRulesKind.UNSPECIFIED) {
      shown.pickRulePreset(""); // a game without rules of its own is shown with the default
      KataGoRules inUse = KataGoRules.parse(engine.recentRulesLine).orElse(null);
      // Analysed under the rules it had: Re-analyse and Continue analysis redo it under these.
      if (inUse != null && !inUse.semanticallyEquals(preset.rules())) markAnalysisStale.run();
      DefaultRules.applyToGameWithoutRules(
          engine, preset.rules(), () -> history.get() == shown, SwingUtilities::invokeLater);
    }
  }

  @Override
  public void openRulesDialog() {
    openRulesDialog.run();
  }
}
