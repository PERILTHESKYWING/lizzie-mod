package featurecat.lizzie.gui;

import featurecat.lizzie.house.House;
import featurecat.lizzie.logging.LogCategories;
import featurecat.lizzie.phone.PhoneQuestions;
import featurecat.lizzie.progress.PlayDays;
import featurecat.lizzie.progress.Pocket;
import featurecat.lizzie.progress.PocketPlayer;
import featurecat.lizzie.progress.Progress;
import featurecat.lizzie.rating.PlayerRatings;
import featurecat.lizzie.rating.RatingStore;
import featurecat.lizzie.rating.SkillTrack;
import featurecat.lizzie.study.AnswerLog;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The player's progress for their phone. Once the phone asks, it reads the library as the progress
 * window does, sends what comes out ({@link Pocket}), and has the training of both counted on both.
 * When the phone has asked nothing for a while it lets go of everything again. One thread ({@code
 * own}) owns all of it; reading and grading is the {@link ProgressFeed}'s.
 */
final class ProgressForPhone implements PhoneQuestions.More {
  private static final Logger LOG = LoggerFactory.getLogger(LogCategories.REMOTE);

  /** The phone asks again and again while Progress is open; after this long it is closed. */
  static final long REST_MILLIS = 10 * 60_000;

  /** While games are being graded the phone gets new figures no more often than this. */
  static final long PAUSE_MILLIS = 20_000;

  /** The library is looked through again when it changed, but not all the time. */
  static final long AGAIN_MILLIS = 60_000;

  /** So long after the phone had the library changed, the change is taken to be that one. */
  static final long OWN_MILLIS = 30_000;

  /** Answers sent at once; the phone asks for the rest. */
  static final int ANSWERS = 2000;

  static final int ROWS = 60;
  private static final int RECENT = 24;

  /** The library on this computer. */
  interface Library {
    Path folder();

    /**
     * @param post where the view is told
     */
    ProgressFeed feed(ProgressFeed.View view, Consumer<Runnable> post);

    String record(int gameId) throws IOException;

    GamesForPhone.Scout scout();
  }

  private final Supplier<Library> library;
  private final Supplier<AnswerLog> answers;
  private final ProgressTexts texts;
  private final ScheduledExecutorService own;
  private final LongSupplier clock;

  private Library open;
  private Heard heard;
  private long version;
  private long readAt;
  private long readTook;
  private long changedAt = Long.MIN_VALUE / 2;
  private long askedAt;
  private long sentAt;
  private Progress progress;
  private JSONObject packed;
  private String mark = "";
  private ProgressPeople people;
  private final GamesForPhone games;

  /** What the phone shows when there is no progress: "nobody" or "ungraded". */
  private String missing = "";

  private int waiting;

  /**
   * @param library null while there is none
   * @param texts in the phone's language
   */
  ProgressForPhone(
      Supplier<Library> library,
      Supplier<AnswerLog> answers,
      ProgressTexts texts,
      ScheduledExecutorService own,
      LongSupplier clock) {
    this.library = library;
    this.answers = answers;
    this.texts = texts;
    this.own = own;
    this.clock = clock;
    this.games = new GamesForPhone(texts);
  }

  @Override
  public CompletableFuture<JSONObject> answer(JSONObject question) {
    return switch (question.optString("do")) {
      case "progress" -> on(() -> progress(question));
      case "answers" -> done(() -> exchange(question));
      case "players" -> on(() -> players(question));
      case "person" -> on(() -> person(question.getString("who")));
      case "record" -> on(() -> record(question.getInt("game")));
      case "hang" -> work(feed -> feed.hang(List.of(question.getString("name"))));
      case "takeDown" -> tell(feed -> feed.takeDown(question.getString("who")));
      case "grade" -> work(feed -> feed.gradePlayer(question.getString("who")));
      case "stop" -> tell(ProgressFeed::stop);
      case "house" -> tell(feed -> feed.join(House.valueOf(question.getString("house"))));
      case "me" -> on(() -> me(question.getString("name")));
      case "games" -> on(() -> games(question));
      default -> null;
    };
  }

  private interface Work {
    JSONObject get() throws IOException;
  }

  /** With the library open. */
  private CompletableFuture<JSONObject> on(Work work) {
    return done(
        () -> {
          begin();
          return work.get();
        });
  }

  private CompletableFuture<JSONObject> done(Work work) {
    CompletableFuture<JSONObject> answer = new CompletableFuture<>();
    own.execute(
        () -> {
          try {
            answer.complete(work.get());
          } catch (IOException | JSONException | IllegalStateException e) {
            answer.completeExceptionally(e);
          } catch (RuntimeException e) {
            LOG.warn("The phone's question about progress was not answered", e);
            answer.completeExceptionally(e);
          }
        });
    return answer;
  }

  private CompletableFuture<JSONObject> tell(Consumer<ProgressFeed> what) {
    return on(
        () -> {
          what.accept(heard.feed);
          return new JSONObject();
        });
  }

  private CompletableFuture<JSONObject> work(Consumer<ProgressFeed> what) {
    return tell(
        feed -> {
          starts();
          what.accept(feed);
        });
  }

  // ---- on its own thread

  /** Hears one feed; what an older one still says is not listened to. */
  private final class Heard implements ProgressFeed.View {
    ProgressFeed feed;
    String player;
    ProgressFeed.Status status = ProgressFeed.Status.READING;

    /** An import tells how far it is on the library's thread. */
    private void hear(Runnable what) {
      own.execute(
          () -> {
            if (heard == this) what.run();
          });
    }

    @Override
    public void names(List<ProgressFeed.Name> names) {}

    @Override
    public void games(ProgressGames now) {
      hear(() -> games.heard(now));
    }

    @Override
    public void people(ProgressPeople now) {
      hear(
          () -> {
            // the houses go to the phone with everything else
            if (people == null || !people.houses().equals(now.houses())) packed = null;
            people = now;
          });
    }

    @Override
    public void progress(String name, Progress now) {
      hear(
          () -> {
            progress = now;
            packed = null;
            missing = "";
          });
    }

    @Override
    public void nothingGraded(String name, int games) {
      hear(() -> without("ungraded", games));
    }

    @Override
    public void nobody() {
      hear(() -> without("nobody", 0));
    }

    @Override
    public void status(ProgressFeed.Status now) {
      hear(
          () -> {
            status = now;
            if (now.busy()) return;
            version = version(open.folder());
            if (readTook == 0) readTook = Math.max(1, clock.getAsLong() - readAt);
          });
    }

    @Override
    public void searched(double games) {}
  }

  /** The feed says so itself a moment later, but the phone may ask before. */
  private void starts() {
    heard.status = ProgressFeed.Status.READING;
  }

  private void without(String why, int games) {
    progress = null;
    packed = null;
    mark = "";
    missing = why;
    waiting = games;
  }

  /** Opens the library at the first question, and again when it changed since. */
  private void begin() {
    askedAt = clock.getAsLong();
    own.schedule(this::rest, REST_MILLIS + 1000, TimeUnit.MILLISECONDS);
    if (open == null) {
      open = library.get();
      if (open == null) throw new IllegalStateException("This computer has no games yet.");
      read();
      return;
    }
    if (heard.status.busy()) return;
    String player = player();
    if (!player.equals(heard.player)) {
      heard.player = player;
      starts();
      heard.feed.pick(player);
    } else if (askedAt - changedAt > OWN_MILLIS
        && askedAt - readAt > Math.max(AGAIN_MILLIS, 20 * readTook)
        && version(open.folder()) != version) {
      heard.feed.close();
      read();
    }
  }

  private void read() {
    readAt = clock.getAsLong();
    readTook = 0;
    Heard next = new Heard();
    next.player = player();
    next.feed = open.feed(next, own::execute);
    heard = next;
    next.feed.open(next.player);
  }

  /** The one the player picked in the progress window. */
  private String player() {
    return ProgressSeen.open(LiveProgress.folder(open.folder())).player();
  }

  private void rest() {
    if (open == null || clock.getAsLong() - askedAt < REST_MILLIS) return;
    if (heard.status.busy()) {
      own.schedule(this::rest, REST_MILLIS, TimeUnit.MILLISECONDS);
      return;
    }
    heard.feed.close();
    heard = null;
    open = null;
    people = null;
    games.forget();
    without("", 0);
  }

  /** Changes with every kifu that comes in, every grade and every name that is joined. */
  static long version(Path folder) {
    long version = 0;
    for (Path in : List.of(folder, folder.resolve(RatingEngine.FOLDER))) {
      if (!Files.isDirectory(in)) continue;
      try (Stream<Path> files = Files.list(in)) {
        for (Path file : files.filter(Files::isRegularFile).toList()) {
          version = version * 31 + file.getFileName().hashCode();
          version = version * 31 + Files.size(file);
          version = version * 31 + Files.getLastModifiedTime(file).toMillis();
        }
      } catch (IOException e) {
        LOG.debug("Could not look at {}", in, e);
      }
    }
    return version;
  }

  private JSONObject progress(JSONObject question) {
    JSONObject answer = exchange(question);
    if (question.optBoolean("update") && !heard.status.busy()) {
      starts();
      heard.feed.update();
    }
    boolean busy = heard.status.busy();
    answer.put("busy", busy).put("words", ProgressWindow.words(texts, heard.status));
    answer.put("missing", missing).put("waiting", waiting);
    if (progress == null) return answer;
    boolean none = question.optString("have").isEmpty();
    if (busy && !none && clock.getAsLong() - sentAt < PAUSE_MILLIS) return answer;
    if (packed == null) {
      packed = Pocket.pack(progress, LiveProgress.folder(open.folder()));
      if (people != null) packed.put("houses", people.houses().pack());
      mark = RatingStore.digest(packed.toString()).substring(0, 16);
    }
    if (mark.equals(question.optString("have"))) return answer;
    sentAt = clock.getAsLong();
    return answer.put("packed", packed).put("mark", mark);
  }

  /** Takes in what was trained on the phone, and answers with what was trained here. */
  private JSONObject exchange(JSONObject question) {
    Library library = open == null ? this.library.get() : open;
    AnswerLog log = answers.get();
    JSONArray sent = question.optJSONArray("answers");
    if (sent != null) {
      List<String> lines = new ArrayList<>();
      for (int i = 0; i < sent.length(); i++) lines.add(sent.getString(i));
      log.take(lines);
    }
    JSONArray days = question.optJSONArray("days");
    if (days != null && days.length() > 0 && library != null) {
      PlayDays kept = PlayDays.open(LiveProgress.folder(library.folder()));
      for (int i = 0; i < days.length(); i++) kept.add(LocalDate.ofEpochDay(days.getLong(i)));
    }
    int from = question.optInt("from");
    // another computer, or its answers were put away
    if (from > log.count()) from = 0;
    List<String> fresh = log.since(from);
    boolean more = fresh.size() > ANSWERS;
    if (more) fresh = fresh.subList(0, ANSWERS);
    return new JSONObject()
        .put("answers", new JSONArray(fresh))
        .put("count", from + fresh.size())
        .put("more", more);
  }

  private JSONObject busy() {
    return new JSONObject()
        .put("busy", heard.status.busy())
        .put("words", ProgressWindow.words(texts, heard.status));
  }

  private JSONObject players(JSONObject question) {
    if (people == null) return busy();
    int sort = Math.floorMod(question.optInt("sort"), ProgressPeople.Sort.values().length);
    List<ProgressPeople.Person> found =
        people.in(ProgressPeople.Sort.values()[sort]).found(question.optString("find"));
    JSONArray rows = new JSONArray();
    int from = Math.max(0, question.optInt("from"));
    for (ProgressPeople.Person p : found.stream().skip(from).limit(ROWS).toList()) {
      rows.put(row(p));
    }
    return busy().put("rows", rows).put("count", found.size()).put("me", people.me());
  }

  private JSONObject games(JSONObject question) throws IOException {
    if (games.act(question, heard.feed, open.scout())) changedAt = clock.getAsLong();
    // more of the kifus are to come
    if (question.has("last") && !question.getBoolean("last")) return new JSONObject();
    JSONObject answer =
        busy()
            .put("adding", heard.status.work() == ProgressFeed.Work.ADDING)
            .put("opponents", PocketGames.pack(open.scout().state()));
    return games.show(answer, question.optString("have"));
  }

  private JSONArray row(ProgressPeople.Person p) {
    PlayerRatings.Player rated = p.rated();
    JSONArray row = new JSONArray().put(p.id()).put(p.name()).put(p.games());
    if (rated == null) return row;
    JSONArray recent = new JSONArray();
    SkillTrack track = people.tracks().get(p.id());
    if (track != null) {
      List<SkillTrack.Point> points = track.points();
      for (SkillTrack.Point t : points.subList(Math.max(0, points.size() - RECENT), points.size()))
        recent.put(Math.rint(100 * t.hindsight()) / 100);
    }
    return row.put(Math.rint(100 * rated.strength()) / 100)
        .put(Math.rint(100 * rated.margin()) / 100)
        .put(rated.declared())
        .put(recent);
  }

  private JSONObject person(String id) {
    if (people == null) return busy();
    ProgressPeople.Person p = people.person(id);
    if (p == null) throw new IllegalStateException("That player is not on this computer any more.");
    JSONObject answer =
        busy()
            .put("who", p.id())
            .put("name", p.name())
            .put("games", p.games())
            .put("waiting", p.waiting())
            .put("me", people.me())
            .put("hung", people.hung().contains(id));
    SkillTrack track = people.tracks().get(id);
    if (p.rated() == null || track == null) return answer;
    return answer.put("player", PocketPlayer.pack(p.rated(), track));
  }

  private JSONObject record(int game) throws IOException {
    String sgf = open.record(game);
    if (sgf == null) throw new IllegalStateException("That game is not on this computer any more.");
    return new JSONObject().put("sgf", sgf);
  }

  private JSONObject me(String name) {
    if (!name.equals(heard.player)) {
      ProgressSeen.open(LiveProgress.folder(open.folder())).player(name);
      heard.player = name;
      starts();
      heard.feed.pick(name);
    }
    return new JSONObject();
  }

  /** Ends what is going on for the phone. */
  void close() {
    own.execute(
        () -> {
          if (heard != null) heard.feed.close();
          own.shutdownNow();
        });
  }
}
