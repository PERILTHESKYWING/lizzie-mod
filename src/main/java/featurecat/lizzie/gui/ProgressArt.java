package featurecat.lizzie.gui;

import featurecat.lizzie.progress.Averages;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.Arc2D;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.QuadCurve2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;

/** The small things drawn on the pages of the progress window, each in flat colours. */
final class ProgressArt {
  /** What a lantern of the last seven days says. */
  enum Lantern {
    /** Played or trained: it is lit. */
    LIT,
    /** The day off that keeps the row. */
    REST,
    /** Today, while nothing has been played. */
    WAITING,
    OUT
  }

  private static final Color RED = new Color(0xD8, 0x42, 0x2C);
  private static final Color DARK_RED = new Color(0xA8, 0x2C, 0x1C);
  private static final Color FLAME = new Color(0xFF, 0xD2, 0x6B);
  private static final Color FOX = new Color(0xE0, 0x7A, 0x2F);
  private static final Color BRASS = new Color(0xB9, 0x84, 0x26);

  /** Faces of people without a picture: calm, and dark enough for white letters. */
  private static final Color[] FACES = {
    new Color(0x2F, 0x7F, 0x63),
    new Color(0x3A, 0x72, 0xA6),
    new Color(0x7E, 0x55, 0x96),
    new Color(0xB4, 0x52, 0x37),
    new Color(0x9A, 0x6A, 0x12),
    new Color(0x4C, 0x72, 0x2E),
    new Color(0x2C, 0x7C, 0x88),
    new Color(0xA5, 0x45, 0x68)
  };

  private ProgressArt() {}

  private static void pen(Graphics2D g, double width) {
    g.setStroke(new BasicStroke((float) width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
  }

  /** The cord the lanterns hang on. */
  static void cord(Graphics2D g, double x, double y, double w, double sag) {
    pen(g, 1.8);
    g.setColor(BRASS);
    g.draw(new QuadCurve2D.Double(x, y, x + w / 2, y + 2 * sag, x + w, y));
  }

  /** How far the cord has sunk at a share of its length. */
  static double sag(double t, double sag) {
    return 4 * sag * t * (1 - t);
  }

  /**
   * A paper lantern.
   *
   * @param top where it hangs from
   */
  static void lantern(Graphics2D g, double cx, double top, double h, Lantern state) {
    double w = h * 0.86;
    double cap = h * 0.13;
    boolean lit = state == Lantern.LIT;
    Color line = lit ? DARK_RED : new Color(0xB9, 0xAF, 0x97);
    double body = top + cap * 1.6;
    double tall = h - cap * 3.6;
    Shape paper = new Ellipse2D.Double(cx - w / 2, body, w, tall);
    g.setColor(
        lit ? RED : state == Lantern.WAITING ? ProgressStyle.CARD : new Color(0xEE, 0xE8, 0xD8));
    g.fill(paper);
    if (lit) {
      g.setColor(FLAME);
      g.fill(new Ellipse2D.Double(cx - w * 0.13, body + tall * 0.24, w * 0.26, tall * 0.52));
    }
    g.setColor(line);
    pen(g, Math.max(1, h * 0.035));
    g.draw(new Ellipse2D.Double(cx - w * 0.27, body, w * 0.54, tall));
    if (state == Lantern.WAITING) {
      g.setColor(RED);
      pen(g, h * 0.06);
      g.draw(paper);
    } else if (!lit) {
      g.draw(paper);
    }
    if (state == Lantern.REST) {
      // the moon: a night's sleep
      Area moon = new Area(new Ellipse2D.Double(cx - w * 0.2, body + tall * 0.2, w * .4, w * .4));
      moon.subtract(
          new Area(new Ellipse2D.Double(cx - w * 0.03, body + tall * 0.13, w * .36, w * .36)));
      g.setColor(new Color(0x8D, 0x82, 0x68));
      g.fill(moon);
    }
    g.setColor(state == Lantern.OUT || state == Lantern.REST ? new Color(0xC9, 0xBF, 0xA6) : BRASS);
    double cw = w * 0.44;
    g.fill(new RoundRectangle2D.Double(cx - cw / 2, top + cap * 0.7, cw, cap, 2, 2));
    g.fill(new RoundRectangle2D.Double(cx - cw / 2, body + tall - 1, cw, cap, 2, 2));
    if (lit) g.setColor(RED);
    pen(g, Math.max(1.4, h * 0.05));
    double foot = body + tall + cap;
    g.draw(new Line2D.Double(cx, foot, cx, top + h));
  }

  /** The round face of a player: the first letter of their name on a colour of their own. */
  static void face(Graphics2D g, String name, double cx, double cy, double r, boolean me) {
    Color c =
        me ? ProgressStyle.JADE : FACES[Math.floorMod(name.hashCode() * 31 + 3, FACES.length)];
    if (me) {
      g.setColor(ProgressStyle.GOLD);
      g.fill(new Ellipse2D.Double(cx - r - 2.5, cy - r - 2.5, 2 * r + 5, 2 * r + 5));
    }
    g.setColor(c);
    g.fill(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
    String letter = name.isEmpty() ? "" : new String(Character.toChars(name.codePointAt(0)));
    ProgressStyle.centred(
        g,
        letter.toUpperCase(java.util.Locale.ROOT),
        true,
        (int) Math.round(r * 1.12),
        Color.WHITE,
        cx,
        cy + r * 0.40);
  }

  /** Somebody without a name: a white stone. */
  static void nobody(Graphics2D g, double cx, double cy, double r) {
    ProgressStyle.stone(g, cx, cy, r, false);
  }

  static void chevron(Graphics2D g, double cx, double cy, boolean left, Color c) {
    g.setColor(c);
    pen(g, 2.6);
    double d = left ? 1 : -1;
    Path2D.Double p = new Path2D.Double();
    p.moveTo(cx + 3.5 * d, cy - 6);
    p.lineTo(cx - 3 * d, cy);
    p.lineTo(cx + 3.5 * d, cy + 6);
    g.draw(p);
  }

  /** A small triangle that points up or down. */
  static void arrow(Graphics2D g, double cx, double cy, boolean up, Color c) {
    double d = up ? 1 : -1;
    Path2D.Double p = new Path2D.Double();
    p.moveTo(cx - 6, cy + 4 * d);
    p.lineTo(cx + 6, cy + 4 * d);
    p.lineTo(cx, cy - 5 * d);
    p.closePath();
    g.setColor(c);
    g.fill(p);
    pen(g, 2.4);
    g.draw(p);
  }

  /** The head of a fox, for what comes from the Go server of that name. */
  static void fox(Graphics2D g, double cx, double cy, double r) {
    Path2D.Double head = new Path2D.Double();
    head.moveTo(cx - r, cy - r);
    head.lineTo(cx - 0.42 * r, cy - 0.52 * r);
    head.lineTo(cx + 0.42 * r, cy - 0.52 * r);
    head.lineTo(cx + r, cy - r);
    head.quadTo(cx + 1.12 * r, cy + 0.1 * r, cx, cy + r);
    head.quadTo(cx - 1.12 * r, cy + 0.1 * r, cx - r, cy - r);
    g.setColor(FOX);
    g.fill(head);
    g.setColor(ProgressStyle.CARD);
    for (int side = -1; side <= 1; side += 2) {
      Path2D.Double cheek = new Path2D.Double();
      cheek.moveTo(cx, cy + r);
      cheek.quadTo(cx + side * 0.72 * r, cy + 0.6 * r, cx + side * 0.88 * r, cy - 0.02 * r);
      cheek.quadTo(cx + side * 0.3 * r, cy + 0.02 * r, cx, cy + r);
      g.fill(cheek);
    }
    g.setColor(ProgressStyle.TEXT);
    for (int side = -1; side <= 1; side += 2) dot(g, cx + side * 0.36 * r, cy - 0.12 * r, 0.11 * r);
    dot(g, cx, cy + 0.84 * r, 0.17 * r);
  }

  private static void dot(Graphics2D g, double cx, double cy, double r) {
    g.fill(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
  }

  /** Up to three stars in a row, the ones still to come pale. */
  static void stars(Graphics2D g, int have, double cx, double cy, double r) {
    for (int i = 0; i < 3; i++) {
      double x = cx + (i - 1) * r * 2.3;
      g.setColor(i < have ? new Color(0xB6, 0x7F, 0x14) : new Color(0xD3, 0xCA, 0xB2));
      g.fill(star(x, cy, r + 1.2));
      g.setColor(i < have ? new Color(0xF4, 0xC2, 0x3E) : ProgressStyle.CARD);
      g.fill(star(x, cy, r - 0.6));
    }
  }

  /** The place in a table: gold, silver and bronze for the first three. */
  static void place(Graphics2D g, int place, double cx, double cy, double r) {
    if (place > 3) {
      ProgressStyle.centred(
          g, Integer.toString(place), true, ProgressStyle.BODY, ProgressStyle.MUTED, cx, cy + 6.5);
      return;
    }
    Color[] metal = {
      new Color(0xF0, 0xBE, 0x3C), new Color(0xC6, 0xCB, 0xCC), new Color(0xDB, 0x9A, 0x62)
    };
    Color[] rim = {
      new Color(0xB8, 0x82, 0x12), new Color(0x8E, 0x97, 0x9A), new Color(0xA2, 0x64, 0x30)
    };
    g.setColor(rim[place - 1]);
    g.fill(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
    double in = r - 2.2;
    g.setColor(metal[place - 1]);
    g.fill(new Ellipse2D.Double(cx - in, cy - in, 2 * in, 2 * in));
    ProgressStyle.centred(
        g, Integer.toString(place), true, ProgressStyle.BODY, ProgressStyle.TEXT, cx, cy + 6.5);
  }

  /** How far something is, as an arc from the top. */
  static void ring(Graphics2D g, double cx, double cy, double r, double share) {
    Shape whole = new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r);
    pen(g, 7);
    g.setColor(ProgressStyle.TRACK);
    g.draw(whole);
    if (share <= 0) return;
    g.setColor(ProgressStyle.JADE);
    g.draw(
        new Arc2D.Double(cx - r, cy - r, 2 * r, 2 * r, 90, -360 * Math.min(1, share), Arc2D.OPEN));
  }

  /** A bar that fills from the left. */
  static void bar(
      Graphics2D g, double x, double y, double w, double h, double share, Color colour) {
    g.setColor(ProgressStyle.TRACK);
    g.fill(new RoundRectangle2D.Double(x, y, w, h, h, h));
    if (share <= 0) return;
    g.setColor(colour);
    g.fill(new RoundRectangle2D.Double(x, y, Math.max(h, w * Math.min(1, share)), h, h, h));
  }

  /**
   * A pine as it stands on the hills of the paintings.
   *
   * @param tone which of a few greens, from 0 to 1
   */
  static void pine(Graphics2D g, double x, double foot, double h, double tone) {
    if (h < 2) return;
    Color green = StudyUi.mix(new Color(0x0F, 0x3E, 0x2D), new Color(0x1B, 0x58, 0x3E), tone);
    g.setColor(new Color(0x5A, 0x40, 0x2A));
    g.fill(new Rectangle2D.Double(x - h * 0.035, foot - h * 0.22, h * 0.07, h * 0.22));
    g.setColor(green);
    for (int i = 0; i < 3; i++) {
      double low = foot - h * (0.14 + 0.25 * i);
      double tip = foot - h * (0.58 + 0.21 * i);
      double half = h * (0.27 - 0.065 * i);
      Path2D.Double tier = new Path2D.Double();
      tier.moveTo(x, tip);
      tier.quadTo(x + half * 0.35, low - h * 0.12, x + half, low);
      tier.quadTo(x, low - h * 0.05, x - half, low);
      tier.quadTo(x - half * 0.35, low - h * 0.12, x, tip);
      g.fill(tier);
    }
  }

  /** Under this height the list of pages reaches down to the hills, and no pine stands there. */
  private static final int LOW = 720;

  /** Two hills with a few pines, at the foot of the list on the left. */
  static void hills(Graphics2D g, int w, int h) {
    Color far = StudyUi.mix(ProgressStyle.SIDE, ProgressStyle.SIDE_ON, 0.45);
    Color near = StudyUi.mix(ProgressStyle.SIDE, ProgressStyle.SIDE_ON, 0.95);
    hill(g, w, h, 168, 128, far);
    double[][] pines = {{0.09, 34}, {0.16, 46}, {0.25, 30}, {0.80, 40}, {0.88, 28}};
    hill(g, w, h, 112, 142, near);
    if (h < LOW) return;
    for (double[] p : pines) {
      double foot = h - (112 + (142 - 112) * p[0]) - 8;
      pine(g, w * p[0], foot + 10, p[1], 0.9);
    }
  }

  /** A slope from {@code left} to {@code right} above the bottom, with a soft crown between. */
  private static void hill(Graphics2D g, int w, int h, double left, double right, Color c) {
    Path2D.Double p = new Path2D.Double();
    p.moveTo(0, h);
    p.lineTo(0, h - left);
    p.curveTo(w * 0.35, h - left - 26, w * 0.6, h - right + 22, w, h - right);
    p.lineTo(w, h);
    p.closePath();
    g.setColor(c);
    g.fill(p);
  }

  /** The sign of a page in the list on the left, 30 wide around its middle. */
  static void sign(Graphics2D g, ProgressNav.Place place, double cx, double cy) {
    double x = cx - 15;
    double y = cy - 15;
    Color gold = new Color(0xF2, 0xC2, 0x4C);
    Color paper = new Color(0xFF, 0xFA, 0xEC);
    switch (place) {
      case OVERVIEW -> {
        g.setColor(gold);
        g.fill(new Ellipse2D.Double(x + 16, y + 2, 11, 11));
        Shape clip = g.getClip();
        g.clip(new RoundRectangle2D.Double(x, y, 30, 28, 9, 9));
        g.setColor(new Color(0x8F, 0xD0, 0x9C));
        g.fill(new Ellipse2D.Double(x + 6, y + 12, 34, 34));
        g.setColor(new Color(0x4D, 0xAE, 0x74));
        g.fill(new Ellipse2D.Double(x - 12, y + 16, 34, 34));
        g.setClip(clip);
      }
      case TITLES -> {
        g.setColor(gold);
        g.fill(shield(cx, y + 0.5, 25, 28.5));
        g.setColor(new Color(0xD9, 0x4B, 0x34));
        g.fill(shield(cx, y + 3.4, 19.4, 22.4));
        g.setColor(paper);
        g.fill(star(cx, cy - 0.6, 6.6));
      }
      case HOUSES -> {
        // a shield in the colours of the four
        g.setColor(gold);
        g.fill(shield(cx, y + 0.5, 26, 29));
        Shape clip = g.getClip();
        g.clip(shield(cx, y + 3, 21, 23.6));
        g.setColor(new Color(0xD9, 0x4B, 0x34));
        g.fill(new Rectangle2D.Double(x, y, 15, 15));
        g.setColor(new Color(0x7F, 0xC8, 0xE0));
        g.fill(new Rectangle2D.Double(cx, y, 15, 15));
        g.setColor(paper);
        g.fill(new Rectangle2D.Double(x, cy, 15, 15));
        g.setColor(new Color(0x4D, 0xAE, 0x74));
        g.fill(new Rectangle2D.Double(cx, cy, 15, 15));
        g.setClip(clip);
      }
      case WALL -> {
        g.setColor(gold);
        g.fill(new RoundRectangle2D.Double(x, y + 2, 30, 3.4, 3, 3));
        Color[] faces = {new Color(0xF3, 0xDC, 0xAE), new Color(0x6F, 0xC3, 0xC0), paper};
        double[] ends = {21, 25, 18};
        for (int i = 0; i < 3; i++) {
          double px = x + 1.5 + i * 9.6;
          g.setColor(faces[i]);
          g.fill(new RoundRectangle2D.Double(px, y + 7, 7.8, ends[i] - 3, 2.4, 2.4));
          g.setColor(new Color(0x3A, 0x33, 0x29));
          pen(g, 1.6);
          g.draw(new Line2D.Double(px + 3.9, y + 11, px + 3.9, y + ends[i] - 1));
        }
      }
      case GRAPHS -> {
        Color[] bars = {new Color(0x7F, 0xC8, 0xE0), gold, new Color(0xEE, 0x7F, 0x62)};
        double[] tall = {13, 25, 19};
        for (int i = 0; i < 3; i++) {
          g.setColor(bars[i]);
          g.fill(new RoundRectangle2D.Double(x + 1 + i * 10, y + 28 - tall[i], 8, tall[i], 3, 3));
        }
      }
      case GAMES -> {
        // a sheet that is put down on another one, with a stone on it
        g.setColor(new Color(0x7F, 0xC8, 0xE0));
        g.fill(new RoundRectangle2D.Double(x + 7, y + 1, 21, 24, 5, 5));
        g.setColor(paper);
        g.fill(new RoundRectangle2D.Double(x + 2, y + 5, 21, 24, 5, 5));
        g.setColor(new Color(0x9F, 0xB3, 0xA4));
        pen(g, 1.6);
        for (int i = 0; i < 3; i++) {
          double at = 11 + i * 6;
          g.draw(new Line2D.Double(x + 5.5, y + at, x + 19.5, y + at));
          g.draw(new Line2D.Double(x + 6.5 + i * 6, y + 9, x + 6.5 + i * 6, y + 25.5));
        }
        g.setColor(new Color(0x2A, 0x2A, 0x25));
        g.fill(new Ellipse2D.Double(x + 8, y + 12.5, 9, 9));
      }
      case PLAYERS -> {
        person(g, x + 8, y + 3, new Color(0x7F, 0xC8, 0xE0));
        person(g, x + 22, y + 3, new Color(0xEE, 0x7F, 0x62));
        g.setColor(ProgressStyle.SIDE);
        g.fill(new Ellipse2D.Double(cx - 6.5, y + 4, 13, 13));
        g.fill(new RoundRectangle2D.Double(cx - 10, y + 16.5, 20, 16, 15, 15));
        person(g, cx, y + 6, gold);
      }
      case MONTH -> {
        Shape page = new RoundRectangle2D.Double(x + 1.5, y + 3, 27, 25, 6, 6);
        g.setColor(paper);
        g.fill(page);
        Shape clip = g.getClip();
        g.clip(new Rectangle2D.Double(x, y, 30, 11));
        g.setColor(new Color(0xE2, 0x5A, 0x42));
        g.fill(page);
        g.setClip(clip);
        g.setColor(gold);
        g.fill(new RoundRectangle2D.Double(x + 7, y, 3.4, 7, 3, 3));
        g.fill(new RoundRectangle2D.Double(x + 19.6, y, 3.4, 7, 3, 3));
        for (int i = 0; i < 6; i++) {
          g.setColor(i == 4 ? new Color(0xE2, 0x5A, 0x42) : new Color(0x9F, 0xB3, 0xA4));
          g.fill(new Ellipse2D.Double(x + 6 + i % 3 * 7, y + 14.4 + i / 3 * 6.4, 4, 4));
        }
      }
      case FEATS -> {
        Path2D.Double ribbon = new Path2D.Double();
        ribbon.moveTo(x + 6, y);
        ribbon.lineTo(x + 24, y);
        ribbon.lineTo(cx + 4, y + 16);
        ribbon.lineTo(cx - 4, y + 16);
        ribbon.closePath();
        g.setColor(new Color(0x5F, 0xB4, 0xD6));
        g.fill(ribbon);
        g.setColor(paper);
        Path2D.Double stripe = new Path2D.Double();
        stripe.moveTo(cx - 3, y);
        stripe.lineTo(cx + 3, y);
        stripe.lineTo(cx + 1.4, y + 16);
        stripe.lineTo(cx - 1.4, y + 16);
        stripe.closePath();
        g.fill(stripe);
        g.setColor(gold);
        g.fill(new Ellipse2D.Double(cx - 9, y + 11, 18, 18));
        g.setColor(new Color(0xB6, 0x7F, 0x14));
        g.fill(star(cx, y + 20.2, 5.6));
      }
    }
  }

  /** The sign of a question on the page of averages, 28 wide around its middle. */
  static void question(Graphics2D g, Averages.Split split, double cx, double cy) {
    double x = cx - 14;
    double y = cy - 14;
    switch (split) {
      case COLOUR -> {
        ProgressStyle.stone(g, x + 9, y + 11, 9, true);
        ProgressStyle.stone(g, x + 19, y + 18, 9, false);
      }
      case STAGE -> {
        // a corner of the board that fills up
        g.setColor(new Color(0xEB, 0xBE, 0x72));
        g.fill(new RoundRectangle2D.Double(x, y, 28, 28, 5, 5));
        g.setColor(new Color(0x7A, 0x58, 0x24));
        pen(g, 1.1);
        for (int i = 0; i < 3; i++) {
          g.draw(new Line2D.Double(x + 6 + 8 * i, y + 3, x + 6 + 8 * i, y + 25));
          g.draw(new Line2D.Double(x + 3, y + 6 + 8 * i, x + 25, y + 6 + 8 * i));
        }
        ProgressStyle.stone(g, x + 6, y + 14, 4, true);
        ProgressStyle.stone(g, x + 14, y + 6, 4, false);
        ProgressStyle.stone(g, x + 14, y + 14, 4, true);
        ProgressStyle.stone(g, x + 22, y + 14, 4, false);
      }
      case OPPONENT -> {
        person(g, x + 9, y + 3, new Color(0xD9, 0x5B, 0x40));
        person(g, x + 20, y + 5, ProgressStyle.BLUE);
      }
      case LEAD -> {
        g.setColor(new Color(0x6B, 0x5A, 0x3A));
        pen(g, 2.6);
        g.draw(new Line2D.Double(x + 6, y + 2, x + 6, y + 27));
        Path2D.Double flag = new Path2D.Double();
        flag.moveTo(x + 7, y + 2.5);
        flag.lineTo(x + 26, y + 9);
        flag.lineTo(x + 7, y + 16);
        flag.closePath();
        g.setColor(ProgressStyle.JADE);
        g.fill(flag);
      }
    }
  }

  private static void person(Graphics2D g, double cx, double top, Color colour) {
    g.setColor(colour);
    g.fill(new Ellipse2D.Double(cx - 4.5, top, 9, 9));
    g.fill(new RoundRectangle2D.Double(cx - 8, top + 10.5, 16, 14, 13, 13));
  }

  private static Path2D shield(double cx, double top, double w, double h) {
    Path2D.Double p = new Path2D.Double();
    p.moveTo(cx, top);
    p.quadTo(cx + w * 0.28, top + h * 0.13, cx + w / 2, top + h * 0.12);
    p.quadTo(cx + w * 0.56, top + h * 0.72, cx, top + h);
    p.quadTo(cx - w * 0.56, top + h * 0.72, cx - w / 2, top + h * 0.12);
    p.quadTo(cx - w * 0.28, top + h * 0.13, cx, top);
    p.closePath();
    return p;
  }

  static Path2D star(double cx, double cy, double r) {
    Path2D.Double p = new Path2D.Double();
    for (int i = 0; i < 10; i++) {
      double a = Math.PI * (i / 5.0 - 0.5);
      double at = i % 2 == 0 ? r : r * 0.45;
      if (i == 0) p.moveTo(cx + at * Math.cos(a), cy + at * Math.sin(a));
      else p.lineTo(cx + at * Math.cos(a), cy + at * Math.sin(a));
    }
    p.closePath();
    return p;
  }
}
