package featurecat.lizzie.tsumego;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SampleFilesTest {
  /** Black at the 1-1 point and next to it, white around them, in the top-right corner. */
  private static final String TOP_RIGHT = "(;GM[1]FF[4]SZ[19]AB[sa][ra]AW[qa][qb][rb][sb]PL[B])";

  private static final String TOP_RIGHT_LINE =
      ".......OXX/.......OOO/........../........../........../"
          + "........../........../........../........../..........";

  @Test
  void aTopRightProblemReadsAsDrawn() {
    assertEquals(List.of(TOP_RIGHT_LINE), SampleFiles.fromSgf(TOP_RIGHT));
    byte[] board = ShapeMiner.parseSamples(List.of(TOP_RIGHT_LINE)).get(0);
    // The parser puts the corner at its own origin.
    assertEquals(TsumegoPosition.BLACK, board[0]);
    assertEquals(TsumegoPosition.WHITE, board[2]);
  }

  @Test
  void aProblemInAnotherCornerIsTurnedToTheTopRight() {
    // The same shape in the bottom-left corner, turned half a circle.
    String bottomLeft = "(;SZ[19]AB[as][bs]AW[cs][cr][br][ar])";
    assertEquals(List.of(TOP_RIGHT_LINE), SampleFiles.fromSgf(bottomLeft));
    // Top left: mirrored left to right.
    String topLeft = "(;SZ[19]AB[aa][ba]AW[ca][cb][bb][ab])";
    assertEquals(List.of(TOP_RIGHT_LINE), SampleFiles.fromSgf(topLeft));
  }

  @Test
  void movesCommentsAndVariationsDoNotAddStones() {
    String sgf =
        "(;SZ[19]C[look: AB[pp\\] is not a stone]AB[sa][ra]AW[qa:qb][rb][sb]"
            + ";W[pd];B[dd](;W[dp])(;AB[dq]W[cc]))";
    assertEquals(List.of(TOP_RIGHT_LINE), SampleFiles.fromSgf(sgf));
  }

  @Test
  void aShiftJisCommentEndingInABackslashByteDoesNotHideTheStones() throws Exception {
    // The second byte of 表 in Shift-JIS is a backslash.
    String sgf = "(;CA[Shift_JIS]SZ[19]C[\u8868]AB[sa][ra]AW[qa][qb][rb][sb])";
    byte[] bytes = sgf.getBytes("Shift_JIS");
    assertEquals(List.of(TOP_RIGHT_LINE), SampleFiles.fromSgf(SampleFiles.decode(bytes)));
    // Without CA it is not UTF-8, and GB18030 reads the two bytes as one character too.
    byte[] unnamed = sgf.replace("CA[Shift_JIS]", "").getBytes("Shift_JIS");
    assertEquals(List.of(TOP_RIGHT_LINE), SampleFiles.fromSgf(SampleFiles.decode(unnamed)));
  }

  @Test
  void aCollectionGivesOneLinePerCornerProblem() {
    String side = "(;SZ[19]AB[aa][sa]AW[ba][ra])"; // stones in two corners: not one corner
    String blackOnly = "(;SZ[19]AB[sa][ra])";
    String small = "(;SZ[9]AB[ia]AW[ha])";
    String thirteen = "(;SZ[13]AB[ma][la]AW[ka][kb][lb][mb])";
    List<String> lines =
        SampleFiles.fromSgf(TOP_RIGHT + "\n" + side + blackOnly + small + thirteen);
    assertEquals(List.of(TOP_RIGHT_LINE, TOP_RIGHT_LINE), lines);
  }

  @Test
  void aShapeReachingPastTheQuarterIsLeftOut() {
    // White on the 11th line from the right edge.
    assertEquals(List.of(), SampleFiles.fromSgf("(;SZ[19]AB[sa]AW[ia])"));
  }

  @Test
  void foldersAreReadWithTheirSubFoldersAndTextFilesPassThrough(@TempDir Path dir)
      throws Exception {
    Path sub = Files.createDirectories(dir.resolve("set").resolve("5d"));
    Files.write(sub.resolve("a.SGF"), TOP_RIGHT.getBytes(StandardCharsets.UTF_8));
    // An SGF in another encoding still gives its stones.
    Files.write(
        dir.resolve("set").resolve("b.sgf"),
        "(;CA[GB18030]GN[死活]SZ[19]AB[as][bs]AW[cs][cr][br][ar])".getBytes("GB18030"));
    Files.write(dir.resolve("boards.txt"), List.of(TOP_RIGHT_LINE), StandardCharsets.UTF_8);
    Files.write(dir.resolve("notes.md"), List.of("not a sample"), StandardCharsets.UTF_8);

    List<String> lines = SampleFiles.read(List.of(dir));
    assertEquals(3, lines.size());
    assertTrue(lines.stream().allMatch(TOP_RIGHT_LINE::equals));
    List<byte[]> boards = ShapeMiner.parseSamples(lines);
    assertEquals(3, boards.size());
    assertArrayEquals(boards.get(0), boards.get(2));

    // A picked file of any other name is read as text lines.
    Path picked = Files.write(dir.resolve("mine"), List.of(TOP_RIGHT_LINE, "junk"));
    assertEquals(Arrays.asList(TOP_RIGHT_LINE, "junk"), SampleFiles.read(List.of(picked)));
  }
}
