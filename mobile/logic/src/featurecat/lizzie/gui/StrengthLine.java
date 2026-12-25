package featurecat.lizzie.gui;

import featurecat.lizzie.rating.SkillModel;
import featurecat.lizzie.rating.SkillTrack;
import java.awt.BasicStroke;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;
import java.time.LocalDate;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;

/** The player's level from the first game to the last, over lines at whole ranks. */
final class StrengthLine extends StudyPart {
  private static final int LEFT = 62;
  private static final int FOOT = 26;

  private List<SkillTrack.Point> points = List.of();

  void show(SkillTrack track) {
    points = new ArrayList<>(track.points());
    describe(
        StudyTexts.get(
            "Strength.line",
            StrengthTool.level(points.get(0).hindsight()),
            StrengthTool.level(points.get(points.size() - 1).hindsight())));
    repaint();
  }

  @Override
  public Dimension getPreferredSize() {
    return new Dimension(300, 170);
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    if (points.size() < 2) return;
    double low = Double.MAX_VALUE;
    double high = -Double.MAX_VALUE;
    for (SkillTrack.Point p : points) {
      low = Math.min(low, p.hindsight());
      high = Math.max(high, p.hindsight());
    }
    int bottom = (int) Math.floor(low);
    int top = Math.max(bottom + 2, (int) Math.ceil(high));
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      StudyUi.smooth(g);
      double height = getHeight() - FOOT - 12;
      int step = (top - bottom + 3) / 4;
      g.setFont(StudyUi.font("1 dan", false, StudyUi.SMALL));
      FontMetrics metrics = g.getFontMetrics();
      for (int rank = bottom; rank <= top; rank += step) {
        double y = 8 + height * (top - rank) / (top - bottom);
        g.setColor(StudyUi.LINE);
        g.fillRect(LEFT, (int) Math.round(y), getWidth() - LEFT, 1);
        g.setColor(StudyUi.MUTED);
        g.drawString(whole(rank), 0f, StudyUi.baseline(metrics, (float) y));
      }
      Path2D line = new Path2D.Double();
      for (int i = 0; i < points.size(); i++) {
        double x = LEFT + 4 + (getWidth() - LEFT - 8.0) * i / (points.size() - 1);
        double y = 8 + height * (top - points.get(i).hindsight()) / (top - bottom);
        if (i == 0) line.moveTo(x, y);
        else line.lineTo(x, y);
      }
      g.setColor(StudyUi.WOOD);
      g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
      g.draw(line);
      g.setColor(StudyUi.MUTED);
      String first = day(points.get(0).day());
      String last = day(points.get(points.size() - 1).day());
      float base = getHeight() - 5f;
      g.drawString(first, (float) LEFT, base);
      if (!last.equals(first)) {
        g.drawString(last, (float) getWidth() - metrics.stringWidth(last), base);
      }
    } finally {
      g.dispose();
    }
  }

  private static String whole(int level) {
    String scale = level >= 10 ? "pro" : level >= 1 ? "dan" : "kyu";
    return StudyTexts.get("Progress.level." + scale, level >= 1 ? level : 2 - level);
  }

  private static String day(long day) {
    if (day == SkillModel.NO_DAY) return "";
    return StudyTexts.day(LocalDate.ofEpochDay(day), FormatStyle.MEDIUM, false);
  }
}
