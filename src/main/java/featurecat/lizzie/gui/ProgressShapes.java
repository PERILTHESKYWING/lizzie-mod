package featurecat.lizzie.gui;

import featurecat.lizzie.progress.Title;
import featurecat.lizzie.rating.KifuGame;
import java.awt.BasicStroke;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The shape on the board each title is named after, with the moves that show what it is about.
 * Points are two letters, column and row from the upper left, as in SGF.
 */
final class ProgressShapes {
  /**
   * One shape.
   *
   * @param window the upper left and the lower right point that are shown
   * @param moves such as "Bae Wbf": they are played in front of the player's eyes
   * @param mark a point the shape is about, or ""
   */
  record Position(String window, String black, String white, String moves, String mark) {
    List<String> played() {
      return moves.isEmpty() ? List.of() : List.of(moves.split(" "));
    }
  }

  private static final Map<Title, Position> ALL = new EnumMap<>(Title.class);

  static {
    // the frog knows its own corner
    put(Title.FROG, "aaii", "cg", "", "", "");
    put(
        Title.ROOSTER,
        "aaii",
        "ab bb cb dc cd dd be de df cg dg bh",
        "db eb bc cc fc hc bd ce bf cf bg ch dh eh bi",
        "Bae",
        "");
    put(Title.RABBIT, "fgnm", "ih jh kh hi ii ki li hj lj hk ik lk il jl kl ll", "", "Bjj", "");
    put(Title.PIG, "aahh", "cb cc ad cd be", "db fb dc dd ce bf cf bh", "Wca Bba Wab", "");
    put(Title.MOUSE, "kkss", "oq pq qq or rr sr", "np op pp qp rp nq rq nr", "Wps Bos Wqr", "");
    put(Title.DOG, "bjjr", "fp hp gn", "", "", "");
    put(Title.TORTOISE, "abhi", "ec dd fd de fe ef", "", "", "");
    put(Title.MONKEY, "eami", "hb hc hd id", "ic jc kc lc mc", "Bka", "");
    put(Title.PANDA, "fgnm", "ii ki ij kj", "", "", "");
    put(Title.CRAB, "aass", "ce qe", "", "", "");
    put(Title.OX, "aahh", "ca bb cb bc", "ba ab eb cc dc bd ce", "Bac", "");
    put(Title.HORSE, "bbjj", "ee ge fh", "", "", "");
    put(Title.SWALLOWS, "kasi", "", "pd", "Bnc Bqf", "");
    put(Title.GIRAFFE, "aaii", "dd fd eh", "", "", "");
    put(
        Title.ORIOLE,
        "baji",
        "cc ec hc ed id ee ie ff gf hf",
        "fc gc fe ge he ef if eg ig",
        "Bfd Wgd Bhd Web Bfa Whb Bga",
        "");
    put(Title.ELEPHANT, "cckk", "ff hh", "", "", "gg");
    put(Title.TIGER, "ffnn", "ij kj jk", "", "", "jj");
    put(
        Title.CRANE,
        "bfjn",
        "di dj hj dk",
        "dh eh ci cj ck dl el",
        "Bfj Wej Bek Wfk Bei Wfi Wgj",
        "");
    put(
        Title.DRAGON,
        "aass",
        "cq dq eq fq cp fp cr gq dr er gp gn go hn in jn kn kl km kk jk lk mk nk nl nm om pm qm ql qk"
            + " qj qi pi oi og oh of oe od pd qd qe qf pf pc qc",
        "",
        "",
        "");
  }

  private static ProgressBoard oldGame;

  private ProgressShapes() {}

  private static void put(
      Title title, String window, String black, String white, String moves, String mark) {
    ALL.put(title, new Position(window, black, white, moves, mark));
  }

  /** The shape of a title, or null for the last one, which has a whole game. */
  static Position of(Title title) {
    return ALL.get(title);
  }

  /** The moves that are played when the title is looked at. */
  static int moves(Title title) {
    Position p = ALL.get(title);
    return p != null ? p.played().size() : game().moves();
  }

  /** The game the woodcutter watches: one of Shusaku's. */
  private static synchronized ProgressBoard game() {
    if (oldGame != null) return oldGame;
    StringBuilder sgf = new StringBuilder("(;SZ[19]");
    try (InputStream in = ProgressShapes.class.getResourceAsStream("/practice/classics.txt")) {
      if (in != null) {
        String line =
            new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)).readLine();
        String all = line.substring(line.lastIndexOf('|') + 1);
        for (int i = 0; i + 1 < all.length(); i += 2) {
          sgf.append(i % 4 == 0 ? ";B[" : ";W[").append(all, i, i + 2).append(']');
        }
      }
    } catch (IOException e) {
      // an empty board
    }
    oldGame = new ProgressBoard(KifuGame.parse(sgf.append(')').toString()));
    return oldGame;
  }

  /**
   * Draws the shape in a square.
   *
   * @param played moves that are on the board
   * @param last how far the last of them has come down, from 0 to 1
   */
  static void paint(
      Graphics2D g, Title title, double x, double y, double side, int played, double last) {
    Position p = ALL.get(title);
    if (p == null) {
      game().paint(g, x, y, side, played);
      return;
    }
    int x0 = p.window.charAt(0) - 'a';
    int y0 = p.window.charAt(1) - 'a';
    int x1 = p.window.charAt(2) - 'a';
    int y1 = p.window.charAt(3) - 'a';
    ProgressBoard.wood(g, x, y, side, side);
    double cell = side / (Math.max(x1 - x0, y1 - y0) + 1.2);
    double left = x + (side - (x1 - x0) * cell) / 2;
    double top = y + (side - (y1 - y0) * cell) / 2;
    Shape clip = g.getClip();
    g.clip(new Rectangle2D.Double(x, y, side, side));
    g.setColor(ProgressBoard.LINES);
    g.setStroke(new BasicStroke((float) Math.max(0.8, cell * 0.045)));
    // a line that is not the board's edge runs on out of the picture
    double west = x0 == 0 ? left : x;
    double east = x1 == 18 ? left + (x1 - x0) * cell : x + side;
    double north = y0 == 0 ? top : y;
    double south = y1 == 18 ? top + (y1 - y0) * cell : y + side;
    for (int i = -1; i <= x1 - x0 + 1; i++) {
      if (x0 + i < 0 || x0 + i > 18) continue;
      double lx = left + i * cell;
      g.draw(new Line2D.Double(lx, north, lx, south));
    }
    for (int i = -20; i <= 20; i++) {
      if (y0 + i < 0 || y0 + i > 18) continue;
      double ly = top + i * cell;
      if (ly > y && ly < y + side) g.draw(new Line2D.Double(west, ly, east, ly));
    }
    for (String s : split(p.black)) stone(g, s, true, left, top, x0, y0, cell, 1);
    for (String s : split(p.white)) stone(g, s, false, left, top, x0, y0, cell, 1);
    List<String> moves = p.played();
    for (int i = 0; i < Math.min(played, moves.size()); i++) {
      String m = moves.get(i);
      double t = i == played - 1 ? last : 1;
      stone(g, m.substring(1), m.charAt(0) == 'B', left, top, x0, y0, cell, t);
      if (i == moves.size() - 1 && t >= 1) {
        dot(g, m.substring(1), left, top, x0, y0, cell);
      }
    }
    if (!p.mark.isEmpty()) dot(g, p.mark, left, top, x0, y0, cell);
    g.setClip(clip);
  }

  private static String[] split(String points) {
    return points.isEmpty() ? new String[0] : points.split(" ");
  }

  private static void stone(
      Graphics2D g,
      String at,
      boolean black,
      double left,
      double top,
      int x0,
      int y0,
      double cell,
      double t) {
    double r = cell * 0.475 * (1 + 0.5 * (1 - t));
    ProgressStyle.stone(
        g,
        left + (at.charAt(0) - 'a' - x0) * cell,
        top + (at.charAt(1) - 'a' - y0) * cell - (1 - t) * cell * 0.5,
        r,
        black);
  }

  private static void dot(
      Graphics2D g, String at, double left, double top, int x0, int y0, double cell) {
    double r = cell * 0.17;
    double cx = left + (at.charAt(0) - 'a' - x0) * cell;
    double cy = top + (at.charAt(1) - 'a' - y0) * cell;
    g.setColor(ProgressStyle.DOWN);
    g.fill(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
  }
}
