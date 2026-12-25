package page.awt.event;

/** A key pressed on a keyboard, which a phone seldom has. */
public class KeyEvent {
  public static final int KEY_PRESSED = 401;
  public static final int ALT_DOWN_MASK = 512;
  public static final int VK_BACK_SPACE = 8;
  public static final int VK_ENTER = 10;
  public static final int VK_ESCAPE = 27;
  public static final int VK_SPACE = 32;
  public static final int VK_LEFT = 37;
  public static final int VK_UP = 38;
  public static final int VK_RIGHT = 39;
  public static final int VK_DOWN = 40;
  public static final int VK_0 = 48;
  public static final int VK_9 = 57;
  public static final int VK_A = 65;
  public static final int VK_B = 66;
  public static final int VK_G = 71;
  public static final int VK_S = 83;
  public static final int VK_W = 87;
  public static final int VK_DELETE = 127;

  private final int code;
  private final char letter;
  private final int modifiers;

  public KeyEvent(int code, char letter, int modifiers) {
    this.code = code;
    this.letter = letter;
    this.modifiers = modifiers;
  }

  public int getID() {
    return KEY_PRESSED;
  }

  public int getKeyCode() {
    return code;
  }

  public char getKeyChar() {
    return letter;
  }

  public int getModifiersEx() {
    return modifiers;
  }

  public void consume() {}
}
