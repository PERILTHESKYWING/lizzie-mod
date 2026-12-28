package featurecat.lizzie.gui;

import featurecat.lizzie.boss.Event;
import featurecat.lizzie.boss.TailFight;
import featurecat.lizzie.boss.Trick;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.study.StudyQuery;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

/**
 * What the board and the card show in the fight with the Fox: its offer as a stone that is not
 * there yet, and what came of the player's answer.
 */
final class BossOffers {
  /** From one stone to the next when a trick is played out. */
  private static final int BEAT = 480;

  /** Rings on the wood: what tempts or was wrong, and what is right. */
  static final Color WRONG = StudyUi.MARK;

  static final Color RIGHT = new Color(0x17, 0x74, 0x40);

  private final PracticeBoard board;
  private final BossCard card;
  private final BossBeats beats;
  private final BossSound sound;

  BossOffers(PracticeBoard board, BossCard card, BossBeats beats, BossSound sound) {
    this.board = board;
    this.card = card;
    this.beats = beats;
    this.sound = sound;
  }

  /** The position of an offer, without the offer. */
  void place(TailFight fight) {
    board.show(fight.position());
    board.last(fight.last());
  }

  /** The stones of the position land first, then the move on offer appears among them. */
  void offer(TailFight fight) {
    place(fight);
    Trick trick = fight.trick();
    board.overlay().ghost(trick.bait(), fight.isBlack(), "", 260);
    // Not red: one offer in three is honest.
    board.overlay().ring(trick.bait(), XianjingStyle.BRASS, 320);
    board.draw();
    card.say(
        StudyTexts.get(
            fight.isAgain() ? "Boss.fox.again" : trick.own() ? "Boss.fox.own" : "Boss.fox.offer"),
        XianjingStyle.PAPER);
  }

  void tail(TailFight fight, Event.Tail tail) {
    Trick trick = tail.trick();
    boolean took = tail.point() == trick.bait();
    board.overlay().clear();
    board.overlay().ring(tail.point(), RIGHT, 0);
    board.draw();
    sound.play("good");
    card.say(
        took
            ? StudyTexts.get("Boss.fox.honest")
            : trick.isHonest()
                ? StudyTexts.get("Boss.fox.tail")
                : StudyTexts.get("Boss.fox.trick", BossWords.number(trick.cost())),
        XianjingStyle.CELADON);
    beats.then(took ? 1300 : 1700, fight::go);
  }

  /** The trick worked: what happens then is played out, and the player goes on when they saw it. */
  void fooled(TailFight fight, Event.Fooled fooled) {
    board.overlay().clear();
    sound.play("bad");
    card.say(
        Double.isNaN(fooled.lost()) || fooled.lost() < 0.5
            ? ""
            : StudyTexts.get("Boss.fox.fooled", BossWords.number(fooled.lost())),
        XianjingStyle.SEAL);
    GoPosition before = fight.position();
    List<Integer> points = new ArrayList<>();
    List<Byte> colours = new ArrayList<>();
    boolean black = fight.isBlack();
    for (String move : fooled.line()) {
      int point = StudyQuery.point(move, before.width(), before.height());
      if (point < 0 || points.size() > 6) break;
      points.add(point);
      colours.add(black ? GoPosition.BLACK : GoPosition.WHITE);
      black = !black;
    }
    Runnable after = () -> card.goOn(fight::go);
    if (points.size() < 2) {
      beats.then(500, after);
      return;
    }
    beats.then(
        700,
        () -> {
          board.show(before);
          board.playOut(
              points, colours, BEAT, () -> beats.then(1500, () -> settled(fight, points, after)));
        });
  }

  /** After the line the position comes back, with the wrong move and the right one. */
  private void settled(TailFight fight, List<Integer> line, Runnable after) {
    place(fight);
    board.overlay().ghost(line.get(0), fight.isBlack(), "", 0).ring(line.get(0), WRONG, 0);
    for (int right : fight.trick().puzzle().right()) {
      board.overlay().ghost(right, fight.isBlack(), "", 200).ring(right, RIGHT, 260);
    }
    board.draw();
    card.also(StudyTexts.get("Boss.fox.missed"));
    after.run();
  }
}
