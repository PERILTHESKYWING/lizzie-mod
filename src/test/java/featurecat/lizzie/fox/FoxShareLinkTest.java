package featurecat.lizzie.fox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class FoxShareLinkTest {
  @Test
  void wordsGluedOntoTheLinkDoNotSpoilItsNumbers() {
    FoxShareLink live =
        FoxShareLink.find(
            "快来观战https://h5.foxwq.com/yehunewshare/?roomid=12345&svrtype=94&svrid=7"
                + "&chessid=1796002018010001280&createtime=1764400000点击观看第3局");
    assertTrue(live.live());
    assertEquals(FoxWatchProtocolTest.ROOM, live.room());

    FoxShareLink record =
        FoxShareLink.find("https://h5.foxwq.com/yehunewshare/?chessid=1796002018010001280，第2局复制打开");
    assertEquals("1796002018010001280", record.chessId());
  }
}
