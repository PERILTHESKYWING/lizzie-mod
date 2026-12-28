package featurecat.lizzie.boss;

import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.study.AnswerLog;
import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;

/**
 * One fight. It knows the rules and asks KataGo, but shows nothing: the stage listens to its {@link
 * Event}s and says when it is done with one. All of it runs on one thread, the stage's.
 */
public interface Fight {
  /** The kind the answers of the fights have in the answer log. */
  String KIND = "boss";

  /** Whose turn it is. */
  enum State {
    /** Not started, or the Fox is looking for a trick. */
    WAITING,
    YOURS,
    /** KataGo looks at the player's move. */
    LOOKING,
    /** The boss waits for {@link #go}. */
    THEIRS,
    WON,
    LOST
  }

  Boss boss();

  State state();

  /** The board as it is now. */
  GoPosition position();

  /** The stone played last, or {@link GoPosition#PASS}. */
  int last();

  /** Whether the player has Black. */
  boolean isBlack();

  void listen(Consumer<Event> listener);

  void start();

  /**
   * Plays a move of the player's.
   *
   * @return false when it is not their turn or the move is not allowed
   */
  boolean play(int point);

  /** The stage has shown what the last move did: the boss goes on. */
  void go();

  /** Whether the last move can still be taken back. */
  boolean canGoBack();

  void back();

  /** Asks KataGo once more after {@link Event.Failed}. */
  void again();

  void giveUp();

  /** Forgets what is still being asked. The fight itself stays as it is. */
  void close();

  /**
   * How far the player is on the way from the start of the fight (0) to the win (1); below 0 when
   * it goes the boss's way.
   */
  double progress();

  /** The stones a win brings, or would bring as it stands: three of them, the win first. */
  List<Earned> earned();

  /** How well a won fight was won, from 1 to 3. */
  default int marks() {
    return (int) earned().stream().filter(Earned::got).count();
  }

  /**
   * What goes into the answer log once the fight is over.
   *
   * @param millis how long it took
   */
  AnswerLog.Answer result(Instant at, String network, long millis);
}
