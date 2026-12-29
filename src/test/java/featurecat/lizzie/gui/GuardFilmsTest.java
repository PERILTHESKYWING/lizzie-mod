package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.boss.BoardFight;
import featurecat.lizzie.boss.Boss;
import featurecat.lizzie.boss.Challenge;
import featurecat.lizzie.boss.ImmortalStones;
import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class GuardFilmsTest {
  private static final int[][] SIZES = {{1280, 800}, {1920, 1040}, {393, 760}, {375, 553}};
  private static final List<Boss> GROUND =
      List.of(Boss.FOX, Boss.MONKEY, Boss.TORTOISE, Boss.RIVAL, Boss.MIRROR, Boss.IMMORTAL);

  private static BoardFight fight(Boss boss) {
    if (boss == Boss.IMMORTAL) return start(ImmortalStones.challenge(20, 19));
    GameMetadata info =
        new GameMetadata(
            "A", "B", "", "", "2026-12-01", "", "", "", "", 19, 19, "Chinese", 7.5, 0, "");
    int[] moves = {60, 72, 288, 300, 100, 101, 120, 121, 140};
    boolean[] black = {true, false, true, false, true, false, true, false, true};
    PlayedGame game = new PlayedGame("g", info, new GoPosition(19, 19), moves, black);
    return start(new Challenge(boss, game, false, false, Set.of(), 7.5, false, 20, 50, true));
  }

  private static BoardFight start(Challenge challenge) {
    return new BoardFight(challenge, null, Runnable::run, () -> 0.5, 10);
  }

  private static GuardFigure guard(Boss boss) {
    return (GuardFigure) BossTales.figure(boss);
  }

  @Test
  void everyFilmIsAPictureForAMomentAndNeverJumps() {
    for (Boss boss : GROUND) {
      for (int[] size : SIZES) {
        FilmProbe probe = new FilmProbe(size[0], size[1], true);
        BoardFight fight = fight(boss);
        probe.check(BossTales.entrance(fight, true), new int[] {750, 1250, 1950, 2700, 3700}, 0.05);
        probe.check(BossTales.entrance(fight, false), new int[] {130}, 0.01);
        probe.check(BossTales.end(fight, true), new int[] {750, 900, 1150, 2000, 2500}, 0.02);
      }
    }
  }

  @Test
  void theLastStonesOfTheGameComeDownInTheirOrder() {
    BossFilm film = BossTales.entrance(fight(Boss.TORTOISE), false);
    assertEquals(Set.of(288, 300, 100, 101, 120, 121, 140), film.stones());
    assertEquals(7, film.cues().size());
    BossFilm summit = BossTales.entrance(fight(Boss.IMMORTAL), false);
    assertEquals(ImmortalStones.stones(20, 19), summit.stones().size());
  }

  @Test
  void theFightGoesOnFromWhereTheEntranceEnds() {
    for (Boss boss : GROUND) {
      for (int[] size : SIZES) {
        FilmProbe probe = new FilmProbe(size[0], size[1], true);
        BossFilm film = BossTales.entrance(fight(boss), true);
        assertTrue(film.isOver(film.millis()));
        assertFalse(film.isLast());
        BufferedImage fight = probe.ground();
        Graphics2D g = fight.createGraphics();
        StudyUi.smooth(g);
        guard(boss).paint(g, probe.art(), probe.view(), new BossFigure.Mood(0, 0, 0, 0));
        for (int p : film.stones()) {
          boolean black = fight(boss).position().get(p) == GoPosition.BLACK;
          probe.set(g, p, black, 1, 1);
        }
        g.dispose();
        assertTrue(FilmProbe.differs(fight, probe.at(film, film.millis())) < 0.002, boss + "");
      }
    }
  }

  @Test
  void aBeatenGuardIsGoneAndOneThatWonStays() {
    FilmProbe probe = new FilmProbe(1280, 800, true);
    BossFilm won = BossTales.end(fight(Boss.TORTOISE), true);
    assertTrue(won.isLast());
    assertEquals(0, FilmProbe.differs(probe.ground(), probe.at(won, won.millis())));
    assertNull(BossTales.end(fight(Boss.TORTOISE), false));
  }

  @Test
  void theGuardStandsBesideTheBoardAndItsPaintingLeavesNoGap() {
    BossArt art = new BossArt();
    for (Boss boss : GROUND) {
      for (int[] size : SIZES) {
        BossView view = BossView.of(size[0], size[1], true);
        Rectangle frame = guard(boss).frame(art, view);
        int height = view.isSlim() ? view.scene().height : view.height();
        assertTrue(frame.x <= 0 && frame.y <= 0, boss + " leaves a gap at the top or left");
        assertTrue(frame.y + frame.height >= height, boss + " leaves a gap below");
        assertTrue(frame.x + 2 * frame.width >= view.width(), boss + " leaves a gap");
        Rectangle at =
            guard(boss).bounds(art, frame, view.scene().height, new BossFigure.Mood(0, 0, 0, 0));
        assertTrue(view.scene().contains(at), boss + " is cut off at " + size[0] + ": " + at);
        assertTrue(at.x + at.width < view.board().x || view.isSlim(), boss + " is on the board");
      }
    }
  }
}
