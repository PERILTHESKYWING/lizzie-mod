package featurecat.lizzie.boss;

import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.opponent.MoveOption;
import featurecat.lizzie.opponent.OpponentBoard;
import featurecat.lizzie.opponent.OpponentStyle;
import featurecat.lizzie.opponent.OpponentStyles;
import featurecat.lizzie.opponent.StyleWeights;
import featurecat.lizzie.rules.Stone;
import featurecat.lizzie.study.StudyAnswer;
import featurecat.lizzie.study.StudyQuery;
import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleSupplier;

/**
 * The boss's move: drawn from what players of the mountain's rank play, with the boss's own
 * character, and less often the more it loses. The Tiger and the Dragon have eyes for their group
 * only. The Immortal of the higher mountains plays KataGo's best move.
 */
final class Replies {
  /**
   * The utility a move may lose before it is played a third as often. High, as in the AI Coach
   * ({@code HumanSlPlaySettings.person}): real players of a rank make such moves.
   */
  private static final double LAMBDA = 2.0;

  /** Moves a player of the rank hardly ever plays are left out: there the network only guesses. */
  private static final double RARE = 0.004;

  /** A blunder of so many points is only played where this share of players makes it. */
  private static final double BLUNDER = 8;

  private static final double COMMON = 0.3;

  /**
   * In a fight for a group: how often a move is played that nobody of the rank thinks of. A fight
   * against somebody who never sees the one move that matters is none.
   */
  private static final double SEEN = 0.05;

  /** The fight, when it is about a group: null in a fight about points. */
  private final Challenge hunt;

  /** Whether it stands in for the player, who makes every mistake of the rank. */
  private final boolean player;

  private final OpponentStyle style;
  private final boolean strongest;
  private final DoubleSupplier random;
  private final Manner manner;

  /**
   * The boss's own.
   *
   * @param manner how the boss's own moves differ from those of its rank
   * @param random uniform in [0, 1)
   */
  Replies(Challenge challenge, Manner manner, DoubleSupplier random) {
    this(
        challenge.boss().isLife() ? challenge : null,
        false,
        switch (challenge.boss()) {
          case MONKEY -> OpponentStyles.TERRITORY;
          case TORTOISE -> OpponentStyles.SOLID;
          default -> OpponentStyles.NATURAL;
        },
        challenge.boss() == Boss.IMMORTAL && ImmortalStones.isKataGo(challenge.level()),
        manner,
        random);
  }

  private Replies(
      Challenge hunt,
      boolean player,
      OpponentStyle style,
      boolean strongest,
      Manner manner,
      DoubleSupplier random) {
    this.hunt = hunt;
    this.player = player;
    this.style = style;
    this.strongest = strongest;
    this.manner = manner;
    this.random = random;
  }

  /**
   * What a player of the rank would do in the player's place, who knows what the fight is about.
   */
  static Replies ofPlayer(Challenge challenge, DoubleSupplier random) {
    return new Replies(
        challenge.boss().isLife() ? challenge : null,
        true,
        OpponentStyles.NATURAL,
        false,
        Manner.USUAL,
        random);
  }

  /**
   * @param position the board, with the boss to move
   * @param answer KataGo's search of it (see {@link Near}), with what players of the rank do
   * @param number the moves of the game so far
   * @return the point, or {@link GoPosition#PASS}
   */
  int choose(GoPosition position, StudyAnswer answer, int number) {
    int width = position.width();
    int height = position.height();
    if (answer.moves().isEmpty()) return GoPosition.PASS;
    StudyAnswer.Move best = answer.moves().get(0);
    int first = StudyQuery.point(best.move(), width, height);
    double[] human = answer.human();
    // Nothing is left to play for, or nobody knows what people play here.
    if (first < 0 || strongest || human.length == 0) return first;
    human = manner.odds(position, human);
    byte colour = position.isBlackToMove() ? GoPosition.BLACK : GoPosition.WHITE;
    if (hunt != null) {
      human = near(position, human);
      if (!player) return attack(answer, human, width, height, first);
    }
    double most = 0;
    for (int p = 0; p < width * height; p++) most = Math.max(most, human[p]);
    List<MoveOption> options = new ArrayList<>();
    List<Integer> points = new ArrayList<>();
    List<Double> odds = new ArrayList<>();
    double usual = usual(answer);
    for (int p = 0; p < width * height; p++) {
      if (human[p] < RARE || human[p] < most / 50 || !position.isLegal(p, colour)) continue;
      String name = StudyQuery.name(p, width, height);
      StudyAnswer.Move seen = answer.move(name).filter(m -> m.visits() > 0).orElse(null);
      double loss = seen == null ? Double.NaN : Math.max(0, best.lead() - seen.lead());
      // Where the search did not look, nobody knows what the move gives away.
      if (!player && human[p] < COMMON && !(loss < BLUNDER)) continue;
      points.add(p);
      options.add(
          new MoveOption(
              name,
              human[p],
              seen == null ? 0 : seen.visits(),
              seen == null ? Double.NaN : seen.lead(),
              Double.NaN,
              loss));
      double utility = seen == null ? usual : utility(best, seen);
      odds.add(human[p] * Math.exp(-utility / LAMBDA));
    }
    if (points.isEmpty()) return first;
    double[] weights =
        StyleWeights.apply(
            style,
            new featurecat.lizzie.opponent.Turn(
                board(position, number),
                options,
                best.lead(),
                featurecat.lizzie.opponent.Lookahead.NONE),
            odds.stream().mapToDouble(Double::doubleValue).toArray());
    return points.get(draw(weights));
  }

  /** What players do when they think of the group only. */
  private double[] near(GoPosition position, double[] human) {
    java.util.Set<Integer> group = hunt.group(position);
    double[] near = human.clone();
    double all = 0;
    for (int p = 0; p < position.width() * position.height(); p++) {
      if (!group.isEmpty() && Near.lines(position.width(), p, group) > Near.LINES) near[p] = 0;
      all += Math.max(0, near[p]);
    }
    if (all <= 0) return human;
    for (int p = 0; p < near.length; p++) near[p] /= all;
    return near;
  }

  /**
   * A move at the group: the more often the search tried it and the likelier people of the rank see
   * it, the more often it is played. The search counts twice as much: a guard knows its one trade,
   * and when it only played like its rank, players of the rank won 72 of 88 such fights.
   */
  private int attack(StudyAnswer answer, double[] human, int width, int height, int first) {
    List<StudyAnswer.Move> tried =
        answer.moves().stream()
            .filter(m -> m.visits() > 0 && StudyQuery.point(m.move(), width, height) >= 0)
            .toList();
    if (tried.isEmpty()) return first;
    double[] weights = new double[tried.size()];
    int[] points = new int[tried.size()];
    for (int i = 0; i < weights.length; i++) {
      points[i] = StudyQuery.point(tried.get(i).move(), width, height);
      double visits = tried.get(i).visits();
      weights[i] = visits * visits * (Math.max(0, human[points[i]]) + SEEN);
    }
    return points[draw(weights)];
  }

  /** What a move gives away: half of it the game, half of it points, as KataGo weighs them. */
  private static double utility(StudyAnswer.Move best, StudyAnswer.Move move) {
    double game = 2 * Math.max(0, best.winrate() - move.winrate());
    double points = Math.max(0, best.lead() - move.lead());
    return game + 0.4 * points / (points + 20);
  }

  /** What the moves the search tried give away on average: the guess for those it did not. */
  private static double usual(StudyAnswer answer) {
    StudyAnswer.Move best = answer.moves().get(0);
    return answer.moves().stream()
        .filter(m -> m.visits() > 0)
        .mapToDouble(m -> utility(best, m))
        .average()
        .orElse(0);
  }

  private int draw(double[] weights) {
    double all = 0;
    for (double weight : weights) all += weight;
    double left = random.getAsDouble() * all;
    int likely = 0;
    for (int i = 0; i < weights.length; i++) {
      left -= weights[i];
      if (left < 0) return i;
      if (weights[i] > weights[likely]) likely = i;
    }
    return likely;
  }

  private static OpponentBoard board(GoPosition position, int number) {
    int width = position.width();
    int height = position.height();
    Stone[] stones = new Stone[width * height];
    for (int p = 0; p < stones.length; p++) {
      byte stone = position.get(p);
      stones[p % width * height + p / width] =
          stone == GoPosition.EMPTY
              ? Stone.EMPTY
              : stone == GoPosition.BLACK ? Stone.BLACK : Stone.WHITE;
    }
    return new OpponentBoard(width, height, stones, position.isBlackToMove(), number);
  }
}
