package featurecat.lizzie.gui;

import featurecat.lizzie.progress.Progress;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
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

  /** Where the player's name begins, beside their league's crest. */
  private static final int NAME = 100;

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
        yield texts.place(at);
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
      if (data == null) return;
      if (hover == 99) {
        g.setColor(ProgressStyle.SIDE_OVER);
        g.fill(new RoundRectangle2D.Double(10, 12, w - 20, HEAD - 24, 20, 20));
      }
      ProgressPins.crest(g, data.week().week().league(), true, 16, 23, 72);
      ProgressStyle.fitted(
          g,
          data.name(),
          true,
          ProgressStyle.HEAD,
          ProgressStyle.SIDE_TEXT,
          NAME,
          56,
          w - NAME - 16);
      ProgressStyle.fitted(
          g,
          texts.level(data.level()),
          false,
          ProgressStyle.BODY,
          ProgressStyle.SIDE_MUTED,
          NAME,
          82,
          w - NAME - 16);
      int y = HEAD;
      for (Place place : Place.values()) {
        boolean on = place == chosen;
        if (on || hover == place.ordinal()) {
          g.setColor(on ? ProgressStyle.SIDE_ON : ProgressStyle.SIDE_OVER);
          g.fill(new RoundRectangle2D.Double(10, y + 3, w - 20, ROW - 6, 20, 20));
        }
        ProgressArt.sign(g, place, 41, y + ROW / 2.0);
        ProgressStyle.text(
            g,
            texts.get("page." + place.name().toLowerCase(java.util.Locale.ROOT)),
            true,
            ProgressStyle.BODY + 1,
            ProgressStyle.SIDE_TEXT,
            70,
            y + ROW / 2.0 + 6.5);
        ProgressStyle.right(
            g,
            value(place),
            true,
            ProgressStyle.BODY,
            on ? ProgressStyle.SIDE_TEXT : ProgressStyle.SIDE_MUTED,
            w - 26,
            y + ROW / 2.0 + 6.5);
        y += ROW;
      }
    } finally {
      g.dispose();
    }
  }
}
