package page.awt;

public class Cursor {
  public static final int DEFAULT_CURSOR = 0;
  public static final int CROSSHAIR_CURSOR = 1;
  public static final int TEXT_CURSOR = 2;
  public static final int WAIT_CURSOR = 3;
  public static final int HAND_CURSOR = 12;

  private final int type;

  private Cursor(int type) {
    this.type = type;
  }

  public static Cursor getPredefinedCursor(int type) {
    return new Cursor(type);
  }

  public static Cursor getDefaultCursor() {
    return new Cursor(DEFAULT_CURSOR);
  }

  String css() {
    return type == HAND_CURSOR ? "pointer" : type == CROSSHAIR_CURSOR ? "crosshair" : "default";
  }
}
