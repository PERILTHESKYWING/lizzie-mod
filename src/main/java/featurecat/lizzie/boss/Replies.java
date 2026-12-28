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
 * character, and less often the more it loses. The Immortal of the higher mountains plays KataGo's
 * best move.
 */
final class Replies {
  /**
   * The utility a move may lose before it is played a third as often. High, as in the AI Coach
   * ({@code HumanSlPlaySettings.person}): real players of a rank make such moves.
   */
  private static final double LAMBDA = 2.0;

  /** Moves a player of the rank hardly ever plays are left out: there the network only guesses. */
  private static final double RARE = 0.004;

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
        switch (challenge.boss()) {
          case TIGER, DRAGON -> new NearStyle(challenge.target());
          case MONKEY -> OpponentStyles.TERRITORY;
          case TORTOISE -> OpponentStyles.SOLID;
          default -> OpponentStyles.NATURAL;
        },
        challenge.boss() == Boss.IMMORTAL && ImmortalStones.isKataGo(challenge.level()),
        manner,
        random);
  }

  private Replies(
      OpponentStyle style, boolean strongest, Manner manner, DoubleSupplier random) {
    this.style = style;
    this.strongest = strongest;
    this.manner = manner;
    this.random = random;
  }

  /**
   * What a player of the rank would do in the player's place, who knows what the fight is about.
   */
  static Replies ofPlayer(Challenge challenge, DoubleSupplier random) {
    OpponentStyle style =
        challenge.target().isEmpty() ? OpponentStyles.NATURAL : new NearStyle(challenge.target());
    return new Replies(style, false, Manner.USUAL, random);
  }

  /**
   * @param position the board, with the boss to move
   * @param answer KataGo's search of it, with what players of the rank do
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

  /** Has eyes for one group only. */
  private record NearStyle(java.util.Set<Integer> target) implements OpponentStyle {
    @Override
    public String id() {
      return "near";
    }

    @Override
    public double[] appeal(featurecat.lizzie.opponent.Turn turn) {
      int width = turn.board().width();
      double[] appeal = new double[turn.options().size()];
      for (int i = 0; i < appeal.length; i++) {
        int[] point = turn.board().point(turn.options().get(i).move());
        int near = 99;
        for (int stone : target) {
          int across = Math.abs(stone % width - point[0]);
          int down = Math.abs(stone / width - point[1]);
          near = Math.min(near, Math.max(across, down));
        }
        appeal[i] = near <= 2 ? 6 : near <= 4 ? 2.5 : 1;
      }
      return appeal;
    }
  }
}
