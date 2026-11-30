package featurecat.lizzie.fox;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Checked against messages encoded by protobufjs with Fox's own schema (test resources). */
class FoxWatchProtocolTest {
  static final FoxWatchProtocol.RoomKey ROOM =
      new FoxWatchProtocol.RoomKey(94, 7, 12345, 1764400000L);
  static final FoxWatchProtocol.Server SERVER = new FoxWatchProtocol.Server(30017, 3);

  static byte[] fixture(String name) throws IOException {
    try (InputStream in = FoxWatchProtocolTest.class.getResourceAsStream("/fox/" + name + ".hex")) {
      return HexFormat.of()
          .parseHex(new String(in.readAllBytes(), StandardCharsets.US_ASCII).trim());
    }
  }

  @Test
  void requestsAreFramedExactlyLikeFoxsSharePage() throws IOException {
    assertArrayEquals(fixture("sharePacket"), FoxWatchProtocol.findServer(ROOM));
    assertArrayEquals(fixture("enterPacket"), FoxWatchProtocol.enterRoom(SERVER, 987654321L, ROOM));
    assertArrayEquals(fixture("heartPacket"), FoxWatchProtocol.heartBeat(SERVER, 987654321L, 2));
  }

  @Test
  void framesRoundTrip() {
    byte[] frame = FoxWatchProtocol.packet(108, 30017, 3, 5L, new byte[] {1, 2, 3});
    FoxWatchProtocol.Packet p = FoxWatchProtocol.unpack(frame);
    assertEquals(108, p.messageId());
    assertEquals(30017, p.serverType());
    assertArrayEquals(new byte[] {1, 2, 3}, p.body());
    assertNull(FoxWatchProtocol.unpack(new byte[] {0, 1}));
  }

  @Test
  void managerAnswerNamesTheServerAndTheGame() throws IOException {
    FoxWatchProtocol.ServerAnswer a = FoxWatchProtocol.serverAnswer(fixture("shareResponse"));
    assertEquals(0, a.result());
    assertEquals(SERVER, a.server());
    assertEquals("第3届 野狐杯 决赛", a.summary().title());
    assertEquals("柯洁", a.summary().black());
    assertEquals("Shin Jinseo", a.summary().white());
    assertEquals(987654321L, FoxWatchProtocol.touristId(fixture("tempIdResponse")));
  }

  @Test
  void enteringTheRoomBringsTheWholeGameAsSgf() throws IOException {
    List<FoxWatchProtocol.Operation> ops = FoxWatchProtocol.enteredRoom(fixture("enterResponse"));
    assertNotNull(ops);
    assertEquals(6, ops.size());
    FoxWatchedGame game = new FoxWatchedGame();
    game.reset(ops);
    assertEquals(3, game.moveCount(), "three stones, one taken back, one more");
    String sgf = game.toSgf();
    assertTrue(sgf.contains("SZ[19]KM[7.5]RU[Chinese]"), sgf);
    assertTrue(sgf.contains("PB[柯洁]BR[9p]PW[Shin Jinseo]WR[8d]"), sgf);
    assertTrue(sgf.endsWith(";B[pd];W[dp];B[pp])"), sgf);

    game.apply(FoxWatchProtocol.operationNotify(fixture("moveNotify")));
    game.apply(FoxWatchProtocol.operationNotify(fixture("passNotify")));
    assertTrue(game.toSgf().endsWith(";B[pp];W[cd];B[])"), game.toSgf());
    game.apply(FoxWatchProtocol.operationNotify(fixture("resultNotify")));
    assertTrue(game.finished());
    assertTrue(game.toSgf().contains("RE[W+]"));
  }

  @Test
  void handicapStonesAreSetUpAndWhiteMovesFirst() throws IOException {
    FoxWatchedGame game = new FoxWatchedGame();
    game.reset(FoxWatchProtocol.enteredRoom(fixture("handicapEnter")));
    String sgf = game.toSgf();
    assertTrue(sgf.contains("KM[0.0]HA[2]"), sgf);
    assertTrue(sgf.contains("AB[pd][dp]"), sgf);
    assertTrue(sgf.endsWith(";W[cc])"), sgf);
    assertEquals("1d", FoxWatchedGame.rank(18));
    assertEquals("8k", FoxWatchedGame.rank(10));
  }

  @Test
  void shareLinksAreFoundInCopiedMessages() {
    FoxShareLink live =
        FoxShareLink.find(
            "【野狐围棋】快来观战 https://h5.foxwq.com/yehunewshare/?roomid=12345&svrtype=94"
                + "&svrid=7&createtime=1764400000&chessid=1796002018010001280&title=%E5%86%B3%E8%B5%9B"
                + " 复制打开");
    assertEquals(ROOM, live.room());
    assertTrue(live.live());
    assertEquals("1796002018010001280", live.chessId());
    assertEquals("决赛", live.title());
    FoxShareLink record =
        FoxShareLink.find("https://h5.foxwq.com/yehunewshare/?chessid=1796002018010001280&title=");
    assertEquals(null, record.room());
    assertEquals("1796002018010001280", record.chessId());
    assertNull(FoxShareLink.find("https://www.foxwq.com/news.html"));
    assertNull(FoxShareLink.find("no link here"));
  }
}
