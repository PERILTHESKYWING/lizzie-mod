package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.OpeningDatabase;
import featurecat.lizzie.explorer.OpeningImporter;
import featurecat.lizzie.house.Houses;
import featurecat.lizzie.progress.PlayDays;
import featurecat.lizzie.progress.Pocket;
import featurecat.lizzie.progress.PocketPlayer;
import featurecat.lizzie.progress.Training;
import featurecat.lizzie.rating.FakeKataGo;
import featurecat.lizzie.rating.GameEngine;
import featurecat.lizzie.rating.PlayerDirectory;
import featurecat.lizzie.rating.RatingStore;
import featurecat.lizzie.study.AnswerLog;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProgressForPhoneTest {
  private static final LocalDate TODAY = LocalDate.of(2026, 12, 25);

  @TempDir Path dir;
  @TempDir Path phone;

  private final Map<Integer, String> records = new HashMap<>();
  private final List<OpeningDatabase.GameRef> games = new ArrayList<>();
  private final ScheduledExecutorService own = Executors.newSingleThreadScheduledExecutor();
  private AnswerLog answers;
  private RatingStore grades;
  private ProgressForPhone progress;
  private boolean empty;
  private int opened;
  private final List<Path> came = new ArrayList<>();
  private final List<String> labels = new ArrayList<>();
  private ScoutState scouting = new ScoutState(false, 1, 0, 0, ScoutState.Doing.OFF, "");
  private volatile long now = 1_000_000;

  /** The feed works on the same thread as the phone's questions, so each is done with in order. */
  private final class Library implements ProgressForPhone.Library, ProgressFeed.Source {
    @Override
    public Path folder() {
      return dir;
    }

    @Override
    public ProgressFeed feed(ProgressFeed.View view, Consumer<Runnable> post) {
      opened++;
      return new ProgressFeed(
          this,
          () -> PlayerDirectory.of(List.of(), List.of()),
          () -> Training.Log.NONE,
          new ProgressFeed.Grading(
              () -> new GameEngine(new FakeKataGo()), () -> "net", () -> grades),
          () -> TODAY,
          () -> now,
          own,
          post,
          view);
    }

    @Override
    public String record(int gameId) {
      return records.get(gameId);
    }

    @Override
    public List<OpeningDatabase.Collection> collections() {
      return List.of(new OpeningDatabase.Collection(1, "kifus", games.size()));
    }

    @Override
    public List<OpeningDatabase.GameRef> games(Set<Integer> collections) {
      return List.copyOf(games);
    }

    @Override
    public ProgressFeed.Fetch add(
        List<Path> files, String collection, OpeningImporter.Progress progress) {
      came.addAll(files);
      List<String> sgfs = new ArrayList<>();
      for (Path file : files) sgfs.add(read(file));
      return taken(sgfs);
    }

    @Override
    public ProgressFeed.Fetch take(String record, String label, String collection) {
      labels.add(label);
      return taken(List.of(record));
    }

    private String read(Path file) {
      try {
        return Files.readString(file);
      } catch (IOException e) {
        throw new UncheckedIOException(e);
      }
    }

    private ProgressFeed.Fetch taken(List<String> sgfs) {
      List<Integer> ids = new ArrayList<>();
      for (String sgf : sgfs) {
        int id = games.size() + 1;
        ProgressForPhoneTest.this.add(id, "me", "Lee");
        records.put(id, sgf);
        ids.add(id);
      }
      OpeningImporter.Report report =
          new OpeningImporter.Report(ids.size(), ids.size(), 0, 0, false, List.of(), ids);
      return new ProgressFeed.Fetch() {
        @Override
        public OpeningImporter.Report await() {
          return report;
        }

        @Override
        public void cancel() {}
      };
    }

    @Override
    public void describe(int id, GameMetadata metadata) throws IOException {
      Files.writeString(dir.resolve("library.json"), "{}");
      games.replaceAll(
          g -> g.id() == id ? new OpeningDatabase.GameRef(id, metadata, g.hasRecord()) : g);
    }

    @Override
    public void remove(Set<Integer> ids) {
      games.removeIf(g -> ids.contains(g.id()));
    }

    @Override
    public GamesForPhone.Scout scout() {
      return new GamesForPhone.Scout() {
        @Override
        public ScoutState state() {
          return scouting;
        }

        @Override
        public void on(boolean on) {
          scouting = new ScoutState(on, scouting.depth(), 0, 3, ScoutState.Doing.WAITING, "");
        }

        @Override
        public void depth(int depth) {
          scouting = new ScoutState(scouting.on(), depth, 0, 3, ScoutState.Doing.WAITING, "");
        }
      };
    }

    @Override
    public String load(int gameId) {
      return records.get(gameId);
    }

    @Override
    public ProgressFeed.Fetch fetch(
        List<String> accounts, int most, LocalDate day, OpeningImporter.Progress progress) {
      throw new UnsupportedOperationException();
    }
  }

  @BeforeEach
  void open() {
    answers = new AnswerLog(dir.resolve("answers.jsonl"));
    grades = RatingStore.open(dir.resolve(RatingEngine.FOLDER));
    Library library = new Library();
    progress =
        new ProgressForPhone(
            () -> empty ? null : library,
            () -> answers,
            new ProgressTexts(ResourceBundle.getBundle("l10n.DisplayStrings", Locale.US)),
            own,
            () -> now);
  }

  @AfterEach
  void close() {
    progress.close();
    answers.close();
  }

  private void add(int id, String black, String white) {
    records.put(id, FakeKataGo.game(100 + id, black, white, "B+R", ""));
    games.add(
        0,
        new OpeningDatabase.GameRef(
            id,
            new GameMetadata(
                black,
                white,
                "",
                "",
                "2026-12-0" + id,
                "",
                "",
                "",
                "B+R",
                19,
                19,
                "Chinese",
                7.5,
                0,
                "a.sgf"),
            true));
  }

  private void iAm(String name) {
    ProgressSeen.open(LiveProgress.folder(dir)).player(name);
  }

  private JSONObject ask(String what, Object... values) throws Exception {
    JSONObject question = new JSONObject().put("do", what);
    for (int i = 0; i < values.length; i += 2) question.put((String) values[i], values[i + 1]);
    return new JSONObject(progress.answer(question).get(20, TimeUnit.SECONDS).toString());
  }

  /** As the phone does: again and again until the computer has nothing more to do. */
  private JSONObject settled(String have) throws Exception {
    JSONObject said = ask("progress", "have", have);
    for (int i = 0; i < 200 && said.getBoolean("busy"); i++) said = ask("progress", "have", have);
    assertFalse(said.getBoolean("busy"));
    return said;
  }

  @Test
  void anUpdateOnThePhoneHasTheComputerGradeAndSendsTheProgressOnce() throws Exception {
    add(1, "me", "Lee");
    add(2, "Lee", "me");
    iAm("me");
    assertTrue(ask("progress").getBoolean("busy"), "it reads the library first");
    JSONObject before = settled("");
    assertEquals("ungraded", before.getString("missing"));
    assertEquals(2, before.getInt("waiting"));
    assertFalse(before.has("packed"));

    assertTrue(ask("progress", "update", true).getBoolean("busy"));
    JSONObject after = settled("");
    assertEquals("", after.getString("missing"));
    Pocket pocket = Pocket.receive(after.getJSONObject("packed"), phone, TODAY);
    assertEquals(2, pocket.progress(Training.Log.NONE, TODAY).games().size());
    assertFalse(ask("progress", "have", after.getString("mark")).has("packed"));
  }

  @Test
  void theTrainingOfBothCountsOnBoth() throws Exception {
    add(1, "me", "Lee");
    iAm("me");
    answers.add(answer(8));
    try (AnswerLog there = new AnswerLog(phone.resolve("answers.jsonl"))) {
      there.add(answer(9));
      JSONObject said =
          ask(
              "answers",
              "answers",
              new JSONArray(there.since(0)),
              "from",
              0,
              "days",
              new JSONArray().put(TODAY.minusDays(3).toEpochDay()));
      assertEquals(2, answers.all().size());
      assertEquals(2, said.getInt("count"));
      List<String> lines = new ArrayList<>();
      said.getJSONArray("answers").forEach(line -> lines.add((String) line));
      there.take(lines);
      assertEquals(answers.all(), there.all());
      assertEquals(Set.of(TODAY.minusDays(3)), PlayDays.open(LiveProgress.folder(dir)).days());
      assertEquals(0, ask("answers", "from", 2).getJSONArray("answers").length());
      assertEquals(0, opened, "for that the library is not read");
      assertEquals(2, ask("progress", "from", 7).getJSONArray("answers").length());
    }
  }

  private static AnswerLog.Answer answer(int hour) {
    Instant at = Instant.parse("2026-12-24T00:00:00Z").plusSeconds(3600L * hour);
    return new AnswerLog.Answer(at, "puzzle", "p" + hour, "", "", true, 1, 0, "", 0, "", 900);
  }

  @Test
  void playersAreFoundAndTheirGamesGraded() throws Exception {
    add(1, "me", "Lee");
    add(2, "Lee", "me");
    add(3, "Park", "Lee");
    iAm("me");
    settled("");
    ask("progress", "update", true);
    settled("");

    JSONObject all = ask("players", "sort", ProgressPeople.Sort.GAMES.ordinal());
    assertEquals(3, all.getInt("count"));
    assertEquals("Lee", all.getJSONArray("rows").getJSONArray(0).getString(1));
    assertEquals("me", all.getString("me"));
    JSONObject found = ask("players", "find", "PAR");
    assertEquals(1, found.getInt("count"));
    assertEquals(3, found.getJSONArray("rows").getJSONArray(0).length(), "without a grade");

    JSONObject lee = ask("person", "who", "lee");
    assertEquals(2, PocketPlayer.player(lee.getJSONObject("player")).games().size());
    assertEquals(1, lee.getInt("waiting"));
    assertFalse(lee.getBoolean("hung"));
    ask("grade", "who", "lee");
    settled("");
    assertEquals(0, ask("person", "who", "lee").getInt("waiting"));
    assertEquals(records.get(3), ask("record", "game", 3).getString("sgf"));
    assertNull(progress.answer(new JSONObject().put("do", "dance")));
    CompletableFuture<JSONObject> gone =
        progress.answer(new JSONObject().put("do", "person").put("who", "nobody"));
    assertThrows(ExecutionException.class, () -> gone.get(20, TimeUnit.SECONDS));
  }

  @Test
  void theHousesGoToThePhone() throws Exception {
    for (int i = 1; i <= 20; i++) add(i, "me", "Lee");
    iAm("me");
    settled("");
    ask("progress", "update", true);
    Houses there = Houses.open(settled("").getJSONObject("packed").getJSONObject("houses"));
    assertEquals("me", there.me());
    assertEquals(20, there.member("me").sorting().games());
    assertFalse(there.member("me").sorting().walk().isEmpty(), "with how it was found");
    assertNotNull(there.member("lee"));
  }

  @Test
  void aNewPlayerAndNewGamesAreNoticed() throws Exception {
    add(1, "me", "Lee");
    assertEquals("nobody", settled("").getString("missing"));
    ask("me", "name", "me");
    assertEquals("ungraded", settled("").getString("missing"));
    assertEquals("me", ProgressSeen.open(LiveProgress.folder(dir)).player());
    // picked in the progress window meanwhile
    iAm("Nobody else");
    assertEquals("nobody", settled("").getString("missing"));
    iAm("me");
    settled("");
    assertEquals(1, opened);

    add(2, "me", "Lee");
    Files.writeString(dir.resolve("library.json"), "{}");
    ask("progress");
    assertEquals(1, opened, "not at every question");
    now += ProgressForPhone.AGAIN_MILLIS + 1;
    settled("");
    assertEquals(2, settled("").getInt("waiting"));
    assertEquals(2, opened);
  }

  /** What the phone's page of games shows once the computer is done. */
  private ProgressGames shownGames() throws Exception {
    // the feed begins a moment after it was asked, and is heard another moment later
    JSONObject said = ask("games");
    for (int i = 0, calm = 0; i < 400 && calm < 5; i++) {
      calm = said.getBoolean("busy") ? 0 : calm + 1;
      said = ask("games");
    }
    assertFalse(ask("games", "have", said.getString("mark")).has("games"), "only once");
    return PocketGames.open(said.getJSONObject("games"));
  }

  private static JSONArray part(String name, String content, boolean more) {
    byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
    return new JSONArray().put(name).put(Base64.getEncoder().encodeToString(bytes)).put(more);
  }

  @Test
  void kifusOfThePhoneComeInAndGoOutAgain() throws Exception {
    add(1, "me", "Lee");
    iAm("me");
    assertEquals(1, shownGames().rows().size());
    String one = FakeKataGo.game(120, "me", "Lee", "B+R", "");
    String two = FakeKataGo.game(130, "me", "Lee", "B+R", "");
    JSONArray first = new JSONArray().put(part("2025-03-04.sgf", one.substring(0, 50), false));
    assertTrue(
        ask("games", "act", "bring", "first", true, "last", false, "files", first).isEmpty());
    JSONArray last =
        new JSONArray()
            .put(part("2025-03-04.sgf", one.substring(50), true))
            .put(part("../../2025-03-04.sgf", two, false));
    ask("games", "act", "bring", "first", false, "last", true, "files", last);
    ProgressGames shown = shownGames();
    assertEquals(List.of(one, two), List.of(records.get(2), records.get(3)));
    for (Path file : came) {
      assertEquals("2025-03-04.sgf", file.getFileName().toString(), "its date is read from it");
      assertFalse(Files.exists(file), "they are not needed any more");
    }
    assertEquals(3, shown.rows().size());
    assertEquals(Set.of(2, 3), shown.arrival().ids());

    // a correction of its own does not count as somebody else's change
    now += ProgressForPhone.AGAIN_MILLIS + 1;
    ask("games", "act", "date", "game", 2, "day", "2025-03-05");
    shown = shownGames();
    assertTrue(shown.arrival().undo());
    assertEquals(1, opened, "the library is not read again for that");
    assertEquals(
        LocalDate.of(2025, 3, 5),
        shown.rows().stream().filter(r -> r.id() == 2).findFirst().orElseThrow().day());
    ask("games", "act", "undo");
    assertEquals(1, shownGames().rows().size());

    ask("games", "act", "take", "sgf", one, "board", true);
    assertEquals(2, shownGames().rows().size());
    assertEquals(List.of("Game from the board"), labels);
  }

  @Test
  void theSearchInTheOpponentsGamesIsSwitchedFromThePhone() throws Exception {
    add(1, "me", "Lee");
    iAm("me");
    ask("games", "act", "opponents", "on", true);
    JSONObject said = ask("games", "act", "depth", "depth", 2);
    assertEquals(
        new ScoutState(true, 2, 0, 3, ScoutState.Doing.WAITING, ""),
        PocketGames.scout(said.getJSONArray("opponents")));
  }

  @Test
  void aFilesNameOnThePhoneIsMadeOneForThisComputer() {
    assertEquals("a_b_ 2025_3_4.sgf", GamesForPhone.name("C:\\kifu/a:b? 2025*3|4.sgf"));
    assertEquals("_nul.sgf", GamesForPhone.name("nul.sgf"));
    assertEquals("_", GamesForPhone.name(".."));
    assertEquals(120, GamesForPhone.name("a".repeat(200) + ".sgf").length());
  }

  @Test
  void aComputerWithoutGamesSaysSo() {
    empty = true;
    CompletableFuture<JSONObject> asked = progress.answer(new JSONObject().put("do", "progress"));
    ExecutionException e =
        assertThrows(ExecutionException.class, () -> asked.get(20, TimeUnit.SECONDS));
    assertTrue(e.getCause().getMessage().contains("no games"));
  }
}
