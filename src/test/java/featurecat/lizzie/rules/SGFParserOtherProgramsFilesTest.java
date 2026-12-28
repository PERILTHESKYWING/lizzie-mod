package featurecat.lizzie.rules;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Lizzie;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** What other programs write into SGF files, opened, saved and opened again. */
class SGFParserOtherProgramsFilesTest {

  /** Opens {@code sgf} the live and the detached way and once more after saving it. */
  private static void opened(String sgf, Consumer<BoardHistoryList> check) throws Exception {
    try (RulesLayerTestHarness harness = RulesLayerTestHarness.open(19)) {
      check.accept(SGFParser.parseSgf(sgf, true));
      assertTrue(SGFParser.loadFromString(sgf));
      check.accept(Lizzie.board.getHistory());
      String saved = SGFParser.saveToString(false);
      assertTrue(SGFParser.loadFromString(saved));
      check.accept(Lizzie.board.getHistory());
    }
  }

  private static BoardData move(BoardHistoryList game, int number) {
    BoardHistoryNode node = game.getStart();
    for (int i = 0; i < number; i++) node = node.next().orElseThrow();
    return node.getData();
  }

  private static Stone stone(BoardData data, String point) {
    return data.stones[Board.getIndex(point.charAt(0) - 'a', point.charAt(1) - 'a')];
  }

  @Test
  void aLongCommentTheFileWrapsStaysOneLine() throws Exception {
    opened(
        "(;SZ[19]C[a very lo\\\nng head];B[aa]C[one\\\\\ntwo th\\\r\nree];W[bb])",
        game -> {
          assertEquals("a very long head", move(game, 0).comment);
          assertEquals("one\\\ntwo three", move(game, 1).comment);
        });
  }

  @Test
  void aFileWithoutAResultHasNone(@TempDir Path folder) throws Exception {
    Path file = Files.writeString(folder.resolve("game.sgf"), "(;GM[1]SZ[19];B[aa])");
    assertEquals("", SGFParser.getResult(file.toString()));
    Files.writeString(file, "(;GM[1]RE[W+2.5];B[aa])");
    assertEquals("W+2.5", SGFParser.getResult(file.toString()));
  }

  @Test
  void propertiesInSmallLettersAreRead() throws Exception {
    opened(
        "(;gm[1]sz[19]km[6.5]pb[Aa]ab[pp]\n[dd];w[aa]c[b[x\\]];Black[cc])",
        game -> {
          assertEquals("Aa", game.getGameInfo().getPlayerBlack());
          assertEquals(6.5, game.getGameInfo().getKomi());
          assertEquals("b[x]", move(game, 1).comment);
          assertEquals(Stone.BLACK, stone(move(game, 2), "cc"));
          assertEquals(Stone.BLACK, stone(move(game, 2), "dd"));
        });
  }

  @Test
  void aMoveNumberThatIsNoNumberDoesNotStopTheFile() throws Exception {
    try (RulesLayerTestHarness harness = RulesLayerTestHarness.open(19)) {
      assertTrue(SGFParser.loadFromString("(;SZ[19];B[aa]MN[abc];W[bb]MN[];B[cc]MN[ 7 ])"));

      BoardHistoryList game = harness.board().getHistory();
      assertEquals(7, game.getMainEnd().getData().moveMNNumber);
      assertNotNull(SGFParser.parseSgf("(;SZ[19];B[aa]MN[abc];W[bb])", true));
    }
  }

  @Test
  void passWrittenAsTtIsAPass() throws Exception {
    opened(
        "(;SZ[19];B[aa]C[one];W[tt]C[two];B[bb])",
        game -> {
          assertTrue(move(game, 2).isPassNode());
          assertEquals("one", move(game, 1).comment);
          assertEquals("two", move(game, 2).comment);
          assertEquals(3, move(game, 3).moveNumber);
        });
  }

  @Test
  void textOnlyNodesDoNotReplaceTheCommentBefore() throws Exception {
    opened(
        "(;SZ[19]C[head];C[intro];B[aa]C[one];C[two];W[bb](;C[left];B[cc])(;C[right];B[dd]))",
        game -> {
          assertEquals("head\n\nintro", move(game, 0).comment);
          assertEquals("one\n\ntwo", move(game, 1).comment);
          assertEquals("left\n\nright", move(game, 2).comment);
        });
  }

  @Test
  void rectanglesOfPointsAreWholeRectangles() throws Exception {
    opened(
        "(;SZ[19]AB[aa:cc][qq]AW[ra:sa];B[pd]TR[dd:ed];AE[aa:ba]AW[cc])",
        game -> {
          assertEquals(Stone.BLACK, stone(move(game, 0), "cb"));
          assertEquals(Stone.BLACK, stone(move(game, 0), "qq"));
          assertEquals(Stone.WHITE, stone(move(game, 0), "sa"));
          assertEquals("dd,ed", move(game, 1).getProperty("TR"));
          assertEquals(Stone.EMPTY, stone(move(game, 2), "ba"));
          assertEquals(Stone.BLACK, stone(move(game, 2), "ca"));
        });
  }

  @Test
  void aStonePutOverTheOtherColourReplacesIt() throws Exception {
    opened(
        "(;SZ[19]AB[bb]AW[cc];B[dd];AB[aa][cc]AW[bb];W[ee])",
        game -> {
          assertEquals(Stone.BLACK, stone(move(game, 3), "aa"));
          assertEquals(Stone.WHITE, stone(move(game, 3), "bb"));
          assertEquals(Stone.BLACK, stone(move(game, 3), "cc"));
        });
  }

  @Test
  void territoryAndLabelsWithCommasSurviveSaving() throws Exception {
    opened(
        "(;SZ[19]N[name]C[text];B[aa]LB[aa:1,2][bb:x,y][cc:3];W[bb]TB[ac][ad][ae]TW[ss][sr]XX[a\\]][b])",
        game -> {
          assertEquals("name", move(game, 0).getProperty("N"));
          assertEquals("text", move(game, 0).comment);
          String labels = SGFParser.nodeString("LB", move(game, 1).getProperty("LB"));
          assertEquals("LB[aa:1,2][bb:x,y][cc:3]", labels);
          String territory = move(game, 2).propertiesString();
          assertTrue(territory.contains("TB[ac][ad][ae]"), territory);
          assertTrue(territory.contains("TW[ss][sr]"), territory);
          assertTrue(territory.contains("XX[a\\]][b]"), territory);
        });
  }

  @Test
  void onlyTheFirstGameOfACollectionIsOpened() throws Exception {
    opened(
        "(;SZ[19]PB[first];B[aa](;W[bb])(;W[cc]))\n(;SZ[9]PB[second];B[cc];W[dd])",
        game -> {
          assertEquals("first", game.getGameInfo().getPlayerBlack());
          assertEquals(2, game.getStart().next().orElseThrow().numberOfChildren());
          assertFalse(game.getEnd().next().isPresent());
          assertEquals(2, game.getEnd().getData().moveNumber);
        });
  }

  @Test
  void aFileThatWasCutOffKeepsWhatItHas() throws Exception {
    opened(
        "(;SZ[19];B[aa](;W[bb](;B[cc])(;B[dd];W[ee]C[so (far\\",
        game -> {
          BoardHistoryNode branch = game.getStart().next().orElseThrow().next().orElseThrow();
          assertEquals(2, branch.numberOfChildren());
          BoardHistoryNode last = branch.getVariations().get(1).next().orElseThrow();
          assertEquals("so (far", last.getData().comment);
        });
    opened("(;SZ[19];B[aa];W[bb];B[c", game -> assertEquals(2, game.getEnd().getData().moveNumber));
  }

  @Test
  void bracketsNobodyEscapedDoNotEndTheGame() throws Exception {
    opened(
        "(;SZ[19];B[aa]C[hello [12k] :) hm];W[bb];B[cc])",
        game -> assertEquals(3, game.getEnd().getData().moveNumber));
  }

  @ParameterizedTest
  @ValueSource(strings = {"6.5", "6,5", " 6.5 ", "6.5目", "650", "3.25"})
  void komiIsRead(String komi) throws Exception {
    opened(
        "(;SZ[19]KM[" + komi + "];B[aa])", game -> assertEquals(6.5, game.getGameInfo().getKomi()));
  }

  @ParameterizedTest
  @ValueSource(strings = {"see you (later) today", "nice (;-) move", "(a) and (b)", "", " "})
  void ordinaryTextIsNotAGame(String text) throws Exception {
    try (RulesLayerTestHarness harness = RulesLayerTestHarness.open(19)) {
      assertTrue(SGFParser.loadFromString("(;SZ[19];B[aa];W[bb])"));
      BoardHistoryNode before = Lizzie.board.getHistory().getStart();
      assertFalse(SGFParser.isSGF(text));
      assertNull(SGFParser.parseSgf(text, true));
      assertFalse(SGFParser.loadFromString(text));
      assertEquals(before, Lizzie.board.getHistory().getStart());
    }
  }

  @Test
  void theUsualWaysToWriteAGameAreStillGames() {
    for (String text :
        new String[] {"(;)", "( ; GM[1])", "x (;B[aa]) y", "(SZ[19];B[aa])", ";B[aa])", ";B[aa]"}) {
      assertTrue(SGFParser.isSGF(text), text);
    }
    assertArrayEquals(new String[] {"aa:1,2", "bb:a"}, SgfGameText.entries("aa:1,2,bb:a"));
  }
}
