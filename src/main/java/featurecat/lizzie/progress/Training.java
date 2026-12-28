package featurecat.lizzie.progress;

import featurecat.lizzie.boss.Boss;
import featurecat.lizzie.boss.Fight;
import featurecat.lizzie.boss.TailFight;
import featurecat.lizzie.study.AnswerLog.Answer;
import java.time.ZoneId;
import java.util.List;

/**
 * The kinds of training that earn points, as the {@link featurecat.lizzie.study.AnswerLog} names
 * them.
 */
public enum Training {
  /** Puzzles from real games. */
  PUZZLE("puzzle"),
  /** The same against the clock. */
  RUSH("rush"),
  /** Moves kept in mind. */
  READ("read"),
  /** Counting, sente or gote, the weakest group. */
  JUDGE("count", "sente", "weak"),
  /** The next move of a real game. */
  GUESS("guess"),
  /** The player's own mistakes, right after the game. */
  GRILL("grill"),
  /** The same mistakes weeks and months later. */
  BACK("back"),
  /** Games against the player's own ghost. */
  GHOST("ghost"),
  /** The boss fights of Lanke Mountain. */
  BOSS(Fight.KIND),
  /** The offers of the Fox, one of the bosses. */
  FOX(TailFight.OFFER);

  /** A fight lost in less than this was given up: that is no training. */
  private static final long GIVEN_UP_MILLIS = 60_000;

  /** What a fight still brings that was already won from the same start a few days ago. */
  private static final int FOUGHT_BEFORE = 5;

  /**
   * What was ever trained.
   *
   * @param answers every answer, oldest first
   * @param zone the clock the days go by
   */
  public record Log(List<Answer> answers, ZoneId zone) {
    public static final Log NONE = new Log(List.of(), ZoneId.systemDefault());

    public Log {
      answers = List.copyOf(answers);
    }
  }

  private final List<String> kinds;

  Training(String... kinds) {
    this.kinds = List.of(kinds);
  }

  /** What an answer trained, or null when it does not count as training. */
  static Training of(Answer answer) {
    for (Training t : values()) if (t.kinds.contains(answer.kind())) return t;
    return null;
  }

  /**
   * The points of a right answer: about what a minute of thinking is worth, so none is a shortcut.
   */
  int points(Answer answer) {
    if (!answer.ok()) {
      if (this == BOSS) return answer.millis() < GIVEN_UP_MILLIS ? 0 : 200;
      return this == GHOST ? 300 : 0;
    }
    return switch (this) {
      case PUZZLE, FOX -> 100;
      case RUSH -> 25;
      case READ -> 20 + 10 * Math.max(0, Math.min(20, answer.level()));
      case JUDGE -> 60;
      case GUESS -> 30;
      case GRILL -> 120;
      case BACK -> 150;
      case GHOST -> 800;
      case BOSS -> fight(Boss.of(answer.answer()));
    };
  }

  /** A fight won is worth about as much as a game played well, one on the summit more. */
  private static int fight(Boss boss) {
    if (boss == null) return 0;
    return switch (boss) {
      case FOX -> 1000;
      case TIGER, MONKEY -> 1200;
      case TORTOISE, DRAGON -> 1500;
      case RIVAL -> 1800;
      case MIRROR -> 2000;
      case IMMORTAL -> 3500;
    };
  }

  /** What an answer brings when the same one has just brought {@code points}. */
  int again(int points) {
    return this == BOSS ? points / FOUGHT_BEFORE : 0;
  }

  /** Whether it is a question that is answered right or wrong, and not a game. */
  boolean isQuestion() {
    return this != GHOST && this != BOSS;
  }
}
