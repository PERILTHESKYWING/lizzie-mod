package featurecat.lizzie.gui;

import featurecat.lizzie.boss.BoardFight;
import featurecat.lizzie.boss.Boss;
import featurecat.lizzie.boss.BossBook;
import featurecat.lizzie.boss.Challenge;
import featurecat.lizzie.boss.ChallengeFinder;
import featurecat.lizzie.boss.ChallengePool;
import featurecat.lizzie.boss.Fight;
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
   */
  record Start(GoPosition position, int last, Set<Integer> target, int chance) {}

  /** How long KataGo looks at a move of a fight. */
  private static final int VISITS = 100;

  /** So many games of the player's are looked through for new starts. */
  private static final int GAMES = 60;

  private final PracticeDesk desk;
  private final BossBook book;
  private final ChallengePool pool;
  private final TrickFinder tricks;
  private final Map<Boss, Fight> next = new EnumMap<>(Boss.class);
  private boolean tricking;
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
    if (this.level != level) next.clear();
    this.level = level;
    pool.open(level, failure -> SwingUtilities.invokeLater(news));
    if (!tricking && !next.containsKey(Boss.FOX) && !isWaiting(Boss.FOX)) lookForTricks();
  }

  private void lookForTricks() {
    tricking = true;
    int asked = level;
    tricks
        .nine(asked, desk.answers().all(), new StudyEngine.Job())
        .whenComplete(
            (nine, failure) ->
                SwingUtilities.invokeLater(
                    () -> {
                      tricking = false;
                      if (failure != null || nine.isEmpty() || asked != level) return;
                      next.put(Boss.FOX, tails(nine));
                      news.run();
                    }));
  }

  private TailFight tails(List<Trick> nine) {
    return new TailFight(nine, level, desk.engine(), SwingUtilities::invokeLater, VISITS);
  }

  /** Nobody looks at the mountain any more. */
  void close() {
    pool.close();
  }

  /** Whether a fight with this boss was left and waits. */
  boolean isWaiting(Boss boss) {
    return book.waiting(boss) != null;
  }

  /** Where the next fight with a boss starts, or null when there is no start yet. */
  Start start(Boss boss) {
    Fight fight = ready(boss);
    if (fight == null) return null;
    boolean onBoard = fight instanceof BoardFight;
    return new Start(
        fight.position(),
        fight.last(),
        onBoard ? ((BoardFight) fight).challenge().target() : Set.of(),
        onBoard ? ((BoardFight) fight).challenge().chance() : 0);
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
    BoardFight fight =
        new BoardFight(
            start, desk.engine(), SwingUtilities::invokeLater, Math::random, VISITS);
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
    if (fight.boss() == Boss.FOX && !tricking) lookForTricks();
  }
}
