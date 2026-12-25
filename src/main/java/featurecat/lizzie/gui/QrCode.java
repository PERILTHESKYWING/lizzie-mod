package featurecat.lizzie.gui;

import com.google.zxing.WriterException;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.google.zxing.qrcode.encoder.ByteMatrix;
import com.google.zxing.qrcode.encoder.Encoder;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import javax.swing.JComponent;

/** A code for a camera, drawn in whole pixels of the screen so its edges stay sharp. */
final class QrCode extends JComponent {
  /** The white around the code that a camera needs, in its own squares. */
  private static final int EDGE = 3;

  private final int size;
  private String text = "";
  private ByteMatrix squares;

  QrCode(int size) {
    this.size = size;
    setPreferredSize(new Dimension(size, size));
    setMinimumSize(getPreferredSize());
    setMaximumSize(getPreferredSize());
  }

  /** Shows {@code text}, or an empty sheet for "". */
  void show(String text) {
    if (text.equals(this.text)) return;
    this.text = text;
    try {
      squares =
          text.isEmpty() ? null : Encoder.encode(text, ErrorCorrectionLevel.L, null).getMatrix();
    } catch (WriterException e) {
      throw new IllegalArgumentException(e);
    }
    repaint();
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    Graphics2D g = (Graphics2D) graphics.create();
    AffineTransform screen = g.getTransform();
    int side = (int) Math.floor(size * screen.getScaleX());
    int left = (int) Math.round(screen.getTranslateX());
    int top = (int) Math.round(screen.getTranslateY());
    g.setTransform(new AffineTransform());
    g.setColor(Color.WHITE);
    g.fillRect(left, top, side, side);
    if (squares != null) {
      int count = squares.getWidth();
      int each = Math.max(1, side / (count + 2 * EDGE));
      int start = (side - each * count) / 2;
      g.setColor(Color.BLACK);
      for (int y = 0; y < count; y++) {
        for (int x = 0; x < count; x++) {
          if (squares.get(x, y) != 1) continue;
          g.fillRect(left + start + x * each, top + start + y * each, each, each);
        }
      }
    }
    g.dispose();
  }
}
