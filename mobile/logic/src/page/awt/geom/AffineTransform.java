package page.awt.geom;

public class AffineTransform {
  private double scaleX = 1;
  private double shearY;
  private double shearX;
  private double scaleY = 1;
  private double moveX;
  private double moveY;

  public AffineTransform() {}

  public AffineTransform(AffineTransform other) {
    scaleX = other.scaleX;
    shearY = other.shearY;
    shearX = other.shearX;
    scaleY = other.scaleY;
    moveX = other.moveX;
    moveY = other.moveY;
  }

  public static AffineTransform getScaleInstance(double x, double y) {
    AffineTransform transform = new AffineTransform();
    transform.scale(x, y);
    return transform;
  }

  public static AffineTransform getTranslateInstance(double x, double y) {
    AffineTransform transform = new AffineTransform();
    transform.translate(x, y);
    return transform;
  }

  /** Puts {@code first} before what this one does. */
  public void concatenate(AffineTransform first) {
    AffineTransform old = new AffineTransform(this);
    scaleX = old.scaleX * first.scaleX + old.shearX * first.shearY;
    shearY = old.shearY * first.scaleX + old.scaleY * first.shearY;
    shearX = old.scaleX * first.shearX + old.shearX * first.scaleY;
    scaleY = old.shearY * first.shearX + old.scaleY * first.scaleY;
    moveX = old.moveX + old.scaleX * first.moveX + old.shearX * first.moveY;
    moveY = old.moveY + old.shearY * first.moveX + old.scaleY * first.moveY;
  }

  public void translate(double x, double y) {
    moveX += x * scaleX + y * shearX;
    moveY += x * shearY + y * scaleY;
  }

  public void scale(double x, double y) {
    scaleX *= x;
    shearY *= x;
    shearX *= y;
    scaleY *= y;
  }

  public void rotate(double angle) {
    double cos = Math.cos(angle);
    double sin = Math.sin(angle);
    double oldX = scaleX;
    double oldY = shearY;
    scaleX = oldX * cos + shearX * sin;
    shearY = oldY * cos + scaleY * sin;
    shearX = shearX * cos - oldX * sin;
    scaleY = scaleY * cos - oldY * sin;
  }

  public double getScaleX() {
    return scaleX;
  }

  public double getShearY() {
    return shearY;
  }

  public double getShearX() {
    return shearX;
  }

  public double getScaleY() {
    return scaleY;
  }

  public double getTranslateX() {
    return moveX;
  }

  public double getTranslateY() {
    return moveY;
  }
}
