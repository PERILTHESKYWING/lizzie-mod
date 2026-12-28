package featurecat.lizzie.gui;

import featurecat.lizzie.boss.BoardFight;
import featurecat.lizzie.boss.Boss;
import featurecat.lizzie.boss.BossBook;
import featurecat.lizzie.boss.Challenge;
import featurecat.lizzie.boss.ChallengeFinder;
import featurecat.lizzie.boss.ChallengePool;
import featurecat.lizzie.boss.Fight;
import featurecat.lizzie.boss.Manner;
import featurecat.lizzie.boss.Mirror;
import featurecat.lizzie.boss.RivalFinder;
import featurecat.lizzie.explorer.OpeningDatabase;
import featurecat.lizzie.ghost.Ghost;
import featurecat.lizzie.ghost.GhostMaker;
import featurecat.lizzie.practice.GameShelf;
import featurecat.lizzie.study.StudyRank;
import java.util.EnumSet;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Supplier;
import featurecat.lizzie.boss.TailFight;
import featurecat.lizzie.boss.Trick;
import featurecat.lizzie.boss.TrickFinder;
import featurecat.lizzie.boss.TrickMaker;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.mygames.MyGame;
import featurecat.lizzie.study.StudyEngine;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.swing.SwingUtilities;
import org.json.JSONObject;
import org.slf4j.LoggerFactory;

/** Who fights the player and where: the fight that was left, or a new start for their rank. */
final class BossArena {
  /**
   * What is known of the next fight with a boss.
   *
   * @param last the stone played last, or {@link GoPosition#PASS}
   * @param target the group they fight for, or nothing
   * @param chance how many of 100 players of the rank win it, 0 when nobody knows
   * @param from the start as it was found, or null for the Fox
   */
  record Start(
      GoPosition position, int last, Set<Integer> target, int chance, Challenge from) {}

  /** How long KataGo looks at a move of a fight. */
  private static final int VISITS = 100;

  /** So many games of the player's are looked through for new starts. */
  private static final int GAMES = 60;

  private final PracticeDesk desk;
  private final BossBook book;
  private final ChallengePool pool;
  private final TrickFinder tricks;
  private final RivalFinder rivals;
  private final GhostMaker ghosts;
  private final Map<Boss, Fight> next = new EnumMap<>(Boss.class);

  /** Who is being looked for. */
  private final Set<Boss> away = EnumSet.noneOf(Boss.class);

  private StudyEngine.Job job = new StudyEngine.Job();
  private Mirror mirror;
  private int level = -1;
  private Runnable news = () -> {};

  /**
   * @param folder where the starts that are found are kept
   */
  BossArena(PracticeDesk desk, BossBook book, Path folder) {
    this(
        desk,
        book,
        new ChallengePool(
            folder.resolve("challenges.jsonl"),
            new ChallengeFinder(desk.engine()),
            desk.games(),
            () -> games(desk)));
  }

  BossArena(PracticeDesk desk, BossBook book, ChallengePool pool) {
    this.desk = desk;
    this.book = book;
    this.pool = pool;
    this.tricks =
        new TrickFinder(
            desk.myGames(),
            desk.puzzles(),
            new TrickMaker(desk.engine(), desk.lens(), VISITS),
            Math::random);
    this.rivals = new RivalFinder(desk.myGames(), desk.engine());
    this.ghosts = new GhostMaker(desk.myGames(), new NoLibrary());
  }

  /** The Mirror learns from the player only. */
  private static final class NoLibrary implements GameShelf.Library {
    @Override
    public void games(Consumer<List<OpeningDatabase.GameRef>> result) {
      result.accept(List.of());
    }

    @Override
    public String record(int id) {
      return null;
    }
  }

  private static List<PlayedGame> games(PracticeDesk desk) {
    List<PlayedGame> games = new ArrayList<>();
    for (MyGame game : desk.myGames().all()) {
      if (games.size() == GAMES) break;
      try {
        games.add(desk.myGames().played(game));
      } catch (IOException e) {
        LoggerFactory.getLogger(BossArena.class).warn("A game of the player's is missing", e);
      }
    }
    return games;
  }

  /** What to do when a start was found that was not there before. */
  void onNews(Runnable news) {
    this.news = news;
  }

  /** The player is on the mountain of this rank: everybody gets ready. */
  void open(int level) {
    if (this.level != level) {
      next.clear();
      close();
    }
    if (job.isCancelled()) job = new StudyEngine.Job();
    this.level = level;
    pool.open(level, failure -> SwingUtilities.invokeLater(news));
    look(Boss.FOX, () -> tricks.nine(level, desk.answers().all(), job).thenApply(this::tails));
    look(
        Boss.RIVAL,
        () ->
            rivals
                .next(level, desk.answers().all(), job)
                .thenApply(rival -> rival.map(r -> board(r.challenge(), null)).orElse(null)));
    look(Boss.MIRROR, this::reflection);
  }

  /** Looks for the next fight with somebody the pool knows nothing of. */
  private void look(Boss boss, Supplier<CompletableFuture<? extends Fight>> search) {
    if (next.containsKey(boss) || isWaiting(boss) || !away.add(boss)) return;
    int asked = level;
    search
        .get()
        .whenComplete(
            (fight, failure) ->
                SwingUtilities.invokeLater(
                    () -> {
                      away.remove(boss);
                      if (failure != null || fight == null || asked != level) return;
                      next.put(boss, fight);
                      news.run();
                    }));
  }

  /** The player as their games show them; null while there are too few. */
  private CompletableFuture<Fight> reflection() {
    if (ghosts.ownGames() < Ghost.ENOUGH) return CompletableFuture.completedFuture(null);
    return ghosts
        .own(List.of(), new StudyRank(level))
        .thenApply(
            ghost -> {
              mirror = new Mirror(ghost);
              return board(Mirror.challenge(level, desk.answers().all()), null);
            });
  }

  private TailFight tails(List<Trick> nine) {
    if (nine.isEmpty()) return null;
    return new TailFight(nine, level, desk.engine(), SwingUtilities::invokeLater, VISITS);
  }

  /** Nobody looks at the mountain any more. */
  void close() {
    pool.close();
    job.cancel();
  }

  /** Whether a fight with this boss was left and waits. */
  boolean isWaiting(Boss boss) {
    return book.waiting(boss) != null;
  }

  /** Where the next fight with a boss starts, or null when there is no start yet. */
  Start start(Boss boss) {
    Fight fight = ready(boss);
    if (fight == null) return null;
    Challenge from = fight instanceof BoardFight board ? board.challenge() : null;
    return new Start(
        fight.position(),
        fight.last(),
        from == null ? Set.of() : from.target(),
        from == null ? 0 : from.chance(),
        from);
  }

  /** The next fight with a boss, or null when there is no start yet. */
  Fight fight(Boss boss) {
    Fight fight = ready(boss);
    next.remove(boss);
    return fight;
  }

  private Fight ready(Boss boss) {
    Fight ready = next.get(boss);
    if (ready == null) {
      ready = left(boss);
      if (ready == null && boss != Boss.FOX) {
        ready =
            pool.take(boss, level, book.used()).map(start -> board(start, null)).orElse(null);
      }
      if (ready != null) next.put(boss, ready);
    }
    return ready;
  }

  /** The fight that was left, or null. */
  private Fight left(Boss boss) {
    JSONObject left = book.waiting(boss);
    if (left == null) return null;
    if (boss == Boss.FOX) {
      return TailFight.read(left, desk.engine(), SwingUtilities::invokeLater, VISITS);
    }
    Challenge challenge = Challenge.read(left.getJSONObject("challenge"));
    return challenge == null ? null : board(challenge, left);
  }

  /**
   * @param left the moves that were played already, or null
   */
  BoardFight board(Challenge start, JSONObject left) {
    Manner manner = start.boss() == Boss.MIRROR && mirror != null ? mirror : Manner.USUAL;
    BoardFight fight =
        new BoardFight(
            start, manner, desk.engine(), SwingUtilities::invokeLater, Math::random, VISITS);
    if (left != null) fight.resume(left);
    return fight;
  }

  /** The fight goes on another day where it stands now. */
  void keep(Fight fight) {
    if (fight instanceof BoardFight board) book.keep(fight.boss(), board.json());
    if (fight instanceof TailFight tails) book.keep(fight.boss(), tails.json());
  }

  void over(Fight fight) {
    book.over(
        fight.boss(), fight instanceof BoardFight board ? board.challenge().id() : "fox");
    next.remove(fight.boss());
    if (level >= 0) open(level);
  }
}
