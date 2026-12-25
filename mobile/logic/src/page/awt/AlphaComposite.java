package page.awt;

public final class AlphaComposite implements Composite {
  public static final int SRC_OVER = 3;

  final float alpha;

  private AlphaComposite(float alpha) {
    this.alpha = alpha;
  }

  public static AlphaComposite getInstance(int rule, float alpha) {
    return new AlphaComposite(alpha);
  }
}
