package featurecat.lizzie.gui;

import featurecat.lizzie.analysis.RulePreset;
import java.text.MessageFormat;
import java.util.Optional;
import java.util.ResourceBundle;
import javax.swing.JPopupMenu;

/**
 * The menu the rules caption at the top left of the main window opens: one entry per rule set for
 * the current game with its rules ticked, a note in a handicap game, the default rules (what new
 * games and files that name no rules get) as a submenu, and the way to the full rules dialog.
 */
final class RulesQuickMenu {
  /** What the entries do. */
  interface Actions {
    /** Plays the current game under {@code preset}. */
    void apply(RulePreset preset);

    /** Makes {@code preset} the default rules. */
    void makeDefault(RulePreset preset);

    void openRulesDialog();
  }

  private RulesQuickMenu() {}

  /**
   * {@code defaultName} names the default rules in the submenu's title: a rule set's caption, or a
   * word for rules that are none of them.
   */
  static JPopupMenu build(
      ResourceBundle strings,
      Optional<RulePreset> current,
      Optional<RulePreset> defaultPreset,
      String defaultName,
      boolean handicap,
      Actions actions) {
    JPopupMenu menu = new JPopupMenu();
    for (RulePreset preset : RulePreset.values()) {
      JFontCheckBoxMenuItem item = new JFontCheckBoxMenuItem(strings.getString(preset.labelKey()));
      item.setSelected(current.isPresent() && current.get() == preset);
      item.addActionListener(event -> actions.apply(preset));
      menu.add(item);
    }
    if (handicap) {
      JFontMenuItem note = new JFontMenuItem(strings.getString("RulesQuickMenu.handicapKomi"));
      note.setEnabled(false);
      menu.add(note);
    }
    menu.add(BoardMenuStyle.separator());
    menu.add(defaultMenu(strings, defaultPreset, defaultName, actions));
    JFontMenuItem more = new JFontMenuItem(strings.getString("RulesQuickMenu.more"));
    more.addActionListener(event -> actions.openRulesDialog());
    menu.add(more);
    BoardMenuStyle.install(menu);
    return menu;
  }

  private static JFontMenu defaultMenu(
      ResourceBundle strings,
      Optional<RulePreset> defaultPreset,
      String defaultName,
      Actions actions) {
    JFontMenu menu =
        new JFontMenu(
            MessageFormat.format(strings.getString("RulesQuickMenu.defaultRules"), defaultName));
    JFontMenuItem note = new JFontMenuItem(strings.getString("RulesQuickMenu.defaultRulesNote"));
    note.setEnabled(false);
    menu.add(note);
    for (RulePreset preset : RulePreset.values()) {
      JFontCheckBoxMenuItem item = new JFontCheckBoxMenuItem(strings.getString(preset.labelKey()));
      item.setSelected(defaultPreset.isPresent() && defaultPreset.get() == preset);
      item.addActionListener(event -> actions.makeDefault(preset));
      menu.add(item);
    }
    BoardMenuStyle.install(menu.getPopupMenu());
    return menu;
  }
}
