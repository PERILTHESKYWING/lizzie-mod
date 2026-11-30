package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class LiveMatchTest {
  private static YikeApiClient.YikeLiveGame game(int status, double winrate, int realtime) {
    return YikeApiClient.YikeLiveGame.fromJson(
        new JSONObject()
            .put("Id", 199487)
            .put("GameName", "第28届农心杯 8局")
            .put("BlackName", "廖元赫")
            .put("BlackCounty", "中国")
            .put("WhiteName", "卞相壹")
            .put("WhiteCounty", "韩国")
            .put("GameDate", "2026-11-30")
            .put("BroadcastTime", "13:00")
            .put("HandsCount", 36)
            .put("Status", status)
            .put("GameResult", status == 3 ? "白中盘胜" : "")
            .put("PersonTimes", 73493)
            .put("TopFlag", 1)
            .put("RealtimeAnalysisFlag", realtime)
            .put("BlackWinRate", winrate));
  }

  @Test
  void yikeGamesBecomeMatches() {
    LiveMatch live = LiveMatch.of(game(2, 56.54, 1));
    assertEquals(LiveMatch.Status.LIVE, live.status());
    assertEquals("廖元赫", live.black());
    assertEquals("韩国", live.whiteCountry());
    assertEquals(36, live.moves());
    assertEquals(73493, live.views());
    assertTrue(live.pinned());
    assertTrue(live.hasWinrate());
    assertEquals(LiveMatch.Status.UPCOMING, LiveMatch.of(game(1, 0, 0)).status());
    LiveMatch finished = LiveMatch.of(game(3, 0, 0));
    assertEquals(LiveMatch.Status.FINISHED, finished.status());
    assertEquals("白中盘胜", finished.result());
    assertFalse(finished.hasWinrate(), "no winrate without Yike's analysis");
  }

  @Test
  void searchLooksAtEventPlayersAndCountries() {
    LiveMatch m = LiveMatch.of(game(2, 50, 1));
    assertTrue(m.matches(""));
    assertTrue(m.matches("农心"));
    assertTrue(m.matches(" 卞相壹 "));
    assertTrue(m.matches("韩国"));
    assertFalse(m.matches("Shin Jinseo"));
  }

  @Test
  void countsAreCompact() {
    assertEquals("980", LiveMatch.compact(980));
    assertEquals("7.3k", LiveMatch.compact(7349));
    assertEquals("73k", LiveMatch.compact(73493));
    assertEquals("1.2M", LiveMatch.compact(1_204_000));
    assertEquals("2k", LiveMatch.compact(2000));
  }

  @Test
  void upcomingGamesShowTheirStartTime() {
    LiveMatchRenderer r =
        new LiveMatchRenderer(new String[] {"Live", "Upcoming", "Finished"}, "{0}", "{0}");
    assertEquals("Upcoming 2026-11-30 13:00", r.pillText(LiveMatch.of(game(1, 0, 0))));
    assertEquals("Live", r.pillText(LiveMatch.of(game(2, 0, 0))));
  }

  @Test
  void longNamesAreCutWithAnEllipsis() {
    Graphics2D g = new BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB).createGraphics();
    FontMetrics fm = g.getFontMetrics(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
    String fitted = LiveMatchRenderer.fit(fm, "A very long tournament name indeed", 80);
    assertTrue(fitted.endsWith("…"));
    assertTrue(fm.stringWidth(fitted) <= 80);
    assertEquals("Short", LiveMatchRenderer.fit(fm, "Short", 80));
  }

  @Test
  void theWinrateBarIsBlackForBlacksShare() {
    BufferedImage image = new BufferedImage(200, 20, BufferedImage.TYPE_INT_ARGB);
    Graphics2D g = image.createGraphics();
    LiveMatchRenderer.paintWinrate(g, 0, 0, 200, 20, 75);
    g.dispose();
    assertTrue(brightness(image.getRGB(140, 17)) < 80, "black's three quarters");
    assertTrue(brightness(image.getRGB(185, 17)) > 200, "white's quarter");
  }

  private static int brightness(int rgb) {
    return ((rgb >> 16 & 255) + (rgb >> 8 & 255) + (rgb & 255)) / 3;
  }
}
