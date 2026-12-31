package featurecat.lizzie.gui;

import featurecat.lizzie.house.House;
import featurecat.lizzie.progress.Progress;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.time.YearMonth;
import java.util.function.Consumer;
import javax.swing.JComponent;

/** The list on the left: who it is about, and every page with the one figure it is opened for. */
final class ProgressNav extends JComponent {
  enum Place {
    OVERVIEW,
    GAMES,
    TITLES,
    FEATS,
    GRAPHS,
    MONTH,
    PLAYERS,
    HOUSES,
    WALL
  }

  static final int WIDTH = 276;
  private static final int HEAD = 118;
  private static final int ROW = 54;

  /** How low a row gets before the last ones are cut off. */
  private static final int LEAST_ROW = 44;

  /** Where the player's name begins, beside the crest of their title. */
  private static final int NAME = 100;

  private final ProgressTexts texts;
  private final Consumer<Place> go;
  private final Runnable who;
  private Progress data;
  private Place chosen = Place.OVERVIEW;
  private int hover = -1;
  private boolean fresh;
  private int people = -1;

  /** The player's house, or null. */
  private House house;

  private int games = -1;

  /** The player's name while there are no figures, "" when nobody is picked. */
  private String unknown = "";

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
            else if (row >= 0) go.accept(Place.values()[row]);
          }
        };
    addMouseListener(mice);
    addMouseMotionListener(mice);
  }

  private int rowAt(int y) {
    if (y < HEAD) return 99;
    int row = (y - HEAD) / row();
    return row < Place.values().length ? row : -1;
  }

  /** The height of a row: in a low window they stand closer. */
  private int row() {
    int room = (getHeight() - HEAD) / Place.values().length;
    return Math.max(LEAST_ROW, Math.min(ROW, room));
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

  /** There are no figures: nobody is picked, or no game of theirs is graded. */
  void nobody(String name) {
    data = null;
    unknown = name;
    repaint();
  }

  /** How many players the library has. */
  void people(int count) {
    people = count;
    repaint();
  }

  void house(House its) {
    house = its;
    repaint();
  }

  /** How many games the player has here. */
  void games(int count) {
    games = count;
    repaint();
  }

  /** Whether achievements wait on their page to be looked at. */
  void fresh(boolean waiting) {
    fresh = waiting;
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
    if (place == Place.PLAYERS) return people < 0 ? "" : texts.count(people);
    if (place == Place.GAMES) return games < 0 ? "" : texts.count(games);
    if (place == Place.HOUSES) {
      return house == null ? "" : texts.get(HouseCrest.key(house) + ".short");
    }
    if (data == null) return "";
    return switch (place) {
      case OVERVIEW -> ProgressTexts.number(data.level());
      case TITLES -> texts.count(data.ledger().points());
      case FEATS -> Integer.toString(data.ledger().badges());
      case GRAPHS -> "";
      case MONTH ->
          texts.monthName(
              data.months().isEmpty() ? YearMonth.from(data.today()) : data.months().get(0));
      case GAMES, PLAYERS, HOUSES -> "";
      case WALL -> texts.place(ProgressWallPage.place(data.wall()));
    };
  }

  private static void head(Graphics2D g, String name, String under, int w) {
    double room = w - NAME - 16;
    double y = under.isEmpty() ? 67 : 56;
    ProgressStyle.fitted(g, name, true, ProgressStyle.HEAD, ProgressStyle.SIDE_TEXT, NAME, y, room);
    ProgressStyle.fitted(
        g, under, false, ProgressStyle.BODY, ProgressStyle.SIDE_MUTED, NAME, 82, room);
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      StudyUi.smooth(g);
      int w = getWidth();
      if (hover == 99) {
        g.setColor(ProgressStyle.SIDE_OVER);
        g.fill(new RoundRectangle2D.Double(10, 12, w - 20, HEAD - 24, 20, 20));
      }
      if (data != null) {
        ProgressPins.crest(g, data.ledger().title(), true, 16, 23, 72);
        head(g, data.name(), texts.level(data.level()), w);
      } else {
        ProgressArt.nobody(g, 52, 59, 26);
        if (unknown.isEmpty()) head(g, texts.get("who.title"), "", w);
        else head(g, unknown, "", w);
      }
      int y = HEAD;
      int row = row();
      for (Place place : Place.values()) {
        boolean on = place == chosen;
        if (on || hover == place.ordinal()) {
          g.setColor(on ? ProgressStyle.SIDE_ON : ProgressStyle.SIDE_OVER);
          g.fill(new RoundRectangle2D.Double(10, y + 3, w - 20, row - 6, 20, 20));
        }
        ProgressArt.sign(g, place, 41, y + row / 2.0);
        ProgressStyle.text(
            g,
            texts.get("page." + place.name().toLowerCase(java.util.Locale.ROOT)),
            true,
            ProgressStyle.BODY + 1,
            ProgressStyle.SIDE_TEXT,
            70,
            y + row / 2.0 + 6.5);
        ProgressStyle.right(
            g,
            value(place),
            true,
            ProgressStyle.BODY,
            on ? ProgressStyle.SIDE_TEXT : ProgressStyle.SIDE_MUTED,
            w - 26,
            y + row / 2.0 + 6.5);
        if (fresh && place == Place.FEATS && !on) {
          g.setColor(ProgressStyle.GOLD);
          g.fill(new Ellipse2D.Double(49, y + 8, 12, 12));
        }
        y += row;
      }
    } finally {
      g.dispose();
    }
  }
}
