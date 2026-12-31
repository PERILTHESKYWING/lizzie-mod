package featurecat.lizzie.training;

import featurecat.lizzie.opponent.OpponentStyle;

/** An {@link OpponentStyle} that is as strong as somebody, whatever level the coach is set to. */
public interface OwnStrength {
  PlayStrength strength();

  /** How an opponent of this level and style plays its moves. */
  static HumanSlPlaySettings play(CoachLevel level, OpponentStyle style) {
    HumanSlPlaySettings play =
        style instanceof OwnStrength own ? own.strength().play() : level.play();
    return play.inStyle(style);
  }
}
