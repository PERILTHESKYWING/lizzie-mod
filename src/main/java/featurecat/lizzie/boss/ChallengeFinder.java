package featurecat.lizzie.boss;

import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.practice.WeakGroup;
import featurecat.lizzie.study.StudyAnswer;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyQuery;
import featurecat.lizzie.study.StudyRank;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Finds starts for the fights in real games. A glance at every third position of a game shows which
 * groups are in doubt, where the game is quiet and where it is nearly over; the few places worth it
 * get a longer look, and the human network says whether it is a fair fight for the player's rank.
 * One question at a time, so that a game being played meanwhile hardly notices.
 */
public final class ChallengeFinder {
  /** Where in a game it looks, in moves. */
  private static final int EARLIEST = 36;

  private static final int LATEST = 270;
  private static final int STEP = 3;

  private static final int SURE = 100;
  private static final int LOOK = 50;

  /** So many places are looked at for one boss before the game is given up. */
  private static final int TRIES = 3;

  // Groups

  static final int DRAGON_STONES = 8;
  static final int TIGER_STONES = 6;

  /**
   * The measure of a fight for a group (1: the player gets their way, see {@link Terms}) is at
   * least the first when the player moves first, and at most the second when they look away.
   */
  static final double IN_REACH = 0.7;

  static final double GONE = 0.25;

  /** The group has to be worth so many points, or the game does not hang on it. */
  static final double WORTH = 15;

  /** ... and with the komi of the fight this is how likely who moves first wins. */
  static final double DECIDES = 0.7;

  /** So many moves on, both at their best, looking away must still be a mistake. */
  private static final int LINE = 4;

  // Points

  /** The boss of the quiet game is this far ahead. */
  static final double AHEAD = 3.5;

  static final double FAR_AHEAD = 6;

  /** An even game. */
  static final double EVEN = 1;

  /** The most stones in weak groups in a quiet position. */
  private static final int CALM = 6;

  /** With so many stones in danger it is no endgame yet. */
  private static final int HANGING = 5;

  /** How many points are nobody's yet when 25 to 45 moves are left. */
  private static final int FEWEST_OPEN = 15;

  private static final int MOST_OPEN = 60;

  /** So many separate places along the edge are still open. */
  private static final int EDGES = 3;

  /** The komis a game is played with; the finder takes no others for a fight about points. */
  private static final double[] USUAL = {6.5, 7.5, 5.5, 0.5};

  // The player

  /** How likely players of the rank win from the start, as the human network sees it. */
  static final double HARD = 0.35;

  static final double EASY = 0.6;

  /**
   * Where the player's first move decides about a group, they are the favourite until they miss.
   */
  static final double EASY_GROUP = 0.95;

  /** ... but not one that everybody finds: then the fight is over before it began. */
  static final double FOUND = 0.6;

  private final StudyEngine engine;

  /** Hears why a place was not taken; for whoever sets the numbers above. */
  Consumer<String> notes = note -> {};

  public ChallengeFinder(StudyEngine engine) {
    this.engine = engine;
  }

  /** What one look at a position said, with the side to move as the player. */
  record Glance(int moves, GoPosition position, StudyAnswer answer) {
    boolean black() {
      return position.isBlackToMove();
    }
  }

  /**
   * A group whose life hangs on who moves first.
   *
   * @param first the measure of the fight when the player moves first
   * @param second and when they look away
   */
  record Doubt(Glance glance, Boss boss, Set<Integer> group, double first, double second) {
    double swing() {
      return first - second;
    }
  }

  /**
   * The starts in one game, at most one for each boss.
   *
   * @param level the player's rank, as in {@link StudyRank}
   * @param own whether the player played it
   */
  public CompletableFuture<List<Challenge>> search(
      PlayedGame game, int level, boolean own, StudyEngine.Job job) {
    if (game.start().width() != 19 || game.start().height() != 19) {
      return CompletableFuture.completedFuture(List.of());
    }
    Search search = new Search(game, level, own, job);
    return search
        .glances()
        .thenCompose(
            glances -> {
              List<Challenge> found = new ArrayList<>();
              return search
                  .life(Boss.DRAGON, glances, found)
                  .thenCompose(done -> search.life(Boss.TIGER, glances, found))
                  .thenCompose(done -> search.points(Boss.TORTOISE, glances, found))
                  .thenCompose(done -> search.points(Boss.MONKEY, glances, found))
                  .thenApply(done -> List.copyOf(found));
            });
  }

  /** The search of one game. */
  private final class Search {
    private final PlayedGame game;
    private final int level;
    private final boolean own;
    private final StudyEngine.Job job;
    private final double komi;

    Search(PlayedGame game, int level, boolean own, StudyEngine.Job job) {
      this.game = game;
      this.level = level;
      this.own = own;
      this.job = job;
      this.komi = game.komi(6.5);
    }

    CompletableFuture<List<Glance>> glances() {
      List<Integer> places = new ArrayList<>();
      for (int moves = EARLIEST; moves <= Math.min(LATEST, game.length()); moves += STEP) {
        if (game.moves()[moves - 1] >= 0 && game.after(moves).koPoint() < 0) places.add(moves);
      }
      return each(
          places,
          Integer.MAX_VALUE,
          moves -> {
            GoPosition position = game.after(moves);
            // The side that did not play last, whatever the record says comes next.
            position.setBlackToMove(!game.black()[moves - 1]);
            return engine
                .ask(query(position, komi).ownership().visits(1), job)
                .thenApply(answer -> Optional.of(new Glance(moves, position, answer)));
          });
    }

    private StudyQuery query(GoPosition position, double komi) {
      return StudyQuery.of(position, "chinese", komi);
    }

    CompletableFuture<Void> life(Boss boss, List<Glance> glances, List<Challenge> found) {
      return each(doubtful(boss, glances), Integer.MAX_VALUE, this::doubt)
          .thenCompose(doubts -> each(apart(doubts), 1, this::confirm))
          .thenAccept(found::addAll);
    }

    /** The same place if the boss moved first. */
    private CompletableFuture<Optional<Doubt>> doubt(Doubt open) {
      GoPosition position = open.glance().position().copy();
      position.setBlackToMove(!position.isBlackToMove());
      return engine
          .ask(query(position, komi).ownership().visits(1), job)
          .thenApply(
              answer -> {
                double second = measure(open.boss(), answer, false, open.group());
                Doubt doubt =
                    new Doubt(open.glance(), open.boss(), open.group(), open.first(), second);
                notes.accept(
                    String.format(
                        Locale.ROOT,
                        "   %s at %d: %d stones %.2f %.2f",
                        open.boss(),
                        open.glance().moves(),
                        open.group().size(),
                        doubt.first(),
                        second));
                return doubt.swing() < 0.25 ? Optional.empty() : Optional.of(doubt);
              });
    }

    private CompletableFuture<Optional<Challenge>> confirm(Doubt doubt) {
      GoPosition position = doubt.glance().position();
      return leads(position, komi)
          .thenCompose(
              leads -> {
                double worth = leads[0] - leads[1];
                double fair = halfWay(komi, leads[0], leads[1], position.isBlackToMove());
                if (worth < WORTH / 2) {
                  return no(doubt, "worth %.0f", worth);
                }
                return confirm(doubt, fair, true);
              });
    }

    /** The player's lead when they move first and when the boss does, at a glance. */
    private CompletableFuture<double[]> leads(GoPosition position, double komi) {
      GoPosition other = position.copy();
      other.setBlackToMove(!position.isBlackToMove());
      return engine
          .ask(query(position, komi).ownership().visits(1), job)
          .thenCompose(
              first ->
                  engine
                      .ask(query(other, komi).ownership().visits(1), job)
                      .thenApply(second -> new double[] {first.lead(), -second.lead()}));
    }

    private CompletableFuture<Optional<Challenge>> confirm(
        Doubt doubt, double komi, boolean again) {
      Boss boss = doubt.boss();
      GoPosition position = doubt.glance().position();
      GoPosition other = position.copy();
      other.setBlackToMove(!position.isBlackToMove());
      StudyQuery query = Near.ask(query(position, komi).ownership(), position, doubt.group());
      return engine
          .ask(Near.ask(query(other, komi).ownership(), other, doubt.group()).visits(LOOK), job)
          .thenCompose(
              theirs -> {
                double lost = measure(boss, theirs, false, doubt.group());
                if (lost > GONE + 0.15) return no(doubt, "is safe anyway %.2f", lost);
                return engine
                    .compare(query, SURE, job)
                    .thenCompose(
                        yours -> {
                          Set<Integer> group = group(doubt, yours, theirs);
                          double won = measure(boss, yours, true, group);
                          double gone = measure(boss, theirs, false, group);
                          double worth = yours.bestLead() + theirs.bestLead();
                          double wins = yours.bestWinrate();
                          double loses = 1 - theirs.bestWinrate();
                          String all =
                              String.format(
                                  Locale.ROOT,
                                  "%d stones, first %.2f %.0f%%, second %.2f %.0f%%, worth %.0f,"
                                      + " komi %.1f",
                                  group.size(),
                                  won,
                                  100 * wins,
                                  gone,
                                  100 * loses,
                                  worth,
                                  komi);
                          if (group.size() < least(boss)) return no(doubt, "small: " + all);
                          if (won < IN_REACH) return no(doubt, "out of reach: " + all);
                          if (gone > GONE) return no(doubt, "safe: " + all);
                          if (worth < WORTH) return no(doubt, "cheap: " + all);
                          if (wins < DECIDES || loses > 1 - DECIDES) {
                            double fair =
                                halfWay(
                                    komi,
                                    yours.bestLead(),
                                    -theirs.bestLead(),
                                    position.isBlackToMove());
                            return again && fair != komi
                                ? confirm(doubt, fair, false)
                                : no(doubt, "decides nothing: " + all);
                          }
                          Challenge start = start(boss, doubt.glance().moves(), group, komi);
                          return lasts(start, yours)
                              .thenCompose(
                                  lasts ->
                                      lasts
                                          ? fair(start, yours, all)
                                          : no(doubt, "soon over: " + all));
                        });
              });
    }

    /** The group as the longer looks see it: its stones share one fate. */
    private Set<Integer> group(Doubt doubt, StudyAnswer yours, StudyAnswer theirs) {
      GoPosition position = doubt.glance().position();
      return WeakGroup.groups(position, between(yours, theirs)).stream()
          .map(WeakGroup.Group::stones)
          .max(Comparator.comparingInt(stones -> shared(stones, doubt.group())))
          .filter(stones -> 2 * shared(stones, doubt.group()) > doubt.group().size())
          .orElse(doubt.group());
    }

    /** Whether the player still has to watch the group after a few moves of the best play. */
    private CompletableFuture<Boolean> lasts(Challenge start, StudyAnswer yours) {
      StudyAnswer.Move best = yours.moves().get(0);
      List<String> line = best.line().subList(0, Math.min(LINE, best.line().size() / 2 * 2));
      StudyQuery query = start.query().ownership();
      for (String move : line) query = query.play(move);
      query = query.play("pass");
      GoPosition then = query.position();
      return engine
          .ask(Near.ask(query, then, start.group(then)).visits(LOOK), job)
          .thenApply(
              answer -> {
                double measure = measure(start.boss(), answer, false, start.target());
                notes.accept(
                    String.format(Locale.ROOT, "   %.2f after %d moves", measure, line.size()));
                return line.size() >= 2 && measure < start.boss().terms().won();
              });
    }

    CompletableFuture<Void> points(Boss boss, List<Glance> glances, List<Challenge> found) {
      List<Glance> places = boss == Boss.TORTOISE ? quiet(glances) : late(glances);
      return each(places, 1, glance -> even(boss, glance)).thenAccept(found::addAll);
    }

    private CompletableFuture<Optional<Challenge>> even(Boss boss, Glance glance) {
      return engine
          .ask(query(glance.position(), komi).ownership().visits(LOOK), job)
          .thenCompose(
              answer -> {
                double aim = boss == Boss.TORTOISE ? -(AHEAD + FAR_AHEAD) / 2 : 0;
                double off = boss == Boss.TORTOISE ? (FAR_AHEAD - AHEAD) / 2 : EVEN;
                double lead = answer.bestLead();
                double fair = usual(lead, aim, glance.black());
                double then = lead + (glance.black() ? komi - fair : fair - komi);
                String all =
                    String.format(
                        Locale.ROOT,
                        "%s at %d: lead %.1f, %.1f with komi %.1f",
                        boss,
                        glance.moves(),
                        lead,
                        then,
                        fair);
                if (Math.abs(then - aim) > off) {
                  notes.accept("no, " + all);
                  return none();
                }
                Challenge start = start(boss, glance.moves(), Set.of(), fair);
                if (boss != Boss.MONKEY) return fair(start, answer, all);
                if (hanging(glance.position(), answer)) {
                  notes.accept("no, a group is in danger: " + all);
                  return none();
                }
                GoPosition other = glance.position().copy();
                other.setBlackToMove(!glance.black());
                return engine
                    .ask(query(other, fair).ownership().visits(LOOK), job)
                    .thenCompose(
                        theirs -> {
                          if (!hanging(other, theirs)) return fair(start, answer, all);
                          notes.accept("no, a group hangs on the next move: " + all);
                          return none();
                        });
              });
    }

    private static boolean hanging(GoPosition position, StudyAnswer answer) {
      return WeakGroup.groups(position, answer).stream()
          .anyMatch(group -> group.stones().size() >= HANGING && group.safe() < 0.8);
    }

    /** The usual komi that brings the lead closest to the aim, the game's own if that will do. */
    private double usual(double lead, double aim, boolean black) {
      double best = Double.NaN;
      double off = Double.POSITIVE_INFINITY;
      boolean half = komi != Math.rint(komi);
      for (double other : USUAL) {
        double then = lead + (black ? komi - other : other - komi);
        double away = Math.abs(then - aim) + (other == komi ? 0 : 0.5);
        if (away < off) {
          off = away;
          best = other;
        }
      }
      return half && Math.abs(lead - aim) < Math.min(off, 1) ? komi : best;
    }

    /**
     * The start, when players of the rank win and lose it.
     *
     * @param yours what the player can do there
     */
    private CompletableFuture<Optional<Challenge>> fair(
        Challenge start, StudyAnswer yours, String all) {
      String profile = new StudyRank(level).profile();
      return engine
          .ask(start.query().visits(1).human(profile), job)
          .thenApply(
              answer -> {
                double odds = answer.humanWinrate();
                double easy = start.boss().isLife() ? EASY_GROUP : EASY;
                double found = start.boss().isLife() ? share(answer, yours) : 0;
                boolean fair =
                    (Double.isNaN(odds) || odds >= HARD && odds <= easy) && found <= FOUND;
                notes.accept(
                    String.format(
                        Locale.ROOT,
                        "%s %s at %d, %s: %s %.0f%%, found by %.0f%%",
                        fair ? "YES" : "no,",
                        start.boss(),
                        start.game().length(),
                        all,
                        profile,
                        100 * odds,
                        100 * found));
                return fair ? Optional.of(start) : Optional.empty();
              });
    }

    /** How many players of the rank find the best move. */
    private static double share(StudyAnswer people, StudyAnswer yours) {
      if (people.human().length == 0 || yours.moves().isEmpty()) return 0;
      int best = StudyQuery.point(yours.moves().get(0).move(), 19, 19);
      return best < 0 ? 0 : people.human()[best];
    }

    private Challenge start(Boss boss, int moves, Set<Integer> group, double komi) {
      PlayedGame part =
          new PlayedGame(
              game.id(),
              game.info(),
              game.start(),
              Arrays.copyOf(game.moves(), moves),
              Arrays.copyOf(game.black(), moves));
      boolean black = !game.black()[moves - 1];
      // Counted by area whatever the game's rules: the position does not know who took how many
      // stones, and a seki is alive then.
      return new Challenge(boss, part, black, black, group, komi, false, level, 0, own);
    }

    private CompletableFuture<Optional<Challenge>> no(Doubt doubt, String why, Object... of) {
      notes.accept(
          "no, "
              + doubt.boss()
              + " at "
              + doubt.glance().moves()
              + ": "
              + (of.length == 0 ? why : String.format(Locale.ROOT, why, of)));
      return none();
    }
  }

  private static <T> CompletableFuture<Optional<T>> none() {
    return CompletableFuture.completedFuture(Optional.empty());
  }

  /** Does {@code step} with one after the other until {@code enough} came of it. */
  private static <T, R> CompletableFuture<List<R>> each(
      List<T> all, int enough, Function<T, CompletableFuture<Optional<R>>> step) {
    List<R> done = new ArrayList<>();
    CompletableFuture<List<R>> chain = CompletableFuture.completedFuture(done);
    for (T one : all) {
      chain =
          chain.thenCompose(
              so ->
                  so.size() >= enough
                      ? CompletableFuture.completedFuture(so)
                      : step.apply(one)
                          .thenApply(
                              result -> {
                                result.ifPresent(so::add);
                                return so;
                              }));
    }
    return chain;
  }

  static int least(Boss boss) {
    return boss == Boss.DRAGON ? DRAGON_STONES : TIGER_STONES;
  }

  /** The measure of a fight for a group: 1 when the player gets their way. */
  private static double measure(
      Boss boss, StudyAnswer answer, boolean playerToMove, Set<Integer> group) {
    double life = Reading.life(boss, answer, playerToMove, group);
    return boss == Boss.DRAGON ? 1 - life : life;
  }

  /** The komi at which the group decides the game: half way between its life and its death. */
  static double halfWay(double komi, double first, double second, boolean black) {
    double middle = (first + second) / 2;
    double fair = komi + (black ? middle : -middle);
    // Always half a point, so that nobody wonders about a draw.
    return Math.max(-149.5, Math.min(149.5, Math.floor(fair) + 0.5));
  }

  /** The groups in doubt at a glance, those nearest to the middle first. */
  static List<Doubt> doubtful(Boss boss, List<Glance> glances) {
    List<Doubt> all = new ArrayList<>();
    for (Glance glance : glances) {
      for (WeakGroup.Group group : WeakGroup.groups(glance.position(), glance.answer())) {
        boolean players = group.black() == glance.black();
        if (players != (boss == Boss.TIGER) || group.stones().size() < least(boss)) continue;
        double measure = players ? group.safe() : 1 - group.safe();
        if (measure < 0.3 || measure > 0.92) continue;
        all.add(new Doubt(glance, boss, group.stones(), measure, Double.NaN));
      }
    }
    all.sort(Comparator.comparingDouble(d -> Math.abs(d.first() - 0.65)));
    return List.copyOf(all.subList(0, Math.min(4 * TRIES, all.size())));
  }

  /** The clearest cases, each group once. */
  static List<Doubt> apart(List<Doubt> doubts) {
    List<Doubt> kept = new ArrayList<>();
    doubts.stream()
        .sorted(Comparator.comparingDouble(d -> -d.swing()))
        .filter(
            d -> kept.stream().noneMatch(k -> 2 * shared(k.group(), d.group()) > d.group().size()))
        .limit(TRIES)
        .forEach(kept::add);
    return kept;
  }

  /** The middle game where little is in doubt, the calmest first. */
  static List<Glance> quiet(List<Glance> glances) {
    return glances.stream()
        .filter(g -> g.moves() >= 80 && g.moves() <= 160 && weak(g) <= CALM)
        .sorted(Comparator.comparingInt(ChallengeFinder::weak))
        .limit(TRIES)
        .toList();
  }

  /** The stones of groups that are not sure of their life. */
  static int weak(Glance glance) {
    return WeakGroup.groups(glance.position(), glance.answer()).stream()
        .filter(group -> group.safe() < 0.75)
        .mapToInt(group -> group.stones().size())
        .sum();
  }

  /** The endgame with much still to do along the edge. */
  static List<Glance> late(List<Glance> glances) {
    return glances.stream()
        .filter(g -> g.moves() >= 130 && weak(g) <= CALM)
        .filter(g -> open(g) >= FEWEST_OPEN && open(g) <= MOST_OPEN && edges(g) >= EDGES)
        .sorted(Comparator.comparingInt(g -> -edges(g)))
        .limit(TRIES)
        .toList();
  }

  /** The empty points nobody owns for sure. */
  static int open(Glance glance) {
    return (int) open(glance, point -> true).count();
  }

  private static java.util.stream.IntStream open(
      Glance glance, java.util.function.IntPredicate where) {
    return java.util.stream.IntStream.range(0, glance.answer().ownership().length)
        .filter(p -> glance.position().get(p) == GoPosition.EMPTY)
        .filter(p -> Math.abs(glance.answer().ownership()[p]) < 0.8)
        .filter(where);
  }

  /** The separate places on the first two lines that are still open. */
  static int edges(Glance glance) {
    int width = glance.position().width();
    int height = glance.position().height();
    Set<Integer> left = new HashSet<>();
    open(
            glance,
            p ->
                Math.min(Math.min(p % width, width - 1 - p % width), p / width) < 2
                    || height - 1 - p / width < 2)
        .forEach(left::add);
    int places = 0;
    while (!left.isEmpty()) {
      places++;
      List<Integer> reached = new ArrayList<>(List.of(left.iterator().next()));
      left.removeAll(reached);
      for (int i = 0; i < reached.size(); i++) {
        int at = reached.get(i);
        for (int near : List.copyOf(left)) {
          if (Math.abs(near % width - at % width) + Math.abs(near / width - at / width) > 2)
            continue;
          left.remove(near);
          reached.add(near);
        }
      }
    }
    return places;
  }

  private static int shared(Set<Integer> some, Set<Integer> others) {
    int shared = 0;
    for (int stone : some) if (others.contains(stone)) shared++;
    return shared;
  }

  /** What both looks say about who owns what, half way between them, seen by who moves first. */
  private static StudyAnswer between(StudyAnswer yours, StudyAnswer theirs) {
    double[] owners = new double[yours.ownership().length];
    for (int i = 0; i < owners.length; i++) {
      owners[i] = (yours.ownership()[i] - theirs.ownership()[i]) / 2;
    }
    return new StudyAnswer(1, 0.5, 0, List.of(), owners, new double[0], new double[0]);
  }
}
