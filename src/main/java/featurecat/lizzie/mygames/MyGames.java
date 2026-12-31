package featurecat.lizzie.mygames;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.OpeningImporter;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.explorer.SgfReader;
import featurecat.lizzie.study.GameMoves;
import featurecat.lizzie.study.GameStudy;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyMove;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import org.json.JSONException;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The player's own finished Fox games: looked for every few minutes, downloaded, and analysed, so
 * that a game is ready to be studied soon after it ended. A game that is still going on has no
 * record there and is never touched.
 *
 * <p>Everything but the reading methods runs on one thread of its own; the search itself runs on
 * the study engine's.
 */
public final class MyGames implements AutoCloseable {
  /** Hears what changed, on this class's own thread or the engine's. */
  public interface Listener {
    /** The list, its progress or {@link #problem} changed. */
    void changed();

    /** {@code game} was analysed just now. */
    void ready(MyGame game);
  }

  /** Fox has no account of that name. */
  public static final class NoSuchPlayer extends IOException {
    private static final long serialVersionUID = 1L;

    NoSuchPlayer(String name) {
      super("no Fox account named " + name);
    }
  }

  /** So many of the newest games are fetched at once, the first time as well. */
  static final int NEWEST = 5;

  /** So many games in all are kept to learn the player's habits from; the older ones unanalysed. */
  static final int REMEMBERED = 2000;

  private static final int SHORTEST = 30;
  private static final Logger LOG = LoggerFactory.getLogger(MyGames.class);

  private final Path folder;
  private final Path list;
  private final OpeningImporter.FoxSource source;
  private final StudyEngine engine;
  private final Duration first;
  private final Duration every;
  private final Duration pause;
  private final int remembered;
  private final ScheduledExecutorService thread =
      Executors.newSingleThreadScheduledExecutor(
          r -> {
            Thread t = new Thread(r, "my-games");
            t.setDaemon(true);
            return t;
          });

  // guarded by this
  /** By account and id: two players who are followed may have met. */
  private final Map<String, MyGame> games = new LinkedHashMap<>();

  private Listener listener;
  private String account = "";
  private Throwable problem;
  private String analysing;
  private double progress;
  private boolean looking;

  /** Only used on {@link #thread}. */
  private String uid = "";

  /** What the records call the player; where the account was given as a number, another name. */
  private String nick = "";

  private ScheduledFuture<?> checks;

  // Older games, read one at a time; only used on the thread

  /** The part of Fox's list that was asked for and not looked at yet. */
  private final Deque<OpeningImporter.FoxGame> older = new ArrayDeque<>();

  /** Where Fox's list goes on, or null when it was read to the end. */
  private String after = "0";

  private ScheduledFuture<?> reading;

  private StudyEngine.Job job = new StudyEngine.Job();

  private volatile boolean held;

  /** The list ends in the middle of a line: the app was stopped while it wrote. */
  private boolean cutOff;

  public MyGames(Path folder, OpeningImporter.FoxSource source, StudyEngine engine) {
    this(folder, source, engine, REMEMBERED);
  }

  /**
   * @param remembered so many games in all are kept, where there is little room
   */
  public MyGames(
      Path folder, OpeningImporter.FoxSource source, StudyEngine engine, int remembered) {
    this(
        folder,
        source,
        engine,
        Duration.ofSeconds(20),
        Duration.ofMinutes(4),
        Duration.ofSeconds(1),
        remembered);
  }

  MyGames(
      Path folder,
      OpeningImporter.FoxSource source,
      StudyEngine engine,
      Duration first,
      Duration every,
      Duration pause,
      int remembered) {
    this.folder = folder;
    this.list = folder.resolve("games.jsonl");
    this.source = source;
    this.engine = engine;
    this.first = first;
    this.every = every;
    this.pause = pause;
    this.remembered = remembered;
    load();
  }

  private void load() {
    if (!Files.exists(list)) return;
    try {
      String text = Files.readString(list, StandardCharsets.UTF_8);
      cutOff = !text.isEmpty() && !text.endsWith("\n");
      for (String line : text.lines().toList()) {
        if (line.isBlank()) continue;
        try {
          MyGame game = MyGame.read(new JSONObject(line));
          games.put(key(game.account(), game.id()), game);
        } catch (JSONException | IllegalArgumentException e) {
          LOG.warn("Skipped a game that cannot be read", e);
        } catch (java.time.DateTimeException e) {
          LOG.warn("Skipped a game with a broken date", e);
        }
      }
    } catch (IOException e) {
      LOG.warn("The games in {} could not be read", list, e);
    }
  }

  private static String key(String account, String id) {
    return account.toLowerCase(Locale.ROOT) + "\n" + id;
  }

  public synchronized void listen(Listener listener) {
    this.listener = listener;
  }

  /** Follows the player called {@code name} from now on, or nobody when it is empty. */
  public void follow(String name) {
    String wanted = name == null ? "" : name.trim();
    synchronized (this) {
      if (wanted.equals(account)) return;
      account = wanted;
      problem = null;
      looking = !wanted.isEmpty();
    }
    onThread(
        () -> {
          if (checks != null) checks.cancel(false);
          checks = null;
          job.cancel();
          job = new StudyEngine.Job();
          if (reading != null) reading.cancel(false);
          reading = null;
          older.clear();
          after = "0";
          uid = "";
          nick = "";
          synchronized (this) {
            analysing = null;
          }
          if (wanted.isEmpty()) return;
          checks =
              thread.scheduleWithFixedDelay(
                  this::check, first.toMillis(), every.toMillis(), TimeUnit.MILLISECONDS);
        });
    tellChanged();
  }

  /** Looks for new games now instead of waiting for the next time. */
  public void look() {
    synchronized (this) {
      if (account.isEmpty()) return;
      looking = true;
    }
    tellChanged();
    onThread(this::check);
  }

  private void onThread(Runnable work) {
    try {
      thread.execute(work);
    } catch (RejectedExecutionException e) {
      LOG.debug("The app is closing");
    }
  }

  public synchronized String account() {
    return account;
  }

  /** The player's games worth a look, newest first. */
  public List<MyGame> games() {
    return all().stream().filter(g -> g.state() != MyGame.State.OLDER).toList();
  }

  /** {@link #games} and the older ones that are only there to learn habits from, newest first. */
  public synchronized List<MyGame> all() {
    return games.values().stream()
        .filter(g -> g.account().equalsIgnoreCase(account) && g.state() != MyGame.State.SKIPPED)
        .sorted(newest())
        .toList();
  }

  /** Fox numbers its games by the time they started. */
  private static Comparator<MyGame> newest() {
    Comparator<MyGame> byDate =
        Comparator.comparing(
            MyGame::date, Comparator.nullsFirst(Comparator.<LocalDate>naturalOrder()));
    return byDate.thenComparing(MyGame::id).reversed();
  }

  /** What kept the last look from working, or null. */
  public synchronized Throwable problem() {
    return problem;
  }

  /** Whether it is asking Fox for a list right now, or about to for a new name. */
  public synchronized boolean isLooking() {
    return looking;
  }

  /** The share of {@code game} that is analysed, from 0 to 1, or -1 while it waits its turn. */
  public synchronized double progress(MyGame game) {
    return game.id().equals(analysing) ? progress : -1;
  }

  /** The record of {@code game}, with its analysis once it is ready. */
  public Path file(MyGame game) {
    return folder.resolve(game.id() + ".sgf");
  }

  /** The moves of {@code game}, or null when its record cannot be read as a game. */
  public PlayedGame played(MyGame game) throws IOException {
    String sgf = Files.readString(file(game), StandardCharsets.UTF_8);
    GameMetadata info = metadata(sgf);
    return info == null ? null : PlayedGame.read(game.id(), info, sgf);
  }

  /** {@code game} with what KataGo said about it, or null when its record cannot be read. */
  public AnalysedGame analysed(MyGame game) throws IOException {
    return AnalysedGame.read(game.id(), Files.readString(file(game), StandardCharsets.UTF_8));
  }

  /** Lets the engine rest while it is wanted elsewhere, such as in a game against it. */
  public void hold(boolean value) {
    held = value;
  }

  /** The player has looked at {@code game}. */
  public void opened(MyGame game) {
    if (game.opened()) return;
    onThread(
        () -> {
          keep(game.looked());
          tellChanged();
        });
  }

  // On its own thread

  private void check() {
    String name;
    synchronized (this) {
      name = account;
      looking = true;
    }
    Throwable failure = null;
    try {
      if (uid.isEmpty()) uid = source.findUid(name);
      if (uid == null || uid.isEmpty()) {
        uid = "";
        throw new NoSuchPlayer(name);
      }
      if (nick.isEmpty()) nick = source.nick(name, uid);
      List<OpeningImporter.FoxGame> newest = source.games(uid, "0");
      for (OpeningImporter.FoxGame game : newest.subList(0, Math.min(NEWEST, newest.size()))) {
        boolean known;
        synchronized (this) {
          if (!name.equals(account))
            return; // another player is followed now, with a look of theirs
          known = games.containsKey(key(name, game.id()));
        }
        if (!known) fetch(name, game, false);
      }
    } catch (OpeningImporter.Later e) {
      e.then(() -> onThread(this::check));
      return;
    } catch (IOException | RuntimeException e) {
      LOG.info("Fox games of the player: {}", e.toString());
      failure = e;
    }
    synchronized (this) {
      if (!name.equals(account)) return;
      looking = false;
      problem = failure;
    }
    tellChanged();
    analyseNext();
    if (failure == null && reading == null) readOlder();
  }

  /** Fetches one older game and comes back for the next after a pause, until there are enough. */
  private void readOlder() {
    reading = null;
    String name;
    synchronized (this) {
      name = account;
      if (uid.isEmpty() || all().size() >= remembered) return;
      // Usable or not, so many are known: the rest is no better.
      if (games.values().stream().filter(g -> g.account().equalsIgnoreCase(name)).count()
          >= 3L * remembered) {
        return;
      }
    }
    OpeningImporter.FoxGame next = null;
    try {
      next = nextOlder();
      if (next == null) return;
      fetch(name, next, true);
    } catch (OpeningImporter.Later e) {
      if (next != null) older.addFirst(next);
      e.then(() -> onThread(this::readOlder));
      return;
    } catch (IOException | RuntimeException e) {
      LOG.info("Older Fox games of the player: {}", e.toString()); // the next look goes on
      return;
    }
    reading = thread.schedule(this::readOlder, pause.toMillis(), TimeUnit.MILLISECONDS);
  }

  /** The next game of Fox's list that is not known, or null at its end. */
  private OpeningImporter.FoxGame nextOlder() throws IOException {
    while (true) {
      while (!older.isEmpty()) {
        OpeningImporter.FoxGame game = older.poll();
        synchronized (this) {
          if (!games.containsKey(key(account, game.id()))) return game;
        }
      }
      if (after == null) return null;
      List<OpeningImporter.FoxGame> page = source.games(uid, after);
      boolean newest = after.equals("0"); // the first ones are the looks' own
      older.addAll(newest ? page.subList(Math.min(NEWEST, page.size()), page.size()) : page);
      String last = page.isEmpty() ? after : page.get(page.size() - 1).id();
      after = last.equals(after) ? null : last;
    }
  }

  private void fetch(String name, OpeningImporter.FoxGame listed, boolean old) throws IOException {
    if (!listed.id().matches("[0-9A-Za-z_-]{1,64}")) return; // it becomes a file name
    String sgf = there(listed.id()); // fetched for another account
    if (sgf == null) sgf = source.toSgf(source.download(listed.id()));
    MyGame game = read(name, nick, listed, sgf);
    if (game == null) return; // not over yet: it is asked for again
    if (old) game = game.older();
    if (game.state() != MyGame.State.SKIPPED) write(file(game), sgf);
    keep(game);
    if (!old) tellChanged();
  }

  /** The record of a game that was fetched before, or null when there is none that can be read. */
  private String there(String id) {
    try {
      String sgf = Files.readString(folder.resolve(id + ".sgf"), StandardCharsets.UTF_8);
      GameMetadata info = metadata(sgf);
      return info == null || PlayedGame.read(id, info, sgf) == null ? null : sgf;
    } catch (IOException e) {
      return null;
    }
  }

  /** The game as that of the account, called {@code nick} there; null while it has no result. */
  static MyGame read(String account, String nick, OpeningImporter.FoxGame listed, String sgf) {
    GameMetadata info = metadata(sgf);
    if (info == null || info.result().isBlank()) return null;
    PlayedGame played = PlayedGame.read(listed.id(), info, sgf);
    boolean black = same(info.blackPlayer(), nick);
    boolean mine = black || same(info.whitePlayer(), nick);
    boolean good =
        mine
            && played != null
            && played.length() >= SHORTEST
            && info.width() == 19
            && info.height() == 19;
    char winner = Character.toUpperCase(info.result().charAt(0));
    MyGame.Result result =
        winner == 'B' || winner == 'W'
            ? (winner == 'B') == black ? MyGame.Result.WON : MyGame.Result.LOST
            : MyGame.Result.DRAW;
    return new MyGame(
        account,
        listed.id(),
        listed.date(),
        black,
        black ? info.whitePlayer() : info.blackPlayer(),
        black ? info.whiteRank() : info.blackRank(),
        result,
        played == null ? 0 : played.length(),
        good ? MyGame.State.WAITING : MyGame.State.SKIPPED,
        List.of(),
        false);
  }

  private static GameMetadata metadata(String sgf) {
    try {
      List<SgfReader.Node> roots = SgfReader.parse(sgf);
      return roots.isEmpty() ? null : GameMetadata.of(roots.get(0), "fox");
    } catch (IllegalArgumentException e) {
      return null;
    }
  }

  private static boolean same(String player, String name) {
    return player.trim().equalsIgnoreCase(name.trim());
  }

  private void analyseNext() {
    MyGame next;
    synchronized (this) {
      if (analysing != null) return;
      next =
          games().stream().filter(g -> g.state() == MyGame.State.WAITING).findFirst().orElse(null);
      if (next == null) return;
      analysing = next.id();
      progress = 0;
    }
    StudyEngine.Job own = job;
    String sgf = there(next.id());
    if (sgf == null) {
      LOG.info("The record of game {} is gone", next.id());
      synchronized (this) {
        games.remove(key(next.account(), next.id())); // the next look fetches it again
        analysing = null;
      }
      tellChanged();
      analyseNext();
      return;
    }
    try {
      PlayedGame played = PlayedGame.read(next.id(), metadata(sgf), sgf);
      GameAnalysis analysis = new GameAnalysis(played);
      analysis
          .run(engine, own, () -> held, this::progressed)
          .whenComplete((done, failure) -> onThread(() -> over(next, own, analysis, sgf, failure)));
    } catch (RuntimeException e) {
      LOG.warn("Game {} could not be read back", next.id(), e);
      over(next, own, null, null, e);
    }
  }

  private void progressed(double share) {
    boolean told;
    synchronized (this) {
      told = (int) (share * 100) != (int) (progress * 100);
      progress = share;
    }
    if (told) tellChanged();
  }

  private void over(
      MyGame game, StudyEngine.Job own, GameAnalysis analysis, String sgf, Throwable failure) {
    if (own != job) return;
    Throwable wrong = failure;
    MyGame ready = null;
    if (wrong == null) {
      try {
        write(file(game), analysis.record(sgf));
        ready = game.analysed(mistakes(analysis.moves(game.black())));
        keep(ready);
      } catch (IOException | RuntimeException e) {
        wrong = e;
      }
    }
    synchronized (this) {
      analysing = null;
      if (wrong != null && !GameStudy.isCancelled(wrong)) problem = wrong;
    }
    tellChanged();
    if (ready == null) return; // the next look tries again
    Listener told;
    synchronized (this) {
      told = listener;
    }
    if (told != null) told.ready(ready);
    analyseNext();
  }

  private static List<MyGame.Mistake> mistakes(List<StudyMove> moves) {
    List<MyGame.Mistake> mistakes = new ArrayList<>();
    for (StudyMove move : moves) {
      if (GameMoves.isMistake(move)) {
        mistakes.add(new MyGame.Mistake(move.number(), move.played(), move.pointsLost()));
      }
    }
    return mistakes;
  }

  private void keep(MyGame game) {
    synchronized (this) {
      games.put(key(game.account(), game.id()), game);
    }
    try {
      Files.createDirectories(folder);
      Files.writeString(
          list,
          (cutOff ? "\n" : "") + game.json() + "\n",
          StandardCharsets.UTF_8,
          StandardOpenOption.CREATE,
          StandardOpenOption.APPEND);
      cutOff = false;
    } catch (IOException e) {
      LOG.warn("Game {} could not be noted", game.id(), e);
    }
  }

  private static void write(Path file, String text) throws IOException {
    Files.createDirectories(file.toAbsolutePath().getParent());
    Path next = file.resolveSibling(file.getFileName() + ".new");
    Files.writeString(next, text, StandardCharsets.UTF_8);
    Files.move(next, file, StandardCopyOption.REPLACE_EXISTING);
  }

  private void tellChanged() {
    Listener told;
    synchronized (this) {
      told = listener;
    }
    if (told != null) told.changed();
  }

  /** Stops looking; what was still to be noted is written first. */
  @Override
  public void close() {
    thread.shutdown();
    try {
      if (!thread.awaitTermination(1, TimeUnit.SECONDS)) thread.shutdownNow();
    } catch (InterruptedException e) {
      thread.shutdownNow();
      Thread.currentThread().interrupt();
    }
  }
}
