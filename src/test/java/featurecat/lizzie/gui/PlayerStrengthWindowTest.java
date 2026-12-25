package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.OpeningDatabase;
import featurecat.lizzie.explorer.OpeningImporter;
import featurecat.lizzie.rating.FakeKataGo;
import featurecat.lizzie.rating.GameEngine;
import featurecat.lizzie.rating.PlayerRatings;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PlayerStrengthWindowTest {
  @TempDir Path dir;

  private final Map<Integer, String> records = new HashMap<>();
  private final List<OpeningDatabase.GameRef> games = new ArrayList<>();
  private final Map<Integer, Integer> collectionOf = new HashMap<>();
  private final Set<Integer> withoutRecord = new LinkedHashSet<>();
  private final ResourceBundle bundle = ResourceBundle.getBundle("l10n.DisplayStrings");
  private final Function<String, String> text = k -> bundle.getString("OpeningExplorer." + k);
  private final List<String> opened = new ArrayList<>();
  private int engines;

  private void game(int id, String black, String white, String date, String result, String extra) {
    game(1, id, black, white, date, result, extra);
  }

  private void game(
      int collection,
      int id,
      String black,
      String white,
      String date,
      String result,
      String extra) {
    collectionOf.put(id, collection);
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

  /** K's library as the window sees it: collection 1 "Club" and collection 2 "Fox". */
  private class Library implements PlayerStrengthLibrary {
    @Override
    public Path directory() {
      return dir;
    }

    @Override
    public void collections(Consumer<List<OpeningDatabase.Collection>> result) {
      int club = (int) collectionOf.values().stream().filter(c -> c == 1).count();
      result.accept(
          List.of(
              new OpeningDatabase.Collection(1, "Club", club),
              new OpeningDatabase.Collection(2, "Fox", collectionOf.size() - club)));
    }

    @Override
    public void games(Set<Integer> collections, Consumer<List<OpeningDatabase.GameRef>> result) {
      List<OpeningDatabase.GameRef> chosen = new ArrayList<>();
      for (OpeningDatabase.GameRef g : games) {
        if (collections.isEmpty() || collections.contains(collectionOf.get(g.id()))) {
          boolean stored = !withoutRecord.contains(g.id());
          chosen.add(new OpeningDatabase.GameRef(g.id(), g.metadata(), stored));
        }
      }
      result.accept(chosen);
    }

    @Override
    public Runnable importKifus(
        List<Path> files,
        String name,
        OpeningImporter.Progress progress,
        Consumer<OpeningImporter.Report> done,
        Consumer<String> failed) {
      // adding the files again gives the old games their records
      withoutRecord.clear();
      done.accept(new OpeningImporter.Report(files.size(), 0, 1, 0, false, List.of()));
      return () -> {};
    }

    @Override
    public String load(int gameId) {
      return withoutRecord.contains(gameId) ? null : records.get(gameId);
    }
  }

  /** A window that runs everything on the calling thread (the event thread in these tests). */
  private PlayerStrengthWindow window() {
    return window(Set.of());
  }

  private PlayerStrengthWindow window(Set<Integer> collections) {
    return window(collections, Runnable::run);
  }

  private PlayerStrengthWindow window(
      Set<Integer> collections, java.util.concurrent.Executor background) {
    return new PlayerStrengthWindow(
        null,
        new Library(),
        collections,
        () -> {
          engines++;
          return new GameEngine(new FakeKataGo());
        },
        () -> "b18.bin.gz",
        "",
        (record, move) -> opened.add(record),
        text,
        background,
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
          // most games first, then strongest: kejie won their game and Cid lost it
          assertEquals(List.of("Ann 4", "柯洁 2", "kejie 1", "Cid 3段 1"), names(w));

          // Ctrl+click 柯洁 and kejie, then Same player: one person from then on, shown under the
          // name with more games.
          w.players().setSelectedIndices(new int[] {1, 2});
          assertTrue(w.samePlayerButton().isEnabled());
          w.samePlayerButton().doClick();
          assertEquals(List.of("Ann 4", "柯洁 3", "Cid 3段 1"), names(w));
          PlayerRatings.Player ke = w.players().getSelectedValue();
          assertEquals("柯洁", ke.name());
          assertEquals(3, w.gamesTable().getRowCount());
          // the level they played at, and beside it the game's grade as Zhangqi gives it
          assertEquals(
              new PlayerStrengthWindow.Level(ke.games().get(2).shown()),
              w.gamesTable().getValueAt(0, 3));
          assertEquals(
              new PlayerStrengthWindow.Level(ke.games().get(2).side().rank()),
              w.gamesTable().getValueAt(0, 4));
          assertTrue(ke.games().get(0).side().rank() > 11, "always the engine's first choice");
          PlayerRatings.Player ann = w.players().getModel().getElementAt(0);
          assertTrue(ke.strength() > ann.strength() + 3, ke.strength() + ", " + ann.strength());
          assertTrue(w.marginText().startsWith("± "), w.marginText());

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
                  new Library(),
                  Set.of(),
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
  void choosingOtherCollectionsShowsTheirGamesAtOnce() throws Exception {
    game(1, 1, "A", "B", "2025-01-03", "B+R", "");
    game(1, 2, "A", "C", "2025-01-02", "B+R", "");
    game(2, 3, "D", "B", "2025-01-01", "W+R", "");
    SwingUtilities.invokeAndWait(
        () -> {
          PlayerStrengthWindow w = window(Set.of(1));
          assertEquals(List.of(1, 2), w.toAnalyse());
          // K switched to all collections and opened Player strength again: it follows K
          w.toFront(Set.of());
          assertEquals(List.of(1, 2, 3), w.toAnalyse());
          assertTrue(w.counts().getText().contains("3"), w.counts().getText());
          w.kifus().choose(Set.of(2));
          assertEquals(List.of(3), w.toAnalyse());
        });
    // the choice is kept for the next time the window opens from the main menu
    SwingUtilities.invokeAndWait(() -> assertEquals(List.of(3), window(null).toAnalyse()));
  }

  @Test
  void gamesStoredWithoutTheirKifuAreGradedOnceTheKifusAreAddedAgain() throws Exception {
    game(1, "A", "B", "2025-01-02", "B+R", "");
    game(2, "C", "D", "2025-01-01", "B+R", "");
    withoutRecord.add(2);
    SwingUtilities.invokeAndWait(
        () -> {
          PlayerStrengthWindow w = window();
          assertEquals(List.of(1), w.toAnalyse());
          String notice = w.progressText().getText();
          assertTrue(notice.contains("1"), notice);
          assertTrue(w.progressText().isShowing() || w.progressText().getParent().isVisible());

          w.addKifus(List.of(dir), "Club");

          assertEquals(List.of(1, 2), w.toAnalyse());
          assertFalse(w.progressText().getText().equals(notice));
        });
  }

  @Test
  void whatIsPickedStaysPickedWhileMoreGamesAreGraded() throws Exception {
    game(1, "柯洁", "Ann", "2025-01-01", "B+R", "");
    game(2, "kejie", "Ann", "2025-01-02", "B+R", "");
    game(3, "Cid", "Ann", "2025-01-03", "W+R", "");
    SwingUtilities.invokeAndWait(
        () -> {
          PlayerStrengthWindow w = window();
          w.analyseButton().doClick();
          int ke = names(w).indexOf("柯洁 1");
          int kejie = names(w).indexOf("kejie 1");
          int ann = names(w).indexOf("Ann 3");
          w.players().setSelectedIndex(ann);
          w.gamesTable().setRowSelectionInterval(1, 1);

          w.rebuild(); // as after every game a run grades

          assertEquals("Ann", w.players().getSelectedValue().name());
          assertEquals(1, w.gamesTable().getSelectedRow());

          // two names about to be joined
          w.players().setSelectedIndices(new int[] {ke, kejie});
          w.rebuild();
          assertEquals(2, w.players().getSelectedValuesList().size());
          assertTrue(w.samePlayerButton().isEnabled());
        });
  }

  @Test
  void readingALargeLibraryDoesNotRecountEveryGameForEachGameRead() throws Exception {
    for (int id = 1; id <= 200; id++) {
      game(id, "A" + id, "B", "2025-01-01", "B+R", "HA[2]AB[dd][pp]");
    }
    List<Runnable> later = new ArrayList<>();
    SwingUtilities.invokeAndWait(
        () -> {
          PlayerStrengthWindow w = window(Set.of(), later::add);
          int[] recounts = {0};
          w.counts().addPropertyChangeListener("text", e -> recounts[0]++);
          later.forEach(Runnable::run);
          assertTrue(w.counts().getText().contains("200"), w.counts().getText());
          assertTrue(recounts[0] <= 3, "recounted " + recounts[0] + " times");
        });
  }

  @Test
  void aListThatArrivesAfterClosingStartsNothing() throws Exception {
    game(1, "A", "B", "2025-01-01", "B+R", "");
    List<Runnable> later = new ArrayList<>();
    List<Runnable> started = new ArrayList<>();
    Library slow =
        new Library() {
          @Override
          public void games(
              Set<Integer> collections, Consumer<List<OpeningDatabase.GameRef>> result) {
            later.add(() -> super.games(collections, result));
          }
        };
    SwingUtilities.invokeAndWait(
        () -> {
          PlayerStrengthWindow w =
              new PlayerStrengthWindow(
                  null,
                  slow,
                  Set.of(),
                  () -> new GameEngine(new FakeKataGo()),
                  () -> "",
                  "",
                  (record, move) -> {},
                  text,
                  started::add,
                  Runnable::run);
          w.close();
          later.forEach(Runnable::run);
          // the worker thread is shut down by now and would refuse the task
          assertEquals(List.of(), started);
        });
  }

  @Test
  void openingItAgainShowsGamesAddedSince() throws Exception {
    game(1, "A", "B", "2025-01-01", "B+R", "");
    SwingUtilities.invokeAndWait(
        () -> {
          PlayerStrengthWindow w = window();
          game(2, "A", "C", "2025-01-02", "B+R", "");
          w.toFront(null);
          assertEquals(List.of(1, 2), w.toAnalyse());
        });
  }

  @Test
  void theDateColumnSortsByDateHoweverItIsWritten() throws Exception {
    game(1, "A", "B", "2025/9/30", "B+R", "");
    game(2, "A", "C", "2025-10-01", "B+R", "");
    game(3, "A", "D", "2025.2.3", "B+R", "");
    SwingUtilities.invokeAndWait(
        () -> {
          PlayerStrengthWindow w = window();
          w.analyseButton().doClick();
          w.players().setSelectedIndex(names(w).indexOf("A 3"));
          w.gamesTable().getRowSorter().toggleSortOrder(0);
          List<String> opponents = new ArrayList<>();
          for (int r = 0; r < 3; r++) opponents.add((String) w.gamesTable().getValueAt(r, 2));
          assertEquals(List.of("D", "B", "C"), opponents);
        });
  }

  @Test
  void ranksReadShort() {
    assertEquals("6.2d", PlayerStrengthRows.shortRank(6.2, text));
    assertEquals("1.0d", PlayerStrengthRows.shortRank(1.0, text));
    assertEquals("1.5k", PlayerStrengthRows.shortRank(0.5, text));
    assertEquals("10.4 Pro", PlayerStrengthRows.shortRank(10.4, text));
    assertEquals("AI", PlayerStrengthRows.shortRank(12, text));
    assertEquals("–", PlayerStrengthRows.shortRank(Double.NaN, text));
    assertEquals(0.0, PlayerStrengthRows.position(-13), 1e-9);
    assertEquals(1.0, PlayerStrengthRows.position(12.5), 1e-9);
  }

  @Test
  void theHeadingsOfNumbersStandOverTheNumbers() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          JTable table = window().gamesTable();
          List<Integer> right = new ArrayList<>();
          for (int c = 0; c < table.getColumnCount(); c++) {
            JLabel head =
                (JLabel)
                    table
                        .getTableHeader()
                        .getDefaultRenderer()
                        .getTableCellRendererComponent(
                            table, table.getColumnName(c), false, false, -1, c);
            if (head.getHorizontalAlignment() == SwingConstants.RIGHT) right.add(c);
          }
          assertEquals(List.of(3, 4, 5), right); // level, Zhangqi's grade, AI first choice
        });
  }
}
