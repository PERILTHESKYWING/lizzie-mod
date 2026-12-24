package featurecat.lizzie.practice;

import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.study.StudyQuery;
import featurecat.lizzie.study.Tenuki;

/**
 * A move of a real game, and whether the other side has to answer it.
 *
 * @param moves the moves played, the one in question last
 */
public record SenteQuestion(PlayedGame game, int moves, Tenuki.Verdict verdict) {
  public GoPosition before() {
    return game.after(moves - 1);
  }

  public GoPosition position() {
    return game.after(moves);
  }

  public int last() {
    return game.moves()[moves - 1];
  }

  public String lastName() {
    return StudyQuery.name(last(), game.start().width(), game.start().height());
  }

  /**
   * @param answer whether the move has to be answered
   */
  public boolean isRight(boolean answer) {
    return answer == (verdict.answer() == Tenuki.Answer.NO);
  }
}
