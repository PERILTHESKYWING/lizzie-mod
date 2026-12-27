package featurecat.lizzie.boss;

import featurecat.lizzie.mygames.AnalysedGame;
import featurecat.lizzie.mygames.MyGame;
import featurecat.lizzie.mygames.MyGames;
import featurecat.lizzie.practice.Puzzle;
import featurecat.lizzie.practice.PuzzlePool;
import featurecat.lizzie.practice.PuzzleRating;
import featurecat.lizzie.study.AnswerLog;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyRank;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.DoubleSupplier;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The nine offers of one fight with the Fox: first those the player fell for in their own games,
 * then some of real games that the app brings or found, from easy to hard, most of them tricks.
 */
public final class TrickFinder {
  /**
   * How likely the player gets each offer right at the first try. With a second look at those they
   * missed, 52 of 100 players win such a fight.
   */
  static final double[] CHANCES = {.8, .75, .7, .6, .55, .5, .45, .4, .4};

  /** So many of the nine are honest. */
  static final int HONEST = 3;

  /** At most this many of the player's own mistakes in one fight, or it is no surprise any more. */
  static final int OWN = 4;

  /** Nothing comes again while it is among the last so many offers. */
  static final int FRESH = 45;

  /** The player's mistakes are looked for in so many of their newest games. */
  private static final int GAMES = 20;

  /** So many puzzles of the pool are made into offers for one fight. */
  private static final int FROM_POOL = 3;

  /** A move of the opponent's that cost them this much was a trick, if it worked. */
  private static final double RISKED = 1;

  private static final Logger LOG = LoggerFactory.getLogger(TrickFinder.class);

  private final MyGames games;
  private final PuzzlePool pool;
  private final TrickMaker maker;
  private final DoubleSupplier random;

  /**
   * @param maker makes offers of the pool's puzzles, or null where there is no engine to ask
   * @param random uniform in [0, 1)
   */
  public TrickFinder(MyGames games, PuzzlePool pool, TrickMaker maker, DoubleSupplier random) {
    this.games = games;
    this.pool = pool;
    this.maker = maker;
    this.random = random;
  }

  /**
   * The offers for a fight on the mountain of rank {@code level}. It does not fail: what the engine
   * cannot say is left out.
   *
   * @param answers all of the player's answers, the oldest first
   */
  public CompletableFuture<List<Trick>> nine(
      int level, List<AnswerLog.Answer> answers, StudyEngine.Job job) {
    double rating = rating(level, answers);
    Map<String, Integer> last = lastOffered(answers);
    return CompletableFuture.supplyAsync(() -> own(rating, last))
        .thenCompose(
            own ->
                fromPool(level, rating, answers, job)
                    .thenApply(
                        found -> {
                          List<Trick> others = new ArrayList<>(found);
                          others.addAll(shipped());
                          return choose(own, others, rating, last, random);
                        }));
  }

  /**
   * Where the fight's middle lies: at the mountain's rank, moved half of the way to the player's
   * own puzzle rating as far as that is known.
   */
  static double rating(int level, List<AnswerLog.Answer> answers) {
    StudyRank rank = new StudyRank(level);
    double middle = PuzzleRating.of(rank);
    PuzzleRating own =
        PuzzleRating.after(rank, answers.stream().filter(a -> a.kind().equals("puzzle")).toList());
    double known = 1 - Math.pow(Math.min(1, own.deviation() / 300), 2);
    return middle + Math.max(-150, Math.min(150, known * (own.value() - middle) / 2));
  }

  /** How many offers ago each one was made last. */
  static Map<String, Integer> lastOffered(List<AnswerLog.Answer> answers) {
    Map<String, Integer> last = new HashMap<>();
    int ago = 0;
    for (int i = answers.size() - 1; i >= 0; i--) {
      if (!answers.get(i).kind().equals(TailFight.OFFER)) continue;
      last.putIfAbsent(answers.get(i).game(), ago++);
    }
    return last;
  }

  /** What the player fell for in their own games: tricks first, then the costliest mistakes. */
  private List<Trick> own(double rating, Map<String, Integer> last) {
    record Found(Trick trick, boolean set) {}
    List<Found> found = new ArrayList<>();
    if (games == null) return List.of();
    List<MyGame> newest =
        games.games().stream().filter(g -> !g.mistakes().isEmpty()).limit(GAMES).toList();
    for (MyGame game : newest) {
      try {
        AnalysedGame analysed = games.analysed(game);
        if (analysed == null) continue;
        for (MyGame.Mistake mistake : game.biggest()) {
          int number = mistake.number();
          TrickMaker.own(analysed, number, (int) Math.round(rating))
              .filter(trick -> !last.containsKey(trick.id()))
              .ifPresent(
                  trick ->
                      found.add(new Found(trick, TrickMaker.risked(analysed, number) >= RISKED)));
        }
      } catch (IOException e) {
        LOG.warn("The Fox does not get to see the game {}", game.id(), e);
      }
    }
    found.sort(
        Comparator.comparing((Found f) -> !f.set()).thenComparingDouble(f -> -f.trick().cost()));
    List<Trick> chosen = new ArrayList<>();
    Set<String> from = new HashSet<>();
    for (Found f : found) if (from.add(f.trick().puzzle().game().id())) chosen.add(f.trick());
    for (Found f : found) if (!chosen.contains(f.trick())) chosen.add(f.trick());
    return chosen;
  }

  private CompletableFuture<List<Trick>> fromPool(
      int level, double rating, List<AnswerLog.Answer> answers, StudyEngine.Job job) {
    if (pool == null || maker == null) return CompletableFuture.completedFuture(List.of());
    Set<String> known = new HashSet<>();
    for (AnswerLog.Answer answer : answers) known.add(answer.game());
    for (Trick trick : shipped()) known.add(trick.id());
    List<Puzzle> fresh =
        pool.all().stream()
            .filter(p -> !known.contains(p.id()))
            .sorted(Comparator.comparingDouble(p -> Math.abs(p.rating() - rating)))
            .limit(FROM_POOL)
            .toList();
    StudyRank rank = new StudyRank(level);
    List<CompletableFuture<Optional<Trick>>> asked =
        fresh.stream()
            .map(p -> maker.trick(p, rank, job).exceptionally(failure -> Optional.empty()))
            .toList();
    return CompletableFuture.allOf(asked.toArray(new CompletableFuture<?>[0]))
        .thenApply(all -> asked.stream().flatMap(a -> a.join().stream()).toList());
  }

  /**
   * Nine offers in the order they are made.
   *
   * @param own what the player fell for themselves, the best first
   * @param others offers to fill up with, honest ones among them
   * @param last how many offers ago each one was made last
   */
  static List<Trick> choose(
      List<Trick> own,
      List<Trick> others,
      double rating,
      Map<String, Integer> last,
      DoubleSupplier random) {
    int count = CHANCES.length;
    Set<Integer> honest = honest(random);
    List<Integer> lies = new ArrayList<>();
    for (int i = 0; i < count; i++) if (!honest.contains(i)) lies.add(i);
    Trick[] chosen = new Trick[count];
    // The player's own mistakes lie in the middle of the fight and at its end, never one by one.
    int from = Math.max(0, lies.size() - OWN);
    for (int i = 0; i < Math.min(OWN, own.size()); i++) {
      chosen[lies.get(from + i)] = own.get(i);
    }
    Set<String> used = new HashSet<>();
    for (Trick trick : chosen) if (trick != null) used.add(trick.id());
    for (int i = 0; i < count; i++) {
      if (chosen[i] != null) continue;
      double wanted = rating + 400 * Math.log10(1 / CHANCES[i] - 1);
      Trick best = nearest(others, honest.contains(i), wanted, used, last);
      // Without an honest one left, one more trick does, and the other way round.
      if (best == null) best = nearest(others, !honest.contains(i), wanted, used, last);
      if (best == null) continue;
      chosen[i] = best;
      used.add(best.id());
    }
    List<Trick> nine = new ArrayList<>();
    for (Trick trick : chosen) if (trick != null) nine.add(trick);
    return nine;
  }

  /** Which of the nine are honest: anywhere, but never two in a row and never the first. */
  private static Set<Integer> honest(DoubleSupplier random) {
    Set<Integer> places = new HashSet<>();
    int width = (CHANCES.length - 1) / HONEST;
    int before = -1;
    for (int i = 0; i < HONEST; i++) {
      int first = Math.max(before + 2, 1 + i * width);
      int end = i == HONEST - 1 ? CHANCES.length : 1 + (i + 1) * width;
      before = first + (int) (random.getAsDouble() * Math.max(1, end - first));
      places.add(before);
    }
    return places;
  }

  private static Trick nearest(
      List<Trick> from,
      boolean honest,
      double rating,
      Set<String> used,
      Map<String, Integer> last) {
    Trick best = null;
    double least = Double.POSITIVE_INFINITY;
    for (Trick trick : from) {
      if (trick.isHonest() != honest || used.contains(trick.id())) continue;
      double off = Math.abs(trick.puzzle().rating() - rating);
      Integer ago = last.get(trick.id());
      if (ago != null) off += ago < FRESH ? 10_000 - ago : 300;
      if (off < least) {
        least = off;
        best = trick;
      }
    }
    return best;
  }

  /** The offers that come with the app, one JSON object per line. */
  static synchronized List<Trick> shipped() {
    if (shipped == null) {
      try (InputStream in = TrickFinder.class.getResourceAsStream("/boss/tricks.jsonl")) {
        List<Trick> read = new ArrayList<>();
        for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
          if (!line.isBlank()) read.add(Trick.read(new JSONObject(line)));
        }
        shipped = List.copyOf(read);
      } catch (IOException e) {
        throw new UncheckedIOException(e);
      }
    }
    return shipped;
  }

  private static List<Trick> shipped;
}
