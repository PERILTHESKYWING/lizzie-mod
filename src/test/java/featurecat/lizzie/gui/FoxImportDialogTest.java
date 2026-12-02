package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.explorer.OpeningExplorerSettings;
import featurecat.lizzie.explorer.OpeningImporter;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FoxImportDialogTest {
  @TempDir Path tmp;

  @Test
  void datesAcceptCommonSpellingsAndRejectTheRest() {
    assertEquals(LocalDate.of(2025, 1, 1), FoxImportDialog.parseDate("2025-01-01"));
    assertEquals(LocalDate.of(2025, 1, 1), FoxImportDialog.parseDate(" 2025/1/1 "));
    assertEquals(LocalDate.of(2026, 12, 31), FoxImportDialog.parseDate("2026.12.31"));
    assertNull(FoxImportDialog.parseDate("  "));
    assertThrows(DateTimeParseException.class, () -> FoxImportDialog.parseDate("2025"));
    assertThrows(DateTimeParseException.class, () -> FoxImportDialog.parseDate("2025-13-01"));
    assertThrows(DateTimeParseException.class, () -> FoxImportDialog.parseDate("last year"));
  }

  @Test
  void accountNamesSplitOnCommasSpacesAndChineseMarks() {
    assertEquals(
        List.of("柯洁", "星宿老仙", "申真谞", "丁浩"), FoxImportDialog.accountNames(" 柯洁，星宿老仙、申真谞, 丁浩 "));
  }

  @Test
  void rememberedAnswersBecomeImportOptionsAndSurviveARestart() {
    OpeningExplorerSettings s = new OpeningExplorerSettings();
    assertEquals(200, s.foxGamesPerAccount);
    assertTrue(s.foxFirstMovesOnly);
    s.foxGamesPerAccount = 500;
    s.foxFrom = "2025-01-01";
    s.foxTo = "";
    s.foxFirstMovesOnly = false;
    s.foxCollectionPerYear = true;
    s.foxNicknames = "古力 = 星宿老仙";
    s.save(tmp);
    OpeningExplorerSettings loaded = OpeningExplorerSettings.load(tmp);
    assertEquals("古力 = 星宿老仙", loaded.foxNicknames);
    OpeningImporter.FoxOptions o = FoxImportDialog.options(loaded);
    assertEquals(500, o.gamesPerAccount());
    assertEquals(LocalDate.of(2025, 1, 1), o.from());
    assertNull(o.to());
    assertEquals(0, o.maxMoves());
    assertTrue(o.collectionPerYear());
    assertEquals(FoxImportDialog.DOWNLOADS, o.downloads());
    assertTrue(o.linkedAccounts(), "on by default");

    loaded.foxFirstMovesOnly = true;
    loaded.foxCollectionPerYear = false;
    loaded.foxLinkedAccounts = false;
    loaded.save(tmp);
    loaded = OpeningExplorerSettings.load(tmp);
    o = FoxImportDialog.options(loaded);
    assertFalse(o.linkedAccounts());
    assertEquals(FoxImportDialog.FIRST_MOVES, o.maxMoves());
    assertFalse(o.collectionPerYear());
  }

  @Test
  void foxStartTimesBecomeDays() {
    assertEquals(LocalDate.of(2026, 11, 2), FoxImportSource.date("2026-11-02 11:39:56"));
    assertNull(FoxImportSource.date(""));
    assertNull(FoxImportSource.date("yesterday at noon"));
  }

  @Test
  void pickedTopPlayersAreAddedAfterTheTypedAccountsOnce() {
    assertEquals("星宿老仙, 申眞諝, 许嘉阳", FoxImportDialog.withAccounts("星宿老仙，申眞諝", List.of("申眞諝", "许嘉阳")));
    assertEquals("丁浩", FoxImportDialog.withAccounts("", List.of("丁浩")));
  }
}
