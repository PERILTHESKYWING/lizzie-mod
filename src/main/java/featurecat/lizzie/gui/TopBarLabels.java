package featurecat.lizzie.gui;

import featurecat.lizzie.AppLocale;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.Set;

/**
 * The names of the top toolbar's items in every language. The user's choice of items is kept by
 * their names on the screen, so after a change of language it has to be read in the old one.
 */
final class TopBarLabels {
  private TopBarLabels() {}

  /** The names of items in no {@link TopBarGroup} that the toolbar does not show by itself. */
  private static final List<String> OTHER_KEYS =
      List.of(
          "Accessibility.toolbarDetailsDescription",
          "Accessibility.markupLetter",
          "Accessibility.markupNumber",
          "Accessibility.markupCross",
          "Accessibility.markupSquare",
          "Accessibility.markupTriangle",
          "Accessibility.markupEraser",
          "Menu.btnMarkupClear.toolTipText",
          "Menu.drawPainting.toolTipText");

  /** The strings that name the items (see {@link TopBarCustomization#labelOf}). */
  static List<String> keys() {
    List<String> keys = new ArrayList<>();
    for (TopBarGroup group : TopBarGroup.values()) keys.addAll(group.keys);
    keys.addAll(OTHER_KEYS);
    keys.addAll(TopHeaderPanel.DEFAULT_SHOWN_KEYS);
    keys.addAll(TopHeaderPanel.LATER_DEFAULT_KEYS);
    return keys;
  }

  /**
   * {@code labels} in the language of {@code current}: read in the language that knows most of
   * them, the current one first. Names that no language knows stay as they are.
   */
  static Set<String> in(ResourceBundle current, Set<String> labels) {
    Map<String, List<String>> best = keysByLabel(current);
    long most = known(best, labels);
    if (most == labels.size()) return new LinkedHashSet<>(labels);
    for (AppLocale locale : AppLocale.values()) {
      Map<String, List<String>> keys = keysByLabel(locale.loadBundle());
      long count = known(keys, labels);
      if (count > most) {
        most = count;
        best = keys;
      }
      if (most == labels.size()) break;
    }
    Set<String> translated = new LinkedHashSet<>();
    for (String label : labels) {
      List<String> keys = best.get(label);
      if (keys == null) translated.add(label);
      else for (String key : keys) translated.add(name(current, key));
    }
    return translated;
  }

  private static long known(Map<String, List<String>> keysByLabel, Set<String> labels) {
    return labels.stream().filter(keysByLabel::containsKey).count();
  }

  /** In some languages two items have the same name: such a name is about both. */
  private static Map<String, List<String>> keysByLabel(ResourceBundle bundle) {
    Map<String, List<String>> keys = new HashMap<>();
    for (String key : keys())
      keys.computeIfAbsent(name(bundle, key), name -> new ArrayList<>()).add(key);
    return keys;
  }

  private static String name(ResourceBundle bundle, String key) {
    return TopBarCustomization.clean(bundle.getString(key));
  }
}
