package featurecat.lizzie.gui;

import featurecat.lizzie.rating.KifuGame;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.image.BufferedImage;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/** A small board that replays a game: the position after any of its moves, captures included. */
final class ProgressBoard {
  static final Color LINES = new Color(0x3B, 0x2A, 0x16);

  private static final String COLUMNS = "ABCDEFGHJKLMNOPQRSTUVWXYZ";

  private final int size;
  private final List<byte[]> positions = new ArrayList<>();
  private final List<Integer> played = new ArrayList<>();

  ProgressBoard(KifuGame game) {
    size = Math.max(2, Math.min(25, game.size()));
    byte[] now = new byte[size * size];
    positions.add(now.clone());
    played.add(-1);
    for (String[] move : game.moves()) {
      int at = point(move[1]);
      if (at >= 0) {
        byte colour = (byte) ("B".equals(move[0]) ? 1 : 2);
        now[at] = colour;
        for (int n : around(at)) if (now[n] == 3 - colour) capture(now, n);
        capture(now, at);
      }
      positions.add(now.clone());
      played.add(at);
    }
  }

  int moves() {
    return positions.size() - 1;
  }

  /** 0 empty, 1 black, 2 white. */
  int stone(int move, String point) {
    return positions.get(move)[point(point)];
  }

  private int point(String gtp) {
    if (gtp == null || gtp.length() < 2 || gtp.equalsIgnoreCase("pass")) return -1;
    int x = COLUMNS.indexOf(Character.toUpperCase(gtp.charAt(0)));
    try {
      int y = size - Integer.parseInt(gtp.substring(1));
      return x >= 0 && x < size && y >= 0 && y < size ? y * size + x : -1;
    } catch (NumberFormatException e) {
      return -1;
    }
  }

  private List<Integer> around(int at) {
    List<Integer> near = new ArrayList<>(4);
    int x = at % size;
    int y = at / size;
    if (x > 0) near.add(at - 1);
    if (x < size - 1) near.add(at + 1);
    if (y > 0) near.add(at - size);
    if (y < size - 1) near.add(at + size);
    return near;
  }

  private void capture(byte[] now, int start) {
    byte colour = now[start];
    if (colour == 0) return;
    boolean[] seen = new boolean[now.length];
    Deque<Integer> open = new ArrayDeque<>(List.of(start));
    List<Integer> group = new ArrayList<>();
    seen[start] = true;
    while (!open.isEmpty()) {
      int at = open.pop();
      group.add(at);
      for (int n : around(at)) {
        if (now[n] == 0) return;
        if (now[n] == colour && !seen[n]) {
          seen[n] = true;
          open.push(n);
        }
      }
    }
    for (int at : group) now[at] = 0;
  }

  /** A piece of the board's wood with its shadow. */
  static void wood(Graphics2D g, double x, double y, double w, double h) {
    g.setColor(new Color(0x3A, 0x2C, 0x12, 90));
    g.fill(new java.awt.geom.Rectangle2D.Double(x + 3, y + 6, w, h));
    BufferedImage wood = ProgressStyle.picture("plates");
    int strip = wood.getWidth() / 5;
    ProgressStyle.cover(
        g,
        strip > 8 ? wood.getSubimage(strip + 4, 0, strip - 8, wood.getHeight() / 5) : wood,
        x,
        y,
        w,
        h,
        0.5,
        0.5);
    g.setColor(new Color(0xB8, 0x86, 0x3C, 70));
    g.fill(new java.awt.geom.Rectangle2D.Double(x, y, w, h));
  }

  /** Draws the position after {@code move} moves in a square. */
  void paint(Graphics2D g, double x, double y, double side, int move) {
    int at = Math.max(0, Math.min(moves(), move));
    wood(g, x, y, side, side);
    double cell = side / (size + 0.4);
    double from = cell * 0.7;
    g.setColor(LINES);
    g.setStroke(new BasicStroke((float) Math.max(0.7, cell * 0.045)));
    for (int i = 0; i < size; i++) {
      double p = from + i * cell;
      g.draw(new Line2D.Double(x + from, y + p, x + from + (size - 1) * cell, y + p));
      g.draw(new Line2D.Double(x + p, y + from, x + p, y + from + (size - 1) * cell));
    }
    if (size == 19) {
      for (int a : new int[] {3, 9, 15}) {
        for (int b : new int[] {3, 9, 15}) {
          double r = cell * 0.11;
          g.fill(
              new Ellipse2D.Double(x + from + a * cell - r, y + from + b * cell - r, 2 * r, 2 * r));
        }
      }
    }
    byte[] now = positions.get(at);
    for (int i = 0; i < now.length; i++) {
      if (now[i] == 0) continue;
      double cx = x + from + i % size * cell;
      double cy = y + from + i / size * cell;
      ProgressStyle.stone(g, cx, cy, cell * 0.475, now[i] == 1);
      if (i == played.get(at)) {
        g.setColor(ProgressStyle.DOWN);
        double r = cell * 0.17;
        g.fill(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
      }
    }
  }
}
