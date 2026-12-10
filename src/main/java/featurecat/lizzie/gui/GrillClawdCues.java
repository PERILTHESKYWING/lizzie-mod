package featurecat.lizzie.gui;

import featurecat.lizzie.gui.ClawdMotion.Act;
import featurecat.lizzie.gui.ClawdMotion.Mood;
import featurecat.lizzie.training.GrillGrade;
import featurecat.lizzie.training.GrillSession;
import featurecat.lizzie.training.GrillVerdict;
import java.awt.Color;

/**
 * What Clawd does in Grill Me: it watches the board while an answer is checked, points at the board
 * with a hint open, hops at a first-try perfect, nods at a good answer, is puzzled by a closer one,
 * startles at a miss and cheers at the end of the round. Pure, so tests need no panel.
 */
final class GrillClawdCues {
  private GrillClawdCues() {}

  /**
   * What the panel shows at one moment.
   *
   * @param award the last award, compared by identity: a new object is a new answer
   */
  record Moment(
      GrillMeController.Phase phase,
      GrillSession.Award award,
      GrillGrade grade,
      boolean hinted,
      boolean revealed,
      int stars) {}

  static Moment of(GrillMeController controller) {
    GrillSession session = controller.session();
    boolean hinted = session != null && session.current() != null && session.current().hinted();
    return new Moment(
        controller.phase(),
        controller.award(),
        controller.grade(),
        hinted,
        controller.revealed(),
        session == null ? 0 : session.stars());
  }

  /** The loop for what the panel shows now. */
  static Mood mood(Moment moment) {
    switch (moment.phase()) {
      case CHECKING:
      case REPLYING:
        return Mood.THINKING;
      case NO_ENGINE:
        return Mood.WORRIED;
      case ANSWERING:
        return moment.hinted() && !moment.revealed() ? Mood.HINT : Mood.IDLE;
      case JUDGED:
        return missed(moment.grade()) ? Mood.WORRIED : Mood.IDLE;
      case SUMMARY:
        return moment.stars() >= 2 ? Mood.WON : Mood.LOST;
      default:
        return Mood.IDLE;
    }
  }

  /**
   * What Clawd reacts to between two moments, or null.
   *
   * @param before the previous moment, or null when Grill Me has just opened
   */
  static Act reaction(Moment before, Moment after) {
    if (before == null) {
      return Act.HELLO;
    }
    if (before.phase() != GrillMeController.Phase.SUMMARY
        && after.phase() == GrillMeController.Phase.SUMMARY) {
      return after.stars() >= 2 ? Act.WIN : Act.CHEER_UP;
    }
    GrillSession.Award award = after.award();
    if (award == null || award == before.award()) {
      return null;
    }
    GrillGrade grade = award.grade();
    if (missed(grade)) {
      return Act.OOPS;
    }
    switch (grade.verdict()) {
      case PERFECT:
        return award.firstTry() ? Act.STAR : Act.NOD;
      case GREAT:
      case GOOD:
        return Act.NOD;
      case BETTER:
      default:
        return Act.HMM;
    }
  }

  /** The colour of the question or exclamation mark: the rating's colour. */
  static Color mark(Moment moment) {
    GrillGrade grade = moment.award() == null ? null : moment.award().grade();
    return grade == null
        ? GrillMeStyle.BETTER
        : GrillMeStyle.verdictColor(grade.verdict(), grade.gameMove());
  }

  private static boolean missed(GrillGrade grade) {
    return grade != null && (grade.gameMove() || grade.verdict() == GrillVerdict.MISS);
  }
}
