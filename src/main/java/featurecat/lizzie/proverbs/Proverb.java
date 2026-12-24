package featurecat.lizzie.proverbs;

import java.util.function.Predicate;

/**
 * The proverbs a mistake can be held against, the most particular first. Each says what has to be
 * on the board for it to fit; that the move was a mistake, and what was better, comes from KataGo.
 */
public enum Proverb {
  /** Block on the wider side. */
  WIDER_SIDE(Shape::blockedTheNarrowSide),
  /** Don't peek where you can cut. */
  PEEK_OR_CUT(Shape::peekedInsteadOfCutting),
  /** Even a beginner connects against a peek. */
  CONNECT_PEEK(Shape::leftAPeekUnanswered),
  /** Crosscut? Extend. */
  CROSSCUT(Shape::shouldExtendFromACrosscut),
  /** Always capture the cutting stones. */
  CUTTING_STONES(Shape::leftCuttingStones),
  /** Hane at the head of two stones. */
  HEAD_OF_TWO(shape -> shape.isHaneAtTheHead(2)),
  /** Hane at the head of three stones. */
  HEAD_OF_THREE(shape -> shape.isHaneAtTheHead(3)),
  /** Strike at the waist of the knight's move. */
  WAIST(Shape::isAtTheWaistOfAKnight),
  /** Strange things happen at the one-two point. */
  ONE_TWO(Shape::isOneTwoPoint),
  /** Answer a contact play with a hane. */
  HANE_AGAINST_CONTACT(Shape::shouldAnswerContactWithAHane),
  /** The empty triangle is bad shape. */
  EMPTY_TRIANGLE(Shape::madeAnEmptyTriangle),
  /** Atari, atari: that is not how to play Go. */
  ATARI(Shape::gaveAThoughtlessAtari),
  /** Give up the small to take the big. */
  GIVE_UP_SMALL(Shape::savedAFewStones),
  /** Don't push from behind. */
  PUSH_FROM_BEHIND(Shape::pushedFromBehind),
  /** The second line is the line of defeat. */
  SECOND_LINE(Shape::crawledOnTheSecondLine),
  /** Corners first, then the sides, then the centre. */
  CORNERS_FIRST(Shape::shouldTakeACorner),
  /** Urgent points before big points. */
  URGENT_FIRST(Shape::leftTheFight),
  /** Don't follow your opponent around. */
  DONT_FOLLOW(Shape::followedTheOpponent),
  /** A one-space jump is never wrong. */
  ONE_SPACE_JUMP(Shape::shouldJump),
  /** The opponent's best point is your best point. */
  SAME_POINT(Shape::isTheOpponentsPointToo);

  private final Predicate<Shape> fits;

  Proverb(Predicate<Shape> fits) {
    this.fits = fits;
  }

  /** The first proverb that fits, or null. */
  public static Proverb of(Shape shape) {
    for (Proverb proverb : values()) if (proverb.fits.test(shape)) return proverb;
    return null;
  }

  boolean fits(Shape shape) {
    return fits.test(shape);
  }
}
