package featurecat.lizzie.gui;

import featurecat.lizzie.progress.Progress;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.time.YearMonth;
import java.util.function.Consumer;
import javax.swing.JComponent;

/** The list on the left: who it is about, and every page with the one figure it is opened for. */
final class ProgressNav extends JComponent {
  enum Place {
    LEVEL,
    LEAGUE,
    WALL,
    AVERAGES,
    MONTH,
    SEALS
  }

  static final int WIDTH = 276;
  private static final int HEAD = 118;
  private static final int ROW = 58;

  private final ProgressTexts texts;
  private final Consumer<Place> go;
  private final Runnable who;
  private Progress data;
  private Place chosen = Place.LEVEL;
  private int hover = -1;

  ProgressNav(ProgressTexts texts, Consumer<Place> go, Runnable who) {
    this.texts = texts;
    this.go = go;
    this.who = who;
    MouseAdapter mice =
        new MouseAdapter() {
          @Override
          public void mouseMoved(MouseEvent e) {
            hover(rowAt(e.getY()));
          }

          @Override
          public void mouseExited(MouseEvent e) {
            hover(-1);
          }

          @Override
          public void mousePressed(MouseEvent e) {
            int row = rowAt(e.getY());
            if (row == 99) who.run();
            else if (row >= 0 && data != null) go.accept(Place.values()[row]);
          }
        };
    addMouseListener(mice);
    addMouseMotionListener(mice);
  }

  private int rowAt(int y) {
    if (y < HEAD) return 99;
    int row = (y - HEAD) / ROW;
    return row < Place.values().length ? row : -1;
  }

  private void hover(int row) {
    if (hover == row) return;
    hover = row;
    setCursor(Cursor.getPredefinedCursor(row >= 0 ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
    setToolTipText(row == 99 ? texts.get("who.change") : null);
    repaint();
  }

  void show(Progress progress) {
    data = progress;
    repaint();
  }

  void choose(Place place) {
    chosen = place;
    repaint();
  }

  @Override
  public Dimension getPreferredSize() {
    return new Dimension(WIDTH, HEAD + ROW * Place.values().length);
  }

  /** The figure at the end of a row. */
  private String value(Place place) {
    if (data == null) return "";
    return switch (place) {
      case LEVEL -> ProgressTexts.number(data.level());
      case LEAGUE -> data.week().games() == 0 ? "-" : texts.place(data.week().place());
      case WALL -> {
        int at = 1;
        for (Progress.Plate p : data.wall()) {
          if (p.me()) break;
          at++;
        }
        yield texts.format("of", at, data.wall().size());
      }
      case AVERAGES -> "";
      case MONTH ->
          texts.monthName(
              data.months().isEmpty() ? YearMonth.from(data.today()) : data.months().get(0));
      case SEALS -> Integer.toString(data.stamps().size());
    };
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      StudyUi.smooth(g);
      int w = getWidth();
      g.setColor(ProgressStyle.SIDE);
      g.fillRect(0, 0, w, getHeight());
      if (data == null) return;
      // the player's own plate, with the grade they stand at
      ProgressPlates.paint(
          g,
          ProgressWallPage.gradeWords(ProgressWallPage.grade(data.level())),
          data.me().hashCode(),
          24,
          18,
          38,
          HEAD - 36,
          ProgressPlates.Kind.PLAYER);
      ProgressStyle.fitted(
          g, data.name(), true, ProgressStyle.HEAD, ProgressStyle.TEXT, 80, 56, w - 80 - 16);
      ProgressStyle.fitted(
          g,
          texts.level(data.level()),
          false,
          ProgressStyle.BODY,
          hover == 99 ? ProgressStyle.TEXT : ProgressStyle.MUTED,
          80,
          84,
          w - 80 - 16);
      int y = HEAD;
      for (Place place : Place.values()) {
        boolean on = place == chosen;
        if (on || hover == place.ordinal()) {
          g.setColor(on ? ProgressStyle.GROUND : new Color(0x24, 0x21, 0x1E));
          g.fillRect(0, y, w, ROW);
        }
        if (on) {
          g.setColor(ProgressStyle.WOOD);
          g.fillRect(0, y, 4, ROW);
        }
        Color c = on ? ProgressStyle.TEXT : new Color(0xD8, 0xD2, 0xC7);
        icon(g, place, 26, y + ROW / 2.0, on ? ProgressStyle.WOOD : ProgressStyle.MUTED);
        ProgressStyle.text(
            g,
            texts.get("page." + place.name().toLowerCase(java.util.Locale.ROOT)),
            true,
            ProgressStyle.BODY + 1,
            c,
            64,
            y + ROW / 2.0 + 6.5);
        ProgressStyle.right(
            g, value(place), true, ProgressStyle.BODY, c, w - 22, y + ROW / 2.0 + 6.5);
        y += ROW;
      }
    } finally {
      g.dispose();
    }
  }

  /** The page's sign, drawn with one pen in a square of 26. */
  private static void icon(Graphics2D g, Place place, double x, double cy, Color c) {
    g.setColor(c);
    g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    double y = cy - 11;
    switch (place) {
      case LEVEL -> {
        Path2D.Double p = new Path2D.Double();
        p.moveTo(x, y + 20);
        p.lineTo(x + 8, y + 7);
        p.lineTo(x + 12.5, y + 13.5);
        p.lineTo(x + 16.5, y + 2);
        p.lineTo(x + 24, y + 20);
        p.closePath();
        g.fill(p);
        g.draw(p);
      }
      case LEAGUE -> {
        g.fill(new RoundRectangle2D.Double(x + 8.5, y + 1, 7.5, 20, 2, 2));
        g.fill(new RoundRectangle2D.Double(x, y + 8, 7, 13, 2, 2));
        g.fill(new RoundRectangle2D.Double(x + 17.5, y + 12, 7, 9, 2, 2));
      }
      case WALL -> {
        g.draw(new Line2D.Double(x, y + 1.5, x + 24, y + 1.5));
        for (int i = 0; i < 3; i++) {
          g.fill(new RoundRectangle2D.Double(x + 1.5 + i * 8, y + 5, 5.5, 17, 1.5, 1.5));
        }
      }
      case AVERAGES -> {
        g.fill(new RoundRectangle2D.Double(x, y + 2, 24, 4.6, 2, 2));
        g.fill(new RoundRectangle2D.Double(x, y + 9.2, 15, 4.6, 2, 2));
        g.fill(new RoundRectangle2D.Double(x, y + 16.4, 19, 4.6, 2, 2));
      }
      case MONTH -> {
        // the moon, three days old
        java.awt.geom.Area moon = new java.awt.geom.Area(new Ellipse2D.Double(x + 1, y, 22, 22));
        moon.subtract(new java.awt.geom.Area(new Ellipse2D.Double(x - 5, y - 3, 21, 21)));
        g.fill(moon);
      }
      case SEALS -> {
        g.draw(new RoundRectangle2D.Double(x + 1.5, y + 1, 20, 20, 4, 4));
        g.fill(new Rectangle2D.Double(x + 6.5, y + 6, 4, 10));
        g.fill(new Rectangle2D.Double(x + 12.5, y + 6, 4, 10));
      }
    }
  }
}
