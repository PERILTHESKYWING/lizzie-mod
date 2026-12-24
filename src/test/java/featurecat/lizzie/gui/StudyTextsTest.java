package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalDate;
import java.time.format.FormatStyle;
import java.util.Locale;
import org.junit.jupiter.api.Test;

class StudyTextsTest {
  private static String day(String language, FormatStyle style) {
    return StudyTexts.day(LocalDate.of(2026, 12, 9), style, false, Locale.forLanguageTag(language));
  }

  @Test
  void aDayWithoutItsYearReadsAsTheLanguageWritesIt() {
    assertEquals("December 9", day("en-US", FormatStyle.LONG));
    assertEquals("Dec 9", day("en-US", FormatStyle.MEDIUM));
    assertEquals("12\u67089\u65e5", day("zh-CN", FormatStyle.LONG));
    assertEquals("12\u67089\u65e5", day("zh-TW", FormatStyle.LONG));
    assertEquals("12\u67089\u65e5", day("ja-JP", FormatStyle.LONG));
    assertEquals("12\uc6d4 9\uc77c", day("ko", FormatStyle.LONG));
    assertEquals("9 \u0e18\u0e31\u0e19\u0e27\u0e32\u0e04\u0e21", day("th-TH", FormatStyle.LONG));
  }

  @Test
  void theYearStaysWhenItIsAskedFor() {
    assertEquals(
        "Dec 9, 2026",
        StudyTexts.day(LocalDate.of(2026, 12, 9), FormatStyle.MEDIUM, true, Locale.US));
  }
}
