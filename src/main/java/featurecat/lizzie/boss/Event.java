package featurecat.lizzie.boss;

import java.util.List;

/** What happens in a fight, in the order it happens; the stage shows one after the other. */
public sealed interface Event {
  /**
   * KataGo has looked at the board on the player's turn.
   *
   * @param open what the boss's last move left open for the player to take, in the measure of the
   *     fight; 0 when it left nothing. The best move takes it, any other gives some of it back.
   * @param threat in a fight for a group, what is lost even with the best move, so that the player
   *     must not look away now; 0 when nothing is
   */
  record Look(Reading reading, double open, double threat) implements Event {}

  /** What the move did would end the fight: KataGo looks again, and longer. */
  record Twice() implements Event {}

  /** The player's stone is on the board; what it did comes as a {@link Blow}. */
  record Played(int point) implements Event {}

  /**
   * What the player's move did. The boss waits for {@link Fight#go}.
   *
   * @param from the measure after the player's move before this one
   * @param to the measure now: this is how far the bar moves
   */
  record Blow(Turn turn, double from, double to) implements Event {}

  /** The boss has played. */
  record Reply(int point) implements Event {}

  /**
   * For the first time one third, then two thirds of the way to the win are behind the player. In a
   * fight for a group: the player's {@code stage}th move in a row after which it is as it should
   * be.
   */
  record Stage(int stage) implements Event {}

  /** The last move and its answer were taken back. */
  record Back() implements Event {}

  /** The Fox's next offer. */
  record Offer(Trick trick) implements Event {}

  /** The player answered it well: one tail less. The next offer waits for {@link Fight#go}. */
  record Tail(Trick trick, int point) implements Event {}

  /**
   * The player fell for it. The tail stays, and the offer comes back at the end.
   *
   * @param line what happens then, the player's move first
   * @param lost the points it costs, NaN when nobody could say
   */
  record Fooled(Trick trick, int point, List<String> line, double lost) implements Event {}

  /** The fight is over. */
  record End(boolean won, Why why) implements Event {}

  /** Why a fight ended. */
  enum Why {
    /** The measure said so, and a deeper look agreed. */
    REACHED,
    /** All moves of the fight were played. */
    MOVES,
    /** The group is lost, and the player leads all the same. */
    TRADED,
    /** Both sides passed. */
    COUNTED,
    /** The player gave up. */
    GAVE_UP
  }

  /** KataGo could not answer; {@link Fight#again} asks it once more. */
  record Failed(Throwable why) implements Event {}
}
