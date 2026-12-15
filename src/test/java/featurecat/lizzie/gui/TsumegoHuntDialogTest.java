package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import featurecat.lizzie.tsumego.TrapHunt;
import java.util.Arrays;
import java.util.Locale;
import java.util.ResourceBundle;
import org.junit.jupiter.api.Test;

class TsumegoHuntDialogTest {
  private final ResourceBundle bundle =
      ResourceBundle.getBundle("l10n.DisplayStrings", Locale.ROOT);

  @Test
  void rankNoteNamesTheWeakestRankWhoseInstinctFindsTheAnswer() {
    int fiveDan = Arrays.asList(TrapHunt.RANKS).indexOf("rank_5d");
    int tenKyu = Arrays.asList(TrapHunt.RANKS).indexOf("rank_10k");
    assertEquals(
        "HumanSL: players from 5d up play the first move by instinct.",
        TsumegoHuntDialog.rankNote(bundle, fiveDan));
    assertEquals(
        "HumanSL: players from 10k up play the first move by instinct.",
        TsumegoHuntDialog.rankNote(bundle, tenKyu));
    assertEquals(
        bundle.getString("TsumegoHunt.rankBeyond"),
        TsumegoHuntDialog.rankNote(bundle, TrapHunt.RANKS.length));
    assertEquals("", TsumegoHuntDialog.rankNote(bundle, TrapHunt.NOT_RATED));
  }
}
