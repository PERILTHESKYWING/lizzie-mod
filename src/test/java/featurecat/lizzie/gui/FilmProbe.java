package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.Arrays;

/** Plays films without a window on an empty board, one moment at a time. */
final class FilmProbe implements BossFilm.Screen {
  private final BossView view;
  private final BossArt art = new BossArt();

  FilmProbe(int width, int height) {
    this(width, height, false);
  }

  /**
   * @param low whether the boss stands on the ground, see {@link BossFigure#isLow}
   */
  FilmProbe(int width, int height, boolean low) {
    view = BossView.of(width, height, low);
  }

  @Override
  public BossView view() {
    return view;
  }

  @Override
  public BossArt art() {
    return art;
  }

  @Override
  public StudyBoard.Grid grid() {
    Rectangle board = view.board();
    double gap = board.width / 20.0;
    return new StudyBoard.Grid(board.x + gap, board.y + gap, gap, gap, 19);
  }

  @Override
  public void stone(Graphics2D g, boolean black, double x, double y, double size, double alpha) {
    g.setColor(StudyUi.alpha(black ? Color.BLACK : Color.WHITE, alpha));
    g.fillOval((int) (x - size / 2), (int) (y - size / 2), (int) size, (int) size);
  }

  @Override
  public void set(Graphics2D g, int point, boolean black, double alpha, double down) {
    StudyBoard.Grid grid = grid();
    stone(g, black, grid.x(point), grid.y(point), grid.square() * (1.2 - 0.2 * down), alpha);
  }

  /** What the film shows at a moment, over a plain green ground. */
  BufferedImage at(BossFilm film, double moment) {
    BufferedImage picture = ground();
    Graphics2D g = picture.createGraphics();
    StudyUi.smooth(g);
    film.paint(g, this, moment);
    g.dispose();
    return picture;
  }

  BufferedImage ground() {
    BufferedImage picture =
        new BufferedImage(view.width(), view.height(), BufferedImage.TYPE_INT_RGB);
    Graphics2D g = picture.createGraphics();
    g.setColor(new Color(0x60, 0x80, 0x60));
    g.fillRect(0, 0, view.width(), view.height());
    g.dispose();
    return picture;
  }

  /** How much of two pictures is clearly different, from 0 to 1. */
  static double differs(BufferedImage one, BufferedImage other) {
    int[] a = pixels(one);
    int[] b = pixels(other);
    int count = 0;
    for (int i = 0; i < a.length; i++) {
      int red = Math.abs((a[i] >> 16 & 255) - (b[i] >> 16 & 255));
      int green = Math.abs((a[i] >> 8 & 255) - (b[i] >> 8 & 255));
      int blue = Math.abs((a[i] & 255) - (b[i] & 255));
      if (red + green + blue > 60) count++;
    }
    return count / (double) a.length;
  }

  private static int[] pixels(BufferedImage picture) {
    return ((DataBufferInt) picture.getRaster().getDataBuffer()).getData();
  }

  /**
   * A film is nothing but a picture for a moment: whatever was drawn before, the same moment looks
   * the same. And no picture jumps: from one frame to the next little changes.
   *
   * @param borders the moments at which one part of the film ends and the next begins
   * @param most the share of the picture that may change within two thousandths of a second
   */
  void check(BossFilm film, int[] borders, double most) {
    int[] moments = Arrays.copyOf(borders, borders.length + 2);
    moments[borders.length + 1] = film.millis();
    for (int moment : moments) {
      BufferedImage before = at(film, Math.max(0, moment - 1));
      BufferedImage once = at(film, moment);
      BufferedImage after = at(film, moment + 1);
      at(film, film.millis() / 3.0);
      assertEquals(0, differs(once, at(film, moment)), "the same picture twice at " + moment);
      assertTrue(differs(before, once) <= most, "a jump before " + moment);
      assertTrue(differs(once, after) <= most, "a jump after " + moment);
    }
    for (BossFilm.Cue cue : film.cues()) {
      assertTrue(cue.at() >= 0 && cue.at() < film.millis(), "a sound outside the film");
    }
    for (int shot : film.shots()) assertTrue(shot > 0 && shot < film.millis());
  }
}
