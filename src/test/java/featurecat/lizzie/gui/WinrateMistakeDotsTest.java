package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Config;
import featurecat.lizzie.analysis.MoveRankDefinition.Rank;
import featurecat.lizzie.analysis.MoveRankEvaluationMode;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

class WinrateMistakeDotsTest {
  private static final int Y = 40;

  @Test
  void blackWinrateReadsTheSideToPlay() {
    assertEquals(60, WinrateMistakeDots.blackWinrate(data(true, 60, true)));
    assertEquals(60, WinrateMistakeDots.blackWinrate(data(false, 60, true)));
    assertTrue(Double.isNaN(WinrateMistakeDots.blackWinrate(data(true, 60, false))));
    assertTrue(Double.isNaN(WinrateMistakeDots.blackWinrate(null)));
  }

  @Test
  void theLossCountsForThePlayerWhoMoved() throws Exception {
    Config config = config(MoveRankEvaluationMode.WINRATE);
    BoardData blackToPlay = data(true, 60, true);
    BoardData afterBlackMoved = data(false, 30, true);
    assertEquals(
        Optional.of(Rank.BLUNDER), WinrateMistakeDots.rank(blackToPlay, afterBlackMoved, config));

    BoardData whiteToPlay = data(false, 60, true);
    BoardData afterWhiteMoved = data(true, 30, true);
    assertEquals(
        Optional.of(Rank.BEST),
        WinrateMistakeDots.rank(whiteToPlay, afterWhiteMoved, config),
        "Black's winrate falling is White's gain");
    assertEquals(
        Optional.empty(),
        WinrateMistakeDots.rank(data(true, 60, false), afterBlackMoved, config),
        "no rank without analysis");
  }

  @Test
  void theScoreLossIsUsedWhenBothPositionsHaveAScore() throws Exception {
    Config config = config(MoveRankEvaluationMode.SCORE);
    BoardData before = data(true, 50, true);
    before.isKataData = true;
    before.scoreMean = 5;
    BoardData after = data(false, 50, true);
    after.isKataData = true;
    after.scoreMean = 2;
    assertEquals(Optional.of(Rank.MISTAKE), WinrateMistakeDots.rank(before, after, config));
  }

  @Test
  void worseMovesGetBiggerDots() {
    assertTrue(WinrateMistakeDots.radius(Rank.BLUNDER) > WinrateMistakeDots.radius(Rank.MISTAKE));
    assertTrue(
        WinrateMistakeDots.radius(Rank.MISTAKE) > WinrateMistakeDots.radius(Rank.INACCURACY));
    assertTrue(WinrateMistakeDots.radius(Rank.INACCURACY) > 0);
    assertEquals(0, WinrateMistakeDots.radius(Rank.NORMAL));
    assertEquals(0, WinrateMistakeDots.radius(Rank.BEST));
  }

  @Test
  void dotsMarkMistakesInEitherPointOrder() throws Exception {
    // Black blunders (60 -> 30), White plays fine, Black makes an inaccuracy (32 -> 22).
    List<WinrateGraph.GraphPoint> points = chain(60, 30, 32, 22);
    Config config = config(MoveRankEvaluationMode.WINRATE);
    for (boolean reversed : new boolean[] {false, true}) {
      List<WinrateGraph.GraphPoint> ordered = new ArrayList<>(points);
      if (reversed) Collections.reverse(ordered);
      BufferedImage image = paint(ordered, config, null, List.of());
      assertEquals(0, alphaAt(image, points.get(0)), "the first position has no move");
      assertEquals(Rank.BLUNDER.color(false).getRGB(), image.getRGB(points.get(1).x, Y));
      assertEquals(0, alphaAt(image, points.get(2)), "a good move gets no dot");
      assertTrue(alphaAt(image, points.get(3)) > 0, "inaccuracy, reversed=" + reversed);
    }
  }

  @Test
  void noDotAtTheCurrentMoveOrUnderALabel() throws Exception {
    List<WinrateGraph.GraphPoint> points = chain(60, 30, 32, 22);
    Rectangle label = new Rectangle(points.get(3).x - 5, Y - 14, 30, 12);
    BufferedImage image =
        paint(points, config(MoveRankEvaluationMode.WINRATE), points.get(1).node, List.of(label));
    assertEquals(0, alphaAt(image, points.get(1)), "the current-move marker sits there");
    assertEquals(0, alphaAt(image, points.get(3)), "the value label stays readable");
    assertTrue(WinrateMistakeDots.underLabel(points.get(3), List.of(label)));
    assertFalse(WinrateMistakeDots.underLabel(points.get(1), List.of(label)));
  }

  @Test
  void manyInaccuraciesLeaveOnlyMistakesAndBlunders() throws Exception {
    List<Double> blackWinrates = new ArrayList<>();
    double winrate = 95;
    blackWinrates.add(winrate);
    for (int i = 0; i <= WinrateMistakeDots.MAX_INACCURACY_DOTS; i++) {
      winrate -= 8; // Black's inaccuracy
      blackWinrates.add(winrate);
      blackWinrates.add(winrate); // White keeps it
    }
    blackWinrates.add(winrate - 14); // Black's mistake
    List<WinrateGraph.GraphPoint> points =
        chain(blackWinrates.stream().mapToDouble(Double::doubleValue).toArray());
    BufferedImage image = paint(points, config(MoveRankEvaluationMode.WINRATE), null, List.of());
    assertEquals(0, alphaAt(image, points.get(1)), "inaccuracies hidden");
    assertTrue(alphaAt(image, points.get(points.size() - 1)) > 0, "the mistake still shows");
  }

  private static List<WinrateGraph.GraphPoint> chain(double... blackWinrates) {
    List<WinrateGraph.GraphPoint> points = new ArrayList<>();
    BoardHistoryNode previous = null;
    for (int i = 0; i < blackWinrates.length; i++) {
      boolean blackToPlay = i % 2 == 0;
      BoardHistoryNode node = new BoardHistoryNode(data(blackToPlay, blackWinrates[i], true));
      if (previous != null) previous.add(node);
      points.add(new WinrateGraph.GraphPoint(node, 20 + i * 20, Y));
      previous = node;
    }
    return points;
  }

  private static BoardData data(boolean blackToPlay, double blackWinrate, boolean analysed) {
    BoardData data = BoardData.empty(19, 19);
    data.blackToPlay = blackToPlay;
    data.winrate = blackToPlay ? blackWinrate : 100 - blackWinrate;
    if (analysed) data.setPlayouts(100);
    return data;
  }

  private static BufferedImage paint(
      List<WinrateGraph.GraphPoint> points,
      Config config,
      Object currentNode,
      List<Rectangle> labels) {
    BufferedImage image = new BufferedImage(500, 80, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = image.createGraphics();
    try {
      WinrateMistakeDots.paint(g, points, config, currentNode, labels);
    } finally {
      g.dispose();
    }
    return image;
  }

  private static int alphaAt(BufferedImage image, WinrateGraph.GraphPoint point) {
    return image.getRGB(point.x, point.y) >>> 24;
  }

  private static Config config(MoveRankEvaluationMode mode) throws Exception {
    Field field = Unsafe.class.getDeclaredField("theUnsafe");
    field.setAccessible(true);
    Config config = (Config) ((Unsafe) field.get(null)).allocateInstance(Config.class);
    config.moveRankEvaluationMode = mode;
    config.useWinLossInMoveRank = mode.usesWinrate();
    config.useScoreLossInMoveRank = mode.usesScore();
    config.winLossThreshold1 = -1;
    config.winLossThreshold2 = -3;
    config.winLossThreshold3 = -6;
    config.winLossThreshold4 = -12;
    config.winLossThreshold5 = -24;
    config.scoreLossThreshold1 = -0.5;
    config.scoreLossThreshold2 = -1.5;
    config.scoreLossThreshold3 = -3;
    config.scoreLossThreshold4 = -6;
    config.scoreLossThreshold5 = -12;
    return config;
  }
}
