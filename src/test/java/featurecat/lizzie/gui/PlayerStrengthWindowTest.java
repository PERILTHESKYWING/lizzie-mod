package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.OpeningDatabase;
import featurecat.lizzie.rating.FakeKataGo;
import featurecat.lizzie.rating.GameEngine;
import featurecat.lizzie.rating.PlayerRatings;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.function.Function;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PlayerStrengthWindowTest {
  @TempDir Path dir;

  private final Map<Integer, String> records = new HashMap<>();
  private final List<OpeningDatabase.GameRef> games = new ArrayList<>();
  private final ResourceBundle bundle = ResourceBundle.getBundle("l10n.DisplayStrings");
  private final Function<String, String> text = k -> bundle.getString("OpeningExplorer." + k);
  private final List<String> opened = new ArrayList<>();
  private int engines;

  private void game(int id, String black, String white, String date, String result, String extra) {
    records.put(id, FakeKataGo.game(120, black, white, result, extra));
    games.add(
        new OpeningDatabase.GameRef(
            id,
            new GameMetadata(
                black,
                white,
                "",
                "",
                date,
                "",
                "",
                "",
                result,
                19,
                19,
                "chinese",
                7.5,
                extra.isEmpty() ? 0 : 2,
                "games.sgf"),
            true));
  }

  /** A window that runs everything on the calling thread (the event thread in these tests). */
  private PlayerStrengthWindow window() {
    return new PlayerStrengthWindow(
        null,
        dir,
        games,
        records::get,
        () -> {
          engines++;
          return new GameEngine(new FakeKataGo());
        },
        () -> "b18.bin.gz",
        "",
        (record, move) -> opened.add(record),
        text,
        Runnable::run,
        Runnable::run);
  }

  private static List<String> names(PlayerStrengthWindow w) {
    List<String> out = new ArrayList<>();
    for (int i = 0; i < w.players().getModel().getSize(); i++) {
      PlayerRatings.Player p = w.players().getModel().getElementAt(i);
      out.add(p.name() + " " + p.games().size());
    }
    return out;
  }

  @Test
  void analysesTheExplorersGamesOnceAndPoolsThemByPerson() throws Exception {
    // The fake engine plays Black perfectly and White badly.
    game(1, "柯洁", "Ann", "2025-01-01", "B+R", "");
    game(2, "kejie", "Ann", "2025-01-02", "B+R", "");
    game(5, "柯洁", "Ann", "2025-01-05", "B+3.5", "");
    game(3, "Cid 3段", "Ann", "2025-01-03", "W+R", "");
    game(4, "Dan", "Ann", "2025-01-04", "B+R", "HA[2]AB[dd][pp]");
    SwingUtilities.invokeAndWait(
        () -> {
          PlayerStrengthWindow w = window();
          // Opening only sorts the games: nothing analysed yet, the handicap game set aside.
          assertEquals(List.of(1, 2, 5, 3), w.toAnalyse());
          assertEquals(0, engines);
          assertTrue(w.analyseButton().isEnabled());
          assertTrue(w.counts().getToolTipText().contains("1"), w.counts().getToolTipText());

          w.analyseButton().doClick();

          assertEquals(1, engines);
          assertTrue(w.toAnalyse().isEmpty());
          assertFalse(w.analyseButton().isEnabled());
          // most games first, then strongest, then by name
          assertEquals(List.of("Ann 4", "柯洁 2", "Cid 3段 1", "kejie 1"), names(w));

          // Ctrl+click 柯洁 and kejie, then Same player: one person from then on, shown under the
          // name with more games.
          w.players().setSelectedIndices(new int[] {1, 3});
          assertTrue(w.samePlayerButton().isEnabled());
          w.samePlayerButton().doClick();
          assertEquals(List.of("Ann 4", "柯洁 3", "Cid 3段 1"), names(w));
          PlayerRatings.Player ke = w.players().getSelectedValue();
          assertEquals("柯洁", ke.name());
          assertEquals(3, w.gamesTable().getRowCount());
          assertTrue(ke.strength() > 11, "always the engine's first choice: " + ke.strength());

          // Newest first; double-clicking a game opens its record.
          w.openGameAt(0);
          assertEquals(List.of(records.get(5)), opened);
        });
    assertEquals(
        "柯洁 = kejie\n",
        Files.readString(dir.resolve(PlayerStrengthWindow.NAMES_FILE), StandardCharsets.UTF_8));
    assertEquals(
        4,
        Files.readAllLines(
                dir.resolve(PlayerStrengthWindow.FOLDER).resolve("xgboost20tun.jsonl"),
                StandardCharsets.UTF_8)
            .size());

    // Reopened: everything comes from the saved results, no engine.
    SwingUtilities.invokeAndWait(
        () -> {
          PlayerStrengthWindow again = window();
          assertEquals(1, engines);
          assertTrue(again.toAnalyse().isEmpty());
          assertEquals(List.of("Ann 4", "柯洁 3", "Cid 3段 1"), names(again));
        });
  }

  @Test
  void anEngineThatCannotStartLeavesTheGamesToAnalyse() throws Exception {
    game(1, "A", "B", "2025-01-01", "B+R", "");
    SwingUtilities.invokeAndWait(
        () -> {
          PlayerStrengthWindow w =
              new PlayerStrengthWindow(
                  null,
                  dir,
                  games,
                  records::get,
                  () -> {
                    throw new IOException("no KataGo set up");
                  },
                  () -> "",
                  "",
                  (record, move) -> {},
                  text,
                  Runnable::run,
                  Runnable::run);
          w.analyseButton().doClick();
          assertEquals(List.of(1), w.toAnalyse());
          assertTrue(w.analyseButton().isEnabled());
          assertEquals(0, w.players().getModel().getSize());
        });
  }

  @Test
  void ranksReadShortAndTheChartAveragesTheLastTenGames() {
    assertEquals("6.2d", PlayerStrengthRows.shortRank(6.2, text));
    assertEquals("1.0d", PlayerStrengthRows.shortRank(1.0, text));
    assertEquals("1.5k", PlayerStrengthRows.shortRank(0.5, text));
    assertEquals("10.4 Pro", PlayerStrengthRows.shortRank(10.4, text));
    assertEquals("AI", PlayerStrengthRows.shortRank(12, text));
    assertEquals("–", PlayerStrengthRows.shortRank(Double.NaN, text));
    assertEquals(0.0, PlayerStrengthRows.position(-13), 1e-9);
    assertEquals(1.0, PlayerStrengthRows.position(12.5), 1e-9);

    List<Double> levels = new ArrayList<>();
    for (int i = 0; i < 12; i++) levels.add(i < 2 ? 0.0 : 10.0);
    List<Double> average = PlayerStrengthChart.movingAverage(levels);
    assertEquals(0.0, average.get(1), 1e-9);
    assertEquals(8.0, average.get(9), 1e-9);
    assertEquals(10.0, average.get(11), 1e-9);
  }
}
