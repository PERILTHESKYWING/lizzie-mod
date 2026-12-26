package featurecat.lizzie.highlights;

import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collection;

/**
 * The phone's stand-in: the same animated GIF, written byte by byte, as only the desktop's Java
 * brings a writer for it.
 */
public final class GifWriter implements AutoCloseable {
  private static final int CLEAR = 256;
  private static final int END = 257;
  private static final int CODES = 4096;

  private final OutputStream out;
  private final GifColours colours;
  private byte[] shown;

  /**
   * @param samples pictures with the colours of all of them
   */
  public GifWriter(OutputStream target, Collection<BufferedImage> samples) {
    out = target;
    colours = new GifColours(samples);
  }

  /** Adds a picture; all have the size of the first. */
  public void add(BufferedImage picture, int millis) throws IOException {
    int width = picture.getWidth();
    byte[] pixels = colours.of(picture);
    Rectangle part =
        shown == null
            ? new Rectangle(0, 0, width, picture.getHeight())
            : GifColours.changed(shown, pixels, width);
    if (shown == null) begin(width, picture.getHeight());
    bytes(0x21, 0xf9, 4, 4); // stays when the next one comes
    number(Math.max(2, millis / 10));
    bytes(0, 0, 0x2c);
    number(part.x);
    number(part.y);
    number(part.width);
    number(part.height);
    bytes(0, 8);
    pack(pixels, width, part);
    shown = pixels;
  }

  private void begin(int width, int height) throws IOException {
    out.write("GIF89a".getBytes(StandardCharsets.US_ASCII));
    number(width);
    number(height);
    bytes(0xf7, 0, 0);
    out.write(colours.table());
    bytes(0x21, 0xff, 11);
    out.write("NETSCAPE2.0".getBytes(StandardCharsets.US_ASCII));
    bytes(3, 1, 0, 0, 0); // for ever
  }

  private void bytes(int... values) throws IOException {
    for (int value : values) out.write(value);
  }

  private void number(int value) throws IOException {
    bytes(value & 0xff, value >> 8);
  }

  // LZW, in blocks of up to 255 bytes

  private final byte[] block = new byte[255];
  private int filled;
  private int bits;
  private int held;

  private void put(int code, int size) throws IOException {
    bits |= code << held;
    for (held += size; held >= 8; held -= 8) {
      add(bits & 0xff);
      bits >>>= 8;
    }
  }

  private void add(int value) throws IOException {
    block[filled++] = (byte) value;
    if (filled == block.length) flush();
  }

  private void flush() throws IOException {
    if (filled == 0) return;
    out.write(filled);
    out.write(block, 0, filled);
    filled = 0;
  }

  private void pack(byte[] pixels, int width, Rectangle part) throws IOException {
    /* the code of each known run followed by one more pixel */
    short[] longer = new short[CODES << 8];
    int next = END + 1;
    int size = 9;
    put(CLEAR, size);
    int run = pixels[part.y * width + part.x] & 0xff;
    for (int i = 1; i < part.width * part.height; i++) {
      int pixel = pixels[(part.y + i / part.width) * width + part.x + i % part.width] & 0xff;
      int known = longer[run << 8 | pixel];
      if (known != 0) {
        run = known;
        continue;
      }
      put(run, size);
      if (next < CODES) {
        if (next == 1 << size) size++;
        longer[run << 8 | pixel] = (short) next++;
      } else {
        put(CLEAR, size);
        Arrays.fill(longer, (short) 0);
        next = END + 1;
        size = 9;
      }
      run = pixel;
    }
    put(run, size);
    if (next == 1 << size && size < 12) size++;
    put(END, size);
    if (held > 0) add(bits & 0xff);
    bits = 0;
    held = 0;
    flush();
    out.write(0);
  }

  @Override
  public void close() throws IOException {
    out.write(0x3b);
    out.close();
  }
}
