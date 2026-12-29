package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.training.GrillGrade;
import featurecat.lizzie.training.GrillSession;
import featurecat.lizzie.training.GrillVerdict;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Random;
import org.junit.jupiter.api.Test;

class GrillQuipsTest {
  private static GrillSession.Award award(
      GrillVerdict verdict, boolean gameMove, boolean firstTry, int streak) {
    GrillGrade grade =
        new GrillGrade(
            "Q4", verdict, 0, 0, "Q4", verdict == GrillVerdict.PERFECT, gameMove, 800, false);
    return new GrillSession.Award(grade, 100, 0, streak, firstTry);
  }

  @Test
  void onlyTheAisOwnMoveIsCalledThat() {
    GrillGrade grade =
        new GrillGrade("R4", GrillVerdict.PERFECT, 0.4, 0.1, "Q4", false, false, 800, false);
    assertEquals(
        GrillQuips.Kind.GOOD,
        GrillQuips.kind(new GrillSession.Award(grade, 100, 0, 1, true), true),
        "\"That's the AI's move!\" next to a card that names another one");
  }

  @Test
  void eachAnswerGetsTheKindOfLineThatFitsIt() {
    assertEquals(
        GrillQuips.Kind.PERFECT,
        GrillQuips.kind(award(GrillVerdict.PERFECT, false, true, 1), true));
    assertEquals(
        GrillQuips.Kind.STREAK, GrillQuips.kind(award(GrillVerdict.GREAT, false, true, 3), true));
    assertEquals(
        GrillQuips.Kind.GOOD, GrillQuips.kind(award(GrillVerdict.PERFECT, false, false, 0), true));
    assertEquals(
        GrillQuips.Kind.CLOSER, GrillQuips.kind(award(GrillVerdict.BETTER, false, true, 0), true));
    assertEquals(
        GrillQuips.Kind.MISS, GrillQuips.kind(award(GrillVerdict.MISS, false, true, 0), true));
    assertEquals(
        GrillQuips.Kind.SAME, GrillQuips.kind(award(GrillVerdict.MISS, true, true, 0), true));
  }

  @Test
  void withRoastsOffMissesGetKindLines() {
    assertEquals(
        GrillQuips.Kind.MISS_KIND,
        GrillQuips.kind(award(GrillVerdict.MISS, false, true, 0), false));
    assertEquals(
        GrillQuips.Kind.SAME_KIND, GrillQuips.kind(award(GrillVerdict.MISS, true, true, 0), false));
    assertEquals(
        GrillQuips.Kind.PERFECT,
        GrillQuips.kind(award(GrillVerdict.PERFECT, false, true, 1), false),
        "praise stays");
  }

  @Test
  void theSameLineNeverComesTwiceInARow() {
    GrillQuips quips = new GrillQuips(kind -> null, new Random(1));
    String previous = null;
    for (int i = 0; i < 200; i++) {
      String line = quips.pick(GrillQuips.Kind.MISS);
      assertFalse(line.isBlank());
      assertNotEquals(previous, line, "pick " + i);
      previous = line;
    }
  }

  @Test
  void linesComeFromTheBundleSplitOnBars() {
    GrillQuips quips =
        new GrillQuips(kind -> kind == GrillQuips.Kind.GOOD ? " 好！| 妙 |好！" : null, new Random(2));
    assertEquals(List.of("好！", "妙"), quips.lines(GrillQuips.Kind.GOOD));
    assertEquals(
        quips.lines(GrillQuips.Kind.MISS),
        new GrillQuips(kind -> null, new Random(2)).lines(GrillQuips.Kind.MISS),
        "a missing key falls back to the English lines");
  }

  @Test
  void everyBundleHasSeveralLinesOfEachKind() throws Exception {
    for (String suffix :
        new String[] {"", "_en_US", "_zh_CN", "_zh_TW", "_zh_HK", "_ja_JP", "_ko", "_th_TH"}) {
      Properties bundle = new Properties();
      try (InputStream in =
          getClass().getResourceAsStream("/l10n/DisplayStrings" + suffix + ".properties")) {
        bundle.load(in);
      }
      Map<GrillQuips.Kind, String> fallback = GrillQuips.FALLBACK;
      for (GrillQuips.Kind kind : GrillQuips.Kind.values()) {
        String text = bundle.getProperty(kind.key);
        assertTrue(text != null, suffix + " has " + kind.key);
        List<String> lines = new GrillQuips(k -> text, new Random(0)).lines(kind);
        assertTrue(lines.size() >= 3, suffix + " " + kind + ": " + lines);
        assertTrue(fallback.containsKey(kind));
      }
    }
  }
}
