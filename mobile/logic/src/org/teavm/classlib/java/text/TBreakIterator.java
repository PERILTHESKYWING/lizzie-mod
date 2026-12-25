package org.teavm.classlib.java.text;

import java.util.Locale;

/**
 * Where a line of text may end: after a space or a hyphen, and beside a Chinese character unless a
 * mark follows that belongs to it. {@code java.text.BreakIterator} is missing in TeaVM's library.
 */
public final class TBreakIterator {
  public static final int DONE = -1;

  /** Marks that never begin a line. */
  private static final String CLOSING =
      ",.;:!?)]}%\u2019\u201d\u3001\u3002\uff0c\uff01\uff1f\uff1a\uff1b\uff09";

  private String text = "";
  private int at;

  private TBreakIterator() {}

  public static TBreakIterator getLineInstance(Locale locale) {
    return new TBreakIterator();
  }

  public void setText(String text) {
    this.text = text;
    at = 0;
  }

  public int next() {
    if (at >= text.length()) return DONE;
    at++;
    while (at < text.length() && !breaks(text.charAt(at - 1), text.charAt(at))) at++;
    return at;
  }

  private static boolean breaks(char before, char after) {
    if (after == ' ' || CLOSING.indexOf(after) >= 0) return false;
    return before == ' ' || before == '-' || wide(before) || wide(after);
  }

  private static boolean wide(char c) {
    return c >= 0x2E80 && c < 0xD800 || c >= 0xF900 && c < 0xFB00;
  }
}
