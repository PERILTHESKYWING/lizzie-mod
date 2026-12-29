package featurecat.lizzie.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class EncodingDetectorTest {
  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "GB18030|(;PB[柯洁]PW[李世石];B[aa])",
        "GB18030|(;CA[GB2312]PB[柯洁]PW[李世石];B[aa])",
        "GB18030|(;PB[柯洁]EV[第三届梦百合杯决赛第一局]RE[黑中盘胜];B[aa]C[这步棋不好，应该在右边走。])",
        "Big5|(;CA[Big5]PB[張栩]PW[周俊勳];B[aa])",
        "Shift_JIS|(;CA[Shift_JIS]PB[井山裕太]PW[一力遼];B[aa])",
        "EUC-KR|(;PB[신진서]PW[박정환];B[aa])",
        "GB18030|(;CA[ISO-8859-1]PB[柯洁]PW[李世石];B[aa])",
        "ISO-8859-1|(;CA[ISO-8859-1]PB[Müller];B[aa])",
        "windows-1252|(;PB[René Désiré]PW[Müller];B[aa]C[Schöner Zug])",
        "UTF-8|(;CA[GB2312]PB[柯洁]PW[李世石];B[aa])",
        "UTF-8|(;PB[é];B[aa])",
        "US-ASCII|(;PB[Lee];B[aa])"
      })
  void shortFilesKeepTheirNames(String charset, String sgf) {
    assertEquals(sgf, EncodingDetector.decode(sgf.getBytes(Charset.forName(charset))));
  }

  @Test
  void byteOrderMarksAreHonoured() {
    String sgf = "(;PB[柯洁];B[aa])";
    assertEquals(sgf, EncodingDetector.decode(sgf.getBytes(StandardCharsets.UTF_16)));
    byte[] littleEndian = ("\uFEFF" + sgf).getBytes(StandardCharsets.UTF_16LE);
    assertEquals(sgf, EncodingDetector.decode(littleEndian));
  }

  @Test
  void aBrokenCharacterDoesNotTurnAFileDeclaredUtf8IntoAnotherEncoding() {
    byte[] bytes = "(;CA[UTF-8]PB[柯洁];C[围棋x])".getBytes(StandardCharsets.UTF_8);
    bytes[bytes.length - 5] = 'y'; // cuts the last character short
    String text = EncodingDetector.decode(bytes);
    assertEquals("(;CA[UTF-8]PB[柯洁];C[围", text.substring(0, text.indexOf('围') + 1));
  }

  @Test
  void aFileCutOffInTheMiddleOfACharacterKeepsItsText() {
    String sgf = "(;PB[柯洁]PW[李世石];B[aa]C[这步棋不好，应该在右边走";
    byte[] bytes = sgf.getBytes(StandardCharsets.UTF_8);
    String text = EncodingDetector.decode(java.util.Arrays.copyOf(bytes, bytes.length - 1));
    assertEquals(sgf.substring(0, sgf.length() - 1), text.substring(0, sgf.length() - 1));
  }

  @Test
  void readsAFile(@TempDir Path folder) throws Exception {
    Path file = folder.resolve("棋.sgf");
    Files.write(file, "(;PB[柯洁]PW[李世石])".getBytes(Charset.forName("GB18030")));
    assertEquals("(;PB[柯洁]PW[李世石])", EncodingDetector.readText(file.toFile()));
  }
}
