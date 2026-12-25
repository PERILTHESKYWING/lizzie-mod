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
