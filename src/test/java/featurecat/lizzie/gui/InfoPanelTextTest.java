package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.font.TextAttribute;
import java.awt.image.BufferedImage;
import java.util.Locale;
import java.util.ResourceBundle;
import org.junit.jupiter.api.Test;

class InfoPanelTextTest {
  private static final ResourceBundle CHINESE =
      ResourceBundle.getBundle("l10n.DisplayStrings", Locale.SIMPLIFIED_CHINESE);
  private static final ResourceBundle ENGLISH =
      ResourceBundle.getBundle("l10n.DisplayStrings", Locale.US);

  @Test
  void figuresCarryTheirNamesWithoutColons() {
    assertEquals("提子 4", InfoPanelText.captures(CHINESE, 4));
    assertEquals("吻合度 54.4", InfoPanelText.accuracy(CHINESE, 54.36));
    assertEquals("贴目 7.5", InfoPanelText.komi(CHINESE, 7.5));
    assertEquals("Captures 4", InfoPanelText.captures(ENGLISH, 4));
    assertEquals("Accuracy 54.4", InfoPanelText.accuracy(ENGLISH, 54.36));
    assertEquals("Komi 7.5", InfoPanelText.komi(ENGLISH, 7.5));
  }

  @Test
  void komiDropsTrailingZerosButKeepsQuarters() {
    assertEquals("贴目 7", InfoPanelText.komi(CHINESE, 7.0));
    assertEquals("贴目 6.25", InfoPanelText.komi(CHINESE, 6.25));
    assertEquals("贴目 0", InfoPanelText.komi(CHINESE, 0));
    assertEquals("贴目 -6.5", InfoPanelText.komi(CHINESE, -6.5));
  }

  @Test
  void sideToMoveIsSpelledOut() {
    assertEquals("黑走", InfoPanelText.turn(CHINESE, true));
    assertEquals("白走", InfoPanelText.turn(CHINESE, false));
    assertEquals("White to play", InfoPanelText.turn(ENGLISH, false));
  }

  @Test
  void statusDotKeepsItsColourAndTheSideToMoveFollowsIt() {
    Font font = new Font(Font.SANS_SERIF, Font.PLAIN, 14);
    BufferedImage withTurn = render(font, true, "白走");
    BufferedImage dotOnly = render(font, false, null);

    int dotX = leftmostPainted(withTurn);
    assertEquals(Color.GREEN.getRGB(), withTurn.getRGB(dotX + 5, 20), "analysing is green");
    assertTrue(paintedRight(withTurn, dotX + 12), "the side to move follows the dot");
    assertEquals(Color.RED.getRGB(), dotOnly.getRGB(leftmostPainted(dotOnly) + 5, 20));
    assertFalse(paintedRight(dotOnly, leftmostPainted(dotOnly) + 12), "only the dot when narrow");
  }

  @Test
  void theRulesCaptionShrinksToStayBetweenTheStonesAndKeepsKerning() {
    Graphics2D g = new BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB).createGraphics();
    Font panel = new Font(Font.SANS_SERIF, Font.PLAIN, 17);

    Font roomy = InfoPanelText.captionFont(g, panel, "中国规则2027", 400, 30);
    assertEquals(17, roomy.getSize());
    assertEquals(TextAttribute.KERNING_ON, roomy.getAttributes().get(TextAttribute.KERNING));

    String caption = "2027, tie to 1st pass";
    int room = 300 / 2 - 34 - 8;
    assertTrue(g.getFontMetrics(panel).stringWidth(caption) > room);
    Font fitted = InfoPanelText.captionFont(g, panel, caption, 300, 34);
    assertTrue(fitted.getSize2D() < 17f);
    assertTrue(
        g.getFontMetrics(fitted).stringWidth(caption) <= room,
        "clear of the larger stone on both sides");

    assertEquals(9f, InfoPanelText.captionFont(g, panel, caption, 60, 15).getSize2D());
    g.dispose();
  }

  @Test
  void theSideToMoveShrinksToItsRoomAndIsLeftOutWhenItCannotFit() {
    Font font = new Font(Font.SANS_SERIF, Font.PLAIN, 14);
    String turn = InfoPanelText.turn(ENGLISH, true);
    int roomy = paintedWidth(drawTurn(font, turn, 400));
    assertTrue(roomy > 60, "fits as it is: " + roomy);

    int tight = roomy * 5 / 6;
    int shrunk = paintedWidth(drawTurn(font, turn, tight));
    assertTrue(shrunk <= tight + 1, "set smaller to fit " + tight + ": " + shrunk);
    assertTrue(shrunk > 30, "still spelled out: " + shrunk);

    BufferedImage dotOnly = drawTurn(font, turn, 24);
    assertTrue(paintedWidth(dotOnly) <= 11, "only the dot when even 10 pt is too wide");
    int dotLeft = leftmostPainted(dotOnly);
    assertEquals(200, dotLeft + 5, 1, "the lone dot is centred");
  }

  @Test
  void theSideToMoveSitsUnderTheMoveNumberAboveTheAccuracyRow() {
    Graphics2D g = new BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB).createGraphics();
    // Liberation Sans has Arial's metrics; IPAGothic is a CJK font with tall ones, like the
    // fonts Windows uses for SansSerif and Chinese UIs. Missing families fall back to Dialog.
    String[] families = {Font.SANS_SERIF, Font.DIALOG, "Liberation Sans", "IPAGothic"};
    for (String family : families) {
      for (int height : new int[] {50, 64, 80, 100, 130, 180, 240}) {
        String size = family + " " + height;
        // The full panel's sizes (LizzieFrame.drawCaptured) in a panel at least twice as wide.
        int stonesBand = height / 3 * 3 / 2;
        FontMetrics number =
            g.getFontMetrics(new Font(family, Font.PLAIN, (int) Math.max(11f, height * .18f)));
        FontMetrics turn =
            g.getFontMetrics(new Font(family, Font.PLAIN, (int) Math.max(11f, height * .13f)));
        FontMetrics accuracy =
            g.getFontMetrics(new Font(family, Font.PLAIN, Math.min(18, height / 5)));

        InfoPanelText.MiddleLines lines =
            InfoPanelText.MiddleLines.centredOn(0, stonesBand, number, turn);

        if (height >= 80) {
          assertEquals("黑走", lines.fitting("黑走"), size + ": both lines fit between the stones");
        }
        if (!lines.turnFits()) {
          assertEquals(null, lines.fitting("黑走"), size + ": else only the dot is drawn");
          continue;
        }
        int numberTop = lines.captionBaseline() - (number.getAscent() - number.getDescent());
        int turnHalf = (turn.getAscent() - turn.getDescent()) / 2;
        int turnTop = lines.turnCenterY() - turnHalf;
        int turnBottom = lines.turnCenterY() + turnHalf + turn.getDescent();
        int accuracyTop = height * 19 / 32 - (accuracy.getAscent() - accuracy.getDescent()) / 2;
        assertTrue(numberTop >= 0, size + ": the number stays in the panel");
        assertTrue(turnTop > lines.captionBaseline(), size + ": the side to move is under it");
        assertTrue(turnBottom <= stonesBand + 1, size + ": it ends with the stones");
        assertTrue(
            turnBottom < accuracyTop,
            size + ": clear of the accuracy row, " + turnBottom + " < " + accuracyTop);
        int middle = (numberTop + turnTop + 2 * turnHalf) / 2;
        boolean centred = Math.abs(middle - stonesBand / 2) <= 2;
        boolean liftedForDescenders = turnBottom >= stonesBand - 1;
        assertTrue(centred || liftedForDescenders, size + ": centred on the stones, " + middle);
      }
    }
    FontMetrics eleven = g.getFontMetrics(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
    InfoPanelText.MiddleLines cramped = InfoPanelText.MiddleLines.centredOn(0, 19, eleven, eleven);
    assertFalse(cramped.turnFits(), "a 40 px panel's stones are too small for both lines");
    assertEquals(null, cramped.fitting("Black to play"), "so only the dot is drawn");
    g.dispose();
  }

  private static BufferedImage drawTurn(Font font, String turn, int room) {
    BufferedImage image = new BufferedImage(400, 40, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = image.createGraphics();
    InfoPanelText.drawStatusAndTurn(g, font, 200, 20, 10, true, turn, room);
    g.dispose();
    return image;
  }

  private static int paintedWidth(BufferedImage image) {
    int left = Integer.MAX_VALUE;
    int right = -1;
    for (int x = 0; x < image.getWidth(); x++) {
      for (int y = 0; y < image.getHeight(); y++) {
        if ((image.getRGB(x, y) >>> 24) > 0) {
          left = Math.min(left, x);
          right = Math.max(right, x);
        }
      }
    }
    return right < 0 ? 0 : right - left + 1;
  }

  private static BufferedImage render(Font font, boolean analysing, String turn) {
    BufferedImage image = new BufferedImage(120, 40, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = image.createGraphics();
    InfoPanelText.drawStatusAndTurn(g, font, 60, 20, 10, analysing, turn, 1000);
    g.dispose();
    return image;
  }

  private static int leftmostPainted(BufferedImage image) {
    for (int x = 0; x < image.getWidth(); x++) {
      if ((image.getRGB(x, 20) >>> 24) > 0) return x;
    }
    return -1;
  }

  private static boolean paintedRight(BufferedImage image, int fromX) {
    for (int x = fromX; x < image.getWidth(); x++) {
      for (int y = 0; y < image.getHeight(); y++) {
        if ((image.getRGB(x, y) >>> 24) > 0) return true;
      }
    }
    return false;
  }
}
