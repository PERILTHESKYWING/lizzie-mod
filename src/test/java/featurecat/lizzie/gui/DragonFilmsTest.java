package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.explorer.GoPosition;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.LinkedHashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DragonFilmsTest {
  private static final int[][] SIZES = {{1280, 800}, {393, 760}, {375, 553}};

  private final GoPosition position = new GoPosition(19, 19);
  private final Set<Integer> group = new LinkedHashSet<>();

  DragonFilmsTest() {
    int[][] stones = {{3, 3}, {3, 4}, {4, 5}, {5, 6}, {5, 7}, {6, 8}, {8, 8}, {9, 9}, {4, 7}};
    for (int[] s : stones) group.add(s[1] * 19 + s[0]);
    for (int p : group) position.play(p, GoPosition.WHITE);
  }

  @Test
  void everyFilmIsAPictureForAMomentAndNeverJumps() {
    for (int[] size : SIZES) {
      FilmProbe probe = new FilmProbe(size[0], size[1]);
      BossFilm first = DragonFilms.entrance(position, group, "The Dragon", "9 stones.");
      probe.check(first, new int[] {1250, 2400, 2500, 3400, 4350, 4550, 5450}, 0.04);
      probe.check(DragonFilms.entrance(position, group), new int[] {1000, 1540}, 0.01);
      probe.check(DragonFilms.won(position, group, group), new int[] {250, 1150, 1200, 3600}, 0.01);
      probe.check(DragonFilms.lost(0.4), new int[] {225, 450, 2300}, 0.01);
    }
  }

  @Test
  void theFightGoesOnFromWhereTheFilmsEnd() {
    for (int[] size : SIZES) {
      FilmProbe probe = new FilmProbe(size[0], size[1]);
      BufferedImage fight = fight(probe, 0, group);
      BossFilm first = DragonFilms.entrance(position, group, "The Dragon", "9 stones.");
      assertTrue(FilmProbe.differs(fight, probe.at(first, first.millis())) < 0.002);
      BossFilm again = DragonFilms.entrance(position, group);
      assertTrue(FilmProbe.differs(fight, probe.at(again, again.millis())) < 0.002);
      assertTrue(FilmProbe.differs(fight(probe, 0, Set.of()), probe.at(again, 0)) < 0.02);
    }
  }

  @Test
  void theEndsBeginWithTheFightAndLeaveAQuietRiver() {
    for (int[] size : SIZES) {
      FilmProbe probe = new FilmProbe(size[0], size[1]);
      BossFilm won = DragonFilms.won(position, group, group);
      assertTrue(FilmProbe.differs(fight(probe, 1, group), probe.at(won, 0)) < 0.002);
      assertEquals(0, FilmProbe.differs(probe.ground(), probe.at(won, won.millis())));
      BossFilm lost = DragonFilms.lost(0.4);
      assertTrue(FilmProbe.differs(fight(probe, 0.4, Set.of()), probe.at(lost, 0)) < 0.002);
      assertEquals(0, FilmProbe.differs(probe.ground(), probe.at(lost, lost.millis())));
      assertTrue(won.isLast() && lost.isLast());
      assertEquals(Set.of(), lost.stones(), "a living group stays on the board");
    }
  }

  @Test
  void aGroupThatWasCapturedRisesFromWhereItStood() {
    FilmProbe probe = new FilmProbe(1280, 800);
    BossFilm won = DragonFilms.won(position, group, Set.of());
    assertEquals(Set.of(), won.stones(), "what stands there now is not touched");
    assertTrue(FilmProbe.differs(probe.ground(), probe.at(won, 1150)) > 0.02);
  }

  @Test
  void oneStoneIsADragonToo() {
    FilmProbe probe = new FilmProbe(1280, 800);
    Set<Integer> one = Set.of(18);
    GoPosition corner = new GoPosition(19, 19);
    corner.play(18, GoPosition.BLACK);
    probe.check(DragonFilms.entrance(corner, one), new int[] {1000}, 0.01);
    probe.check(DragonFilms.won(corner, one, one), new int[] {1200}, 0.01);
  }

  private BufferedImage fight(FilmProbe probe, double gone, Set<Integer> stones) {
    BufferedImage picture = probe.ground();
    Graphics2D g = picture.createGraphics();
    StudyUi.smooth(g);
    for (int p : stones) probe.set(g, p, false, 1, 1);
    // The stage draws its scenery first and the board over it.
    g.setClip(probe.view().scene());
    new DragonFigure().paint(g, probe.art(), probe.view(), new BossFigure.Mood(gone, 0.5, 0, 0));
    g.dispose();
    return picture;
  }
}
