package featurecat.lizzie.fox;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

/** The watch conversation, step by step, against a fake connection. */
class FoxLiveWatcherTest {
  private final List<byte[]> sent = new ArrayList<>();
  private final List<FoxLiveWatcher.State> states = new ArrayList<>();
  private final List<String> sgfs = new ArrayList<>();
  private Consumer<byte[]> deliver;
  private Runnable drop;
  private int connections;
  private boolean closed;

  private FoxLiveWatcher watcher() {
    FoxLiveWatcher.Connector connector =
        (onMessage, onClosed) -> {
          deliver = onMessage;
          drop = onClosed;
          connections++;
          return new FoxLiveWatcher.Socket() {
            @Override
            public void send(byte[] frame) {
              sent.add(frame);
            }

            @Override
            public void close() {
              closed = true;
            }
          };
        };
    FoxLiveWatcher.Listener listener =
        new FoxLiveWatcher.Listener() {
          @Override
          public void state(FoxLiveWatcher.State state) {
            states.add(state);
          }

          @Override
          public void game(FoxWatchedGame game) {
            sgfs.add(game.toSgf());
          }
        };
    return new FoxLiveWatcher(
        FoxWatchProtocolTest.ROOM, connector, listener, new ScheduledThreadPoolExecutor(1));
  }

  private static byte[] reply(int messageId, int serverType, String fixture) throws Exception {
    return FoxWatchProtocol.packet(
        messageId, serverType, null, null, FoxWatchProtocolTest.fixture(fixture));
  }

  @Test
  void findsTheServerEntersAsTouristAndFollowsMoves() throws Exception {
    FoxLiveWatcher w = watcher();
    w.start();
    assertArrayEquals(FoxWatchProtocolTest.fixture("sharePacket"), sent.get(0));

    deliver.accept(reply(102, FoxWatchProtocol.BROADCAST_MANAGER, "shareResponse"));
    FoxWatchProtocol.Packet tempId = FoxWatchProtocol.unpack(sent.get(1));
    assertEquals(FoxWatchProtocol.GET_TEMP_ID, tempId.messageId());
    assertEquals(30017, tempId.serverType());

    deliver.accept(reply(109, 30017, "tempIdResponse"));
    assertArrayEquals(FoxWatchProtocolTest.fixture("enterPacket"), sent.get(2));

    deliver.accept(reply(108, 30017, "enterResponse"));
    assertEquals(FoxLiveWatcher.State.WATCHING, states.get(states.size() - 1));
    assertTrue(sgfs.get(0).endsWith(";B[pd];W[dp];B[pp])"));
    assertTrue(sgfs.get(0).contains("GN[第3届 野狐杯 决赛]"), "title from the manager");

    deliver.accept(reply(103, 30017, "moveNotify"));
    assertTrue(sgfs.get(1).endsWith(";W[cd])"));
    deliver.accept(reply(103, 30017, "resultNotify"));
    assertEquals(FoxLiveWatcher.State.FINISHED, states.get(states.size() - 1));
    assertTrue(closed, "a finished game closes the connection");
  }

  @Test
  void aMissingRoomIsReportedAndOtherServersAreIgnored() throws Exception {
    FoxLiveWatcher w = watcher();
    w.start();
    deliver.accept(reply(109, 30017, "tempIdResponse")); // before any server is known
    assertEquals(1, sent.size());
    byte[] notFound =
        FoxWatchProtocol.packet(
            102,
            FoxWatchProtocol.BROADCAST_MANAGER,
            null,
            null,
            new FoxProto.Writer().varint(1, FoxWatchProtocol.ROOM_NOT_FOUND).toByteArray());
    deliver.accept(notFound);
    assertEquals(FoxLiveWatcher.State.NOT_FOUND, states.get(states.size() - 1));
  }

  @Test
  void stoppingLeavesTheRoom() throws Exception {
    FoxLiveWatcher w = watcher();
    w.start();
    deliver.accept(reply(102, FoxWatchProtocol.BROADCAST_MANAGER, "shareResponse"));
    deliver.accept(reply(109, 30017, "tempIdResponse"));
    deliver.accept(reply(108, 30017, "enterResponse"));
    w.stop();
    assertEquals(
        FoxWatchProtocol.LEAVE_ROOM,
        FoxWatchProtocol.unpack(sent.get(sent.size() - 1)).messageId());
    assertEquals(FoxLiveWatcher.State.STOPPED, states.get(states.size() - 1));
    assertTrue(closed);
    assertEquals(1, connections);
  }
}
