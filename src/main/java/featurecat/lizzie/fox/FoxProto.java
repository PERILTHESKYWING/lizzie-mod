package featurecat.lizzie.fox;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/** The few protocol-buffer operations the Fox watch protocol needs: varints and length fields. */
final class FoxProto {
  private FoxProto() {}

  /** Writes fields; callers write them in field-number order, as protobuf encoders do. */
  static final class Writer {
    private final ByteArrayOutputStream out = new ByteArrayOutputStream();

    Writer varint(int field, long value) {
      tag(field, 0);
      raw(value);
      return this;
    }

    Writer bytes(int field, byte[] value) {
      tag(field, 2);
      raw(value.length);
      out.writeBytes(value);
      return this;
    }

    Writer string(int field, String value) {
      return bytes(field, value.getBytes(StandardCharsets.UTF_8));
    }

    byte[] toByteArray() {
      return out.toByteArray();
    }

    private void tag(int field, int wireType) {
      raw(((long) field << 3) | wireType);
    }

    private void raw(long value) {
      while ((value & ~0x7FL) != 0) {
        out.write((int) ((value & 0x7F) | 0x80));
        value >>>= 7;
      }
      out.write((int) value);
    }
  }

  /** Reads fields one by one: {@code while (r.next()) switch (r.field()) ...}. */
  static final class Reader {
    private final byte[] data;
    private int pos;
    private final int end;
    private int field;
    private int wireType;

    Reader(byte[] data) {
      this(data, 0, data.length);
    }

    Reader(byte[] data, int offset, int length) {
      this.data = data;
      this.pos = offset;
      this.end = offset + length;
    }

    boolean next() {
      if (pos >= end) return false;
      long tag = rawVarint();
      field = (int) (tag >>> 3);
      wireType = (int) (tag & 7);
      return true;
    }

    int field() {
      return field;
    }

    long varint() {
      if (wireType != 0) throw new IllegalArgumentException("field " + field + " is not a varint");
      return rawVarint();
    }

    int int32() {
      return (int) varint();
    }

    byte[] bytes() {
      if (wireType != 2) throw new IllegalArgumentException("field " + field + " is not bytes");
      int length = length();
      byte[] value = new byte[length];
      System.arraycopy(data, pos, value, 0, length);
      pos += length;
      return value;
    }

    String string() {
      return new String(bytes(), StandardCharsets.UTF_8);
    }

    Reader message() {
      return new Reader(bytes());
    }

    void skip() {
      switch (wireType) {
        case 0 -> rawVarint();
        case 1 -> advance(8);
        case 2 -> advance(length());
        case 5 -> advance(4);
        default -> throw new IllegalArgumentException("unsupported wire type " + wireType);
      }
    }

    /** A length prefix that fits in what is left: never negative, never past the end. */
    private int length() {
      long length = rawVarint();
      if (length < 0 || length > end - pos) throw new IllegalArgumentException("truncated field");
      return (int) length;
    }

    private void advance(int count) {
      if (count > end - pos) throw new IllegalArgumentException("truncated field");
      pos += count;
    }

    private long rawVarint() {
      long value = 0;
      for (int shift = 0; shift < 64; shift += 7) {
        if (pos >= end) throw new IllegalArgumentException("truncated varint");
        int b = data[pos++] & 0xFF;
        value |= (long) (b & 0x7F) << shift;
        if ((b & 0x80) == 0) return value;
      }
      throw new IllegalArgumentException("varint too long");
    }
  }
}
