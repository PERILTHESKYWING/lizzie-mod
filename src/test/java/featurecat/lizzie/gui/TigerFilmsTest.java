package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.explorer.GoPosition;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.LinkedHashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class TigerFilmsTest {
  private static final int[][] SIZES = {{1280, 800}, {393, 760}, {375, 553}};

  private final GoPosition position = new GoPosition(19, 19);
  private final Set<Integer> group = new LinkedHashSet<>();

  TigerFilmsTest() {
    int[][] stones = {{3, 3}, {3, 4}, {4, 5}, {5, 6}, {5, 7}, {6, 8}};
    for (int[] s : stones) group.add(s[1] * 19 + s[0]);
    for (int p : group) position.play(p, GoPosition.BLACK);
  }

  @Test
  void everyFilmIsAPictureForAMomentAndNeverJumps() {
    for (int[] size : SIZES) {
      FilmProbe probe = new FilmProbe(size[0], size[1], true);
      BossFilm first = TigerFilms.entrance(position, group, "The Tiger", "Save them.");
      probe.check(first, new int[] {1300, 2650, 3300, 3720, 4000, 4900, 5450}, 0.04);
      probe.check(TigerFilms.entrance(position, group), new int[] {480, 750, 900, 1400}, 0.02);
      int last = 3 * 19 + 3;
      probe.check(
          TigerFilms.won(position, group, last), new int[] {150, 1100, 1250, 2250, 3250}, 0.02);
      probe.check(
          TigerFilms.lost(position, group, 0.3), new int[] {520, 900, 1900, 2320}, 0.02);
    }
  }

  @Test
  void theFightGoesOnFromWhereTheFilmsEndAndTheEndsFromTheFight() {
    for (int[] size : SIZES) {
      FilmProbe probe = new FilmProbe(size[0], size[1], true);
      BossFilm first = TigerFilms.entrance(position, group, "The Tiger", "Save them.");
      assertTrue(FilmProbe.differs(fight(probe, 0, group), probe.at(first, 5600)) < 0.001);
      BossFilm again = TigerFilms.entrance(position, group);
      assertTrue(FilmProbe.differs(fight(probe, 0, group), probe.at(again, 1500)) < 0.001);
      BossFilm lost = TigerFilms.lost(position, group, 0.3);
      assertTrue(FilmProbe.differs(fight(probe, 0.3, group), probe.at(lost, 0)) < 0.001);
      assertEquals(0, FilmProbe.differs(probe.ground(), probe.at(lost, lost.millis())));
      BossFilm won = TigerFilms.won(position, group, 60);
      assertEquals(0, FilmProbe.differs(probe.ground(), probe.at(won, won.millis())));
      assertEquals(Set.of(), won.stones(), "a group that lives stays on the board");
      assertTrue(won.isLast() && lost.isLast());
    }
  }

  @Test
  void theSaferTheGroupTheFurtherTheTiger() {
    Rectangle frame = new Rectangle(-300, 0, 2089, 800);
    TigerFigure.Place before = TigerFigure.place(frame, TigerFigure.NEAREST);
    assertEquals(before, TigerFigure.place(frame, -3), "it never comes nearer than that");
    for (double far = 0; far <= 1.9; far += 0.1) {
      TigerFigure.Place place = TigerFigure.place(frame, far);
      assertTrue(place.high() < before.high() && place.y() < before.y(), "at " + far);
      before = place;
    }
  }

  @Test
  void theTigerStandsWhereNothingCoversIt() {
    for (int[] size : new int[][] {{1280, 800}, {1920, 1080}, {900, 700}, {393, 760}, {375, 553}}) {
      BossView view = BossView.of(size[0], size[1], true);
      Rectangle frame = new TigerFigure().frame(new BossArt(), view);
      Rectangle stage = new Rectangle(0, 0, size[0], view.scene().y + view.scene().height);
      assertTrue(frame.contains(stage), "the painting covers " + stage);
      for (double far : new double[] {TigerFigure.NEAREST, 0, 1}) {
        TigerFigure.Place at = TigerFigure.place(frame, far);
        String where = far + " at " + size[0] + "x" + size[1] + ": " + at + " in " + view.scene();
        assertTrue(at.y() - at.high() >= view.scene().y - 2, where);
        assertTrue(at.y() <= view.scene().getMaxY(), where);
        assertTrue(at.x() - at.high() * 0.45 >= 0, where);
        assertTrue(at.x() + at.high() * 0.45 <= view.scene().getMaxX(), where);
      }
    }
  }

  private BufferedImage fight(FilmProbe probe, double progress, Set<Integer> stones) {
    BufferedImage picture = probe.ground();
    Graphics2D g = picture.createGraphics();
    StudyUi.smooth(g);
    for (int p : stones) probe.set(g, p, true, 1, 1);
    g.setClip(probe.view().scene());
    new TigerFigure()
        .paint(g, probe.art(), probe.view(), new BossFigure.Mood(progress, 0.5, 0, 0));
    g.dispose();
    return picture;
  }
}
