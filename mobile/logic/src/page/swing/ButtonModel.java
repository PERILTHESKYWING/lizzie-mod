package page.swing;

public class ButtonModel {
  boolean over;
  boolean down;

  public boolean isRollover() {
    return over;
  }

  public boolean isPressed() {
    return down;
  }

  public boolean isArmed() {
    return down;
  }
}
