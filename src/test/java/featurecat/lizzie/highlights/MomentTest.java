package featurecat.lizzie.highlights;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.explorer.GoPosition;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class MomentTest {
  private static final double UNKNOWN = Double.NaN;

  /** A game of {@code moves} moves in which nothing happens: Black is always 1 point ahead. */
  private static List<Scene> quiet(int moves) {
    List<Scene> scenes = new ArrayList<>();
    for (int i = 0; i <= moves; i++) scenes.add(scene(i, 0, 1, 0.55));
    return scenes;
  }

  private static Scene scene(int number, int taken, double lead, double winrate) {
    int point = number == 0 ? -1 : 40 + number % 5;
    return new Scene(
        number, new GoPosition(19, 19), point, number % 2 == 1, taken, lead, winrate, -1);
  }

  /** From {@code at} on the game stands like this. */
  private static void turn(List<Scene> scenes, int at, double lead, double winrate) {
    for (int i = at; i < scenes.size(); i++) {
      scenes.set(i, scene(i, scenes.get(i).taken(), lead, winrate));
    }
  }

  @Test
  void theMovesThatChangedTheGameAreToldInOrder() {
    List<Scene> scenes = quiet(120);
    turn(scenes, 31, -11, 0.2); // Black gives away 12 points and the lead
    turn(scenes, 60, 4, 0.7); // White gives it back
    turn(scenes, 91, 2, 0.6);
    scenes.set(110, scene(110, 9, 2, 0.6));
    List<Moment> moments = Moment.of(scenes);
    assertEquals(
        List.of(Moment.Kind.TURN, Moment.Kind.TURN, Moment.Kind.CAPTURE),
        moments.stream().map(Moment::kind).toList());
    Moment first = moments.get(0);
    assertTrue(first.black());
    assertEquals(12, first.amount());
    assertEquals(31, first.at());
    assertEquals(25, first.from());
    assertEquals(35, first.to());
    assertEquals(9, moments.get(2).amount());
  }

  @Test
  void momentsNeverOverlapAndThereAreAtMostFive() {
    List<Scene> scenes = quiet(200);
    boolean up = false;
    for (int at = 21; at < 200; at += 7) {
      turn(scenes, at + (up ? 1 : 0) * (at % 2 == 0 ? 0 : 1), up ? 8 : -8, up ? 0.8 : 0.2);
      up = !up;
    }
    List<Moment> moments = Moment.of(scenes);
    assertEquals(5, moments.size());
    for (int i = 1; i < 5; i++) assertTrue(moments.get(i).from() >= moments.get(i - 1).to());
  }

  @Test
  void aQuietOrUnknownGameHasNone() {
    assertTrue(Moment.of(quiet(80)).isEmpty());
    List<Scene> unknown = quiet(80);
    turn(unknown, 0, UNKNOWN, UNKNOWN);
    assertTrue(Moment.of(unknown).isEmpty());
    assertTrue(Moment.of(List.of()).isEmpty());
  }

  @Test
  void theFilmStopsAtEachMomentAndEndsWithTheGame() {
    List<Scene> scenes = quiet(120);
    turn(scenes, 31, -11, 0.2);
    List<Moment> moments = Moment.of(scenes);
    Reel reel = Reel.of(scenes, moments);
    assertEquals(1 + 11 + 1, reel.frames().size());
    assertEquals(Reel.Part.TITLE, reel.frames().get(0).part());
    Reel.Frame before = reel.frames().get(6);
    assertNull(before.moment());
    Reel.Frame key = reel.frames().get(7);
    assertEquals(Reel.Mark.MOVE, key.mark());
    assertSame(moments.get(0), key.moment());
    assertEquals(Reel.STOP_MILLIS, key.millis());
    assertSame(scenes.get(120), reel.frames().get(12).scene());
    assertEquals(Reel.Part.END, reel.frames().get(12).part());
  }

  @Test
  void afterAMistakeTheFilmShowsTheBetterMove() {
    List<Scene> scenes = quiet(120);
    turn(scenes, 31, -11, 0.2);
    Scene before = scenes.get(30);
    scenes.set(30, new Scene(30, before.board(), before.point(), false, 0, 1, 0.55, 60));
    List<Moment> moments = Moment.of(scenes);
    Reel reel = Reel.of(scenes, moments);
    assertEquals(1 + 11 + 1 + 1, reel.frames().size());
    Reel.Frame better = reel.frames().get(8);
    assertEquals(Reel.Mark.BETTER, better.mark());
    assertEquals(60, better.scene().point());
    assertEquals(GoPosition.BLACK, better.scene().board().get(60));
    assertEquals(GoPosition.EMPTY, scenes.get(30).board().get(60), "the game stays as it was");
    assertEquals(0.55, better.scene().winrate(), "the game would still be open");
    assertSame(moments.get(0), better.moment());
    assertNull(reel.running(0));
    assertSame(moments.get(0), reel.running(1), "from its first picture on");
    assertSame(moments.get(0), reel.running(12));
    assertNull(reel.running(13));
  }

  @Test
  void theCameraGoesCloseUnlessTheMovesAreFarApart() {
    List<Scene> scenes = quiet(120); // around C17 to G17
    turn(scenes, 31, -11, 0.2);
    Moment moment = Moment.of(scenes).get(0);
    assertEquals(new Reel.View(0, 0, 11), Reel.view(scenes, moment));
    Scene there = scenes.get(33);
    scenes.set(33, new Scene(33, there.board(), 360, true, 0, there.lead(), there.winrate(), -1));
    assertEquals(new Reel.View(0, 0, 19), Reel.view(scenes, moment));
  }
}
