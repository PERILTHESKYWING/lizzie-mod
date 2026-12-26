package page.awt;

public class BasicStroke implements Stroke {
  public static final int CAP_BUTT = 0;
  public static final int CAP_ROUND = 1;
  public static final int CAP_SQUARE = 2;
  public static final int JOIN_MITER = 0;
  public static final int JOIN_ROUND = 1;
  public static final int JOIN_BEVEL = 2;

  final float width;
  final int cap;
  final int join;
  final float[] dash;

  public BasicStroke(float width) {
    this(width, CAP_SQUARE, JOIN_MITER);
  }

  public BasicStroke(float width, int cap, int join) {
    this(width, cap, join, 10, null, 0);
  }

  public BasicStroke(float width, int cap, int join, float limit, float[] dash, float phase) {
    this.width = width;
    this.cap = cap;
    this.join = join;
    this.dash = dash;
  }
}
