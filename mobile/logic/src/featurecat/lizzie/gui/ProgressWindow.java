package featurecat.lizzie.gui;

/** The desktop's window, of which the phone's pages only know the words. */
final class ProgressWindow {
  private ProgressWindow() {}

  static String words(ProgressTexts texts, ProgressFeed.Status status) {
    return status.words();
  }
}
