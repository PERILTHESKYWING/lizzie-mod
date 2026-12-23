package featurecat.lizzie.gui;

import featurecat.lizzie.Lizzie;
import java.text.MessageFormat;
import java.util.MissingResourceException;
import java.util.ResourceBundle;

/** The words of the study tools in the language of the app. */
final class StudyTexts {
  private static final ResourceBundle ENGLISH =
      ResourceBundle.getBundle("l10n.DisplayStrings", java.util.Locale.ROOT);

  private StudyTexts() {}

  static String get(String key) {
    ResourceBundle bundle = Lizzie.resourceBundle == null ? ENGLISH : Lizzie.resourceBundle;
    try {
      return bundle.getString(key);
    } catch (MissingResourceException e) {
      return key;
    }
  }

  static String get(String key, Object... values) {
    return MessageFormat.format(get(key), values);
  }
}
