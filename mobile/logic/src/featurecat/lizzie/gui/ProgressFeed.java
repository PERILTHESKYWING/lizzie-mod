package featurecat.lizzie.gui;

/** On the phone the library is read and graded by the computer; this is what it says of that. */
final class ProgressFeed {
  private ProgressFeed() {}

  record Status(boolean busy, String words) {
    static final Status READING = new Status(false, "");
  }
}
