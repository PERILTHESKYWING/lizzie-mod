package page.awt.geom;

import page.awt.Shape;

/** A shape in a frame of its size. */
public abstract class RectangularShape implements Shape {
  public abstract double getX();

  public abstract double getY();

  public abstract double getWidth();

  public abstract double getHeight();

  public double getMinX() {
    return getX();
  }

  public double getMinY() {
    return getY();
  }

  public double getMaxX() {
    return getX() + getWidth();
  }

  public double getMaxY() {
    return getY() + getHeight();
  }

  public double getCenterX() {
    return getX() + getWidth() / 2;
  }

  public double getCenterY() {
    return getY() + getHeight() / 2;
  }

  public boolean isEmpty() {
    return !(getWidth() > 0 && getHeight() > 0);
  }

  @Override
  public boolean contains(double x, double y) {
    return x >= getX() && y >= getY() && x < getMaxX() && y < getMaxY();
  }

  @Override
  public Rectangle2D reach() {
    return new Rectangle2D.Double(getX(), getY(), getWidth(), getHeight());
  }
}
