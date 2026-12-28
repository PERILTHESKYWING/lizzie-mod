package featurecat.lizzie.util;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.mozilla.universalchardet.UniversalDetector;

public class EncodingDetector {
  private static final Pattern SGF_CHARSET =
      Pattern.compile("(?<![A-Z])CA\\s*\\[([^\\]]{1,40})\\]");

  /** The text of a game file in the encoding it was written in; see {@link #decode}. */
  public static String readText(File file) throws IOException {
    return decode(Files.readAllBytes(file.toPath()));
  }

  /**
   * The text of a game file. Text that is valid UTF-8 is UTF-8, whatever the file claims; then the
   * encoding named by the SGF property CA counts, then what the bytes look like. Two names in a
   * Chinese file are too little for the detector, so what nothing else explains is read as GB18030.
   */
  public static String decode(byte[] data) {
    if (data.length > 1 && (data[0] & 0xFF) + (data[1] & 0xFF) == 0xFE + 0xFF) {
      return new String(data, StandardCharsets.UTF_16); // starts with its byte order mark
    }
    String text = strictly(data, StandardCharsets.UTF_8);
    if (text != null) return text;
    boolean western = looksWestern(data);
    Matcher declared = SGF_CHARSET.matcher(new String(data, StandardCharsets.ISO_8859_1));
    if (declared.find()) {
      Charset charset = charset(declared.group(1).trim(), western);
      if (StandardCharsets.UTF_8.equals(charset)) return new String(data, charset);
      text = strictly(data, charset);
      if (text != null) return text;
    }
    UniversalDetector detector = new UniversalDetector(null);
    detector.handleData(data, 0, data.length);
    detector.dataEnd();
    // One broken character, such as the last one of a file that was cut off, does not matter.
    if ("UTF-8".equals(detector.getDetectedCharset()))
      return new String(data, StandardCharsets.UTF_8);
    text = strictly(data, charset(detector.getDetectedCharset(), western));
    if (text != null) return text;
    return new String(data, western ? Charset.forName("windows-1252") : Charset.forName("GB18030"));
  }

  /** The charset of that name, null when there is none or the bytes do not look like it. */
  private static Charset charset(String name, boolean western) {
    if (name == null) return null;
    String key = name.toUpperCase(Locale.ROOT);
    try {
      if (key.startsWith("GB")) return Charset.forName("GB18030");
      if (key.equals("SHIFT_JIS") || key.equals("SJIS")) return Charset.forName("windows-31j");
      Charset charset = Charset.forName(name);
      boolean claimsWestern = key.startsWith("ISO-8859-1") || key.startsWith("WINDOWS-1252");
      return claimsWestern && !western ? null : charset;
    } catch (IllegalArgumentException unknown) {
      return null;
    }
  }

  private static String strictly(byte[] data, Charset charset) {
    if (charset == null) return null;
    try {
      return charset
          .newDecoder()
          .onMalformedInput(CodingErrorAction.REPORT)
          .onUnmappableCharacter(CodingErrorAction.REPORT)
          .decode(ByteBuffer.wrap(data))
          .toString();
    } catch (CharacterCodingException e) {
      return null;
    }
  }

  /** Accented letters stand alone between plain ones; East Asian text comes in pairs of bytes. */
  private static boolean looksWestern(byte[] data) {
    int alone = 0;
    int together = 0;
    for (int i = 0; i < data.length; i++) {
      if (data[i] >= 0) continue;
      boolean neighbour = i > 0 && data[i - 1] < 0 || i + 1 < data.length && data[i + 1] < 0;
      if (neighbour) together++;
      else alone++;
    }
    return alone > together;
  }

  public static String detect(String fileName) {
    String encoding = "UTF-8";
    try (FileInputStream fis = new FileInputStream(fileName)) {
      encoding = detect(fis);
    } catch (IOException e) {
    }
    return encoding;
  }

  public static String detect(FileInputStream fis) {
    String encoding = "UTF-8";
    try {
      byte[] buf = new byte[4096];

      UniversalDetector detector = new UniversalDetector(null);

      int nread;
      while ((nread = fis.read(buf)) > 0 && !detector.isDone()) {
        detector.handleData(buf, 0, nread);
      }
      detector.dataEnd();

      String detect = detector.getDetectedCharset();
      if (detect != null) {
        encoding = detect;
      }

      detector.reset();

    } catch (IOException e) {
    }

    return encoding;
  }

  public static String toString(InputStream is) {
    String encoding = "UTF-8";
    try {
      byte[] buf = new byte[4096];
      ByteArrayOutputStream output = new ByteArrayOutputStream();

      UniversalDetector detector = new UniversalDetector(null);

      int nread;
      while ((nread = is.read(buf)) > 0) {
        output.write(buf, 0, nread);
      }
      is.close();
      if (output.size() > 0) {
        byte[] data = output.toByteArray();
        detector.handleData(data, 0, data.length);
        detector.dataEnd();

        String detect = detector.getDetectedCharset();
        if (detect != null) {
          encoding = detect;
        }
        detector.reset();

        return new String(data, encoding);
      }

    } catch (IOException e) {
    }

    return "";
  }
}
