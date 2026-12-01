package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import featurecat.lizzie.Config;
import java.awt.Color;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import javax.swing.JPanel;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

/** The independent and floating board windows repaint often; they keep one buffer per size. */
class SideBoardBufferReuseTest {
  @Test
  void independentMainBoardReusesItsBufferAndClearsIt() throws Exception {
    IndependentMainBoard window = allocate(IndependentMainBoard.class);
    set(window, "mainPanel", panel(300, 200));
    window.boardRenderer = allocate(MarkingBoardRenderer.class);
    BufferedImage first = paint(window);
    assertEquals(300, first.getWidth());
    markCorner(first);
    assertSame(first, paint(window));
    assertEquals(0, first.getRGB(299, 199), "the buffer is cleared before each paint");
    set(window, "mainPanel", panel(320, 200));
    assertNotSame(first, paint(window));
  }

  @Test
  void independentSubBoardReusesItsBuffer() throws Exception {
    IndependentSubBoard window = allocate(IndependentSubBoard.class);
    set(window, "mainPanel", panel(240, 240));
    window.subBoardRenderer = allocate(MarkingSubBoardRenderer.class);
    BufferedImage first = paint(window);
    markCorner(first);
    assertSame(first, paint(window));
    assertEquals(0, first.getRGB(239, 239));
  }

  @Test
  void floatBoardReusesItsBuffer() throws Exception {
    FloatBoard window = allocate(FloatBoard.class);
    set(window, "mainPanel", panel(400, 400));
    set(window, "posWidth", 400);
    set(window, "posHeight", 400);
    window.boardRenderer = allocate(MarkingFloatBoardRenderer.class);
    BufferedImage first = paint(window);
    assertNotNull(first);
    markCorner(first);
    assertSame(first, paint(window));
    assertEquals(0, first.getRGB(399, 399));
  }

  private static BufferedImage paint(Object window) throws Exception {
    boolean scaled = Config.isScaled;
    Config.isScaled = false;
    try {
      Method paint = window.getClass().getDeclaredMethod("paintMianPanel", Graphics.class);
      paint.setAccessible(true);
      BufferedImage screen = new BufferedImage(500, 500, BufferedImage.TYPE_INT_ARGB);
      Graphics2D g = screen.createGraphics();
      paint.invoke(window, g);
      g.dispose();
      Field field = window.getClass().getDeclaredField("cachedImage");
      field.setAccessible(true);
      return (BufferedImage) field.get(window);
    } finally {
      Config.isScaled = scaled;
    }
  }

  /** A pixel the next paint must clear again (the test renderers draw only at the origin). */
  private static void markCorner(BufferedImage image) {
    image.setRGB(image.getWidth() - 1, image.getHeight() - 1, 0xff00ff00);
  }

  private static void mark(Graphics2D g) {
    g.setColor(Color.RED);
    g.fillRect(0, 0, 1, 1);
  }

  static final class MarkingBoardRenderer extends BoardRenderer {
    MarkingBoardRenderer() {
      super(false);
    }

    @Override
    public void setLocation(int x, int y) {}

    @Override
    public void setBoardLength(int boardWidth, int boardHeight) {}

    @Override
    public void draw(Graphics2D g) {
      mark(g);
    }
  }

  static final class MarkingSubBoardRenderer extends SubBoardRenderer {
    MarkingSubBoardRenderer() {
      super(false);
    }

    @Override
    public void setLocation(int x, int y) {}

    @Override
    public void setBoardLength(int boardWidth, int boardHeight) {}

    @Override
    public void draw(Graphics2D g) {
      mark(g);
    }
  }

  static final class MarkingFloatBoardRenderer extends FloatBoardRenderer {
    @Override
    public void setLocation(int x, int y) {}

    @Override
    public void setBoardLength(int boardWidth, int boardHeight) {}

    @Override
    public void draw(Graphics2D g) {
      mark(g);
    }
  }

  private static JPanel panel(int width, int height) {
    JPanel panel = new JPanel();
    panel.setSize(width, height);
    return panel;
  }

  private static void set(Object target, String name, Object value) throws Exception {
    Field field = target.getClass().getDeclaredField(name);
    field.setAccessible(true);
    field.set(target, value);
  }

  private static <T> T allocate(Class<T> type) throws Exception {
    Field field = Unsafe.class.getDeclaredField("theUnsafe");
    field.setAccessible(true);
    return type.cast(((Unsafe) field.get(null)).allocateInstance(type));
  }
}
