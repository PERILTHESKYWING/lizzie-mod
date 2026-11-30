package featurecat.lizzie.fox;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Fox's public game-watching protocol, as used by its own share page ({@code
 * h5.foxwq.com/yehunewshare}) to follow a game anonymously over {@code wss://wss.foxwq.com}.
 *
 * <p>Frames: a 2-byte big-endian length (of everything after it), a 2-byte message type, a flag
 * byte, the body and an Adler-32 checksum of the bytes after the length. Watch messages travel as
 * type {@value #GATEWAY_PACKET}: a 2-byte head length, a protobuf head ({@code Common.FGWHead}:
 * message id, server it is for, the tourist identity) and the protobuf request or response. Only
 * the messages needed to watch are here: find the room's server, get a tourist id, enter the room
 * without logging in (the reply carries every operation so far), heartbeats, and the operation
 * notifications that follow (stones, passes, undos, the result).
 */
public final class FoxWatchProtocol {
  public static final String SERVER = "wss://wss.foxwq.com:443";
  static final int GATEWAY_PACKET = 26200;
  static final int BIG_FRAME = 32767;

  /** Server type of the broadcast manager, which knows which server holds a room. */
  static final int BROADCAST_MANAGER = 30016;

  // Broadcast manager messages.
  static final int GET_SERVER_BY_SHARE = 102;
  // Broadcast server messages.
  static final int OPERATION_NOTIFY = 103;
  static final int RESET_NOTIFY = 104;
  static final int CLOSE_NOTIFY = 106;
  static final int HEART_BEAT = 107;
  static final int ENTER_ROOM_NO_LOGIN = 108;
  static final int GET_TEMP_ID = 109;
  static final int LEAVE_ROOM = 101;

  // Operation types (game messages).
  static final int OP_START = 107;
  static final int OP_STONE = 203;
  static final int OP_PASS = 206;
  static final int OP_UNDO = 213;
  static final int OP_RESULT = 403;
  static final int OP_SWAP_COLORS = 600;

  /** Results the broadcast manager gives for a room. */
  static final int OK = 0;

  static final int ROOM_NOT_FOUND = 110101;

  private static final int CLIENT_TYPE = 13;
  private static final int ACCOUNT_TYPE = 1;

  private FoxWatchProtocol() {}

  /** Identifies a room: the game server holding it and the room's number and creation time. */
  public record RoomKey(int serverType, int serverId, int roomId, long createTime) {
    byte[] encode() {
      return new FoxProto.Writer()
          .varint(1, serverType)
          .varint(2, serverId)
          .varint(3, roomId)
          .varint(4, createTime)
          .toByteArray();
    }

    static RoomKey decode(FoxProto.Reader r) {
      int type = 0, id = 0, room = 0;
      long created = 0;
      while (r.next()) {
        switch (r.field()) {
          case 1 -> type = r.int32();
          case 2 -> id = r.int32();
          case 3 -> room = r.int32();
          case 4 -> created = r.varint();
          default -> r.skip();
        }
      }
      return new RoomKey(type, id, room, created);
    }
  }

  /** A server to send room messages to. */
  record Server(int type, int id) {}

  /** A decoded gateway packet. */
  record Packet(int messageId, int serverType, byte[] body) {}

  /** One step of a game as the server records it. */
  record Operation(int type, byte[] data, int seq) {}

  // ---- framing ----

  static byte[] frame(int messageType, byte[] payload) {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    int length = 3 + payload.length + 4;
    out.write(length >> 8 & 255);
    out.write(length & 255);
    out.write(messageType >> 8 & 255);
    out.write(messageType & 255);
    out.write(0);
    out.writeBytes(payload);
    byte[] head = out.toByteArray();
    int checksum = adler32(head, 2, head.length - 2);
    out.write(checksum >>> 24 & 255);
    out.write(checksum >>> 16 & 255);
    out.write(checksum >>> 8 & 255);
    out.write(checksum & 255);
    return out.toByteArray();
  }

  static int adler32(byte[] data, int offset, int length) {
    long a = 1, b = 0;
    for (int i = 0; i < length; i++) {
      a = (a + (data[offset + i] & 255)) % 65521;
      b = (b + a) % 65521;
    }
    return (int) (b << 16 | a);
  }

  /** A request for {@code serverType} (and {@code serverId} when known) as a frame to send. */
  static byte[] packet(
      int messageId, int serverType, Integer serverId, Long touristId, byte[] body) {
    FoxProto.Writer head =
        new FoxProto.Writer()
            .varint(1, messageId)
            .varint(2, messageId)
            .varint(3, 0)
            .varint(5, CLIENT_TYPE)
            .varint(6, ACCOUNT_TYPE)
            .varint(7, serverType);
    if (serverId != null) head.varint(8, serverId);
    if (touristId != null) head.bytes(11, new FoxProto.Writer().varint(1, touristId).toByteArray());
    byte[] h = head.toByteArray();
    ByteArrayOutputStream payload = new ByteArrayOutputStream();
    payload.write(h.length >> 8 & 255);
    payload.write(h.length & 255);
    payload.writeBytes(h);
    payload.writeBytes(body);
    return frame(GATEWAY_PACKET, payload.toByteArray());
  }

  /** The gateway packet in a received frame, or null for other or malformed frames. */
  static Packet unpack(byte[] frame) {
    if (frame.length < 7) return null;
    int length = (frame[0] & 255) << 8 | (frame[1] & 255);
    int offset = 2;
    if (length == BIG_FRAME) {
      if (frame.length < 8) return null;
      length =
          (frame[4] & 255) << 24
              | (frame[5] & 255) << 16
              | (frame[6] & 255) << 8
              | (frame[7] & 255);
      offset = 8;
    }
    if (frame.length < offset + 3 + 4) return null;
    int type = (frame[offset] & 255) << 8 | (frame[offset + 1] & 255);
    if (type != GATEWAY_PACKET) return null;
    int rawStart = offset + 3;
    int rawEnd = frame.length - 4;
    if (rawEnd - rawStart < 2) return null;
    int headLength = (frame[rawStart] & 255) << 8 | (frame[rawStart + 1] & 255);
    int bodyStart = rawStart + 2 + headLength;
    if (bodyStart > rawEnd) return null;
    int messageId = 0, serverType = 0;
    FoxProto.Reader head = new FoxProto.Reader(frame, rawStart + 2, headLength);
    while (head.next()) {
      switch (head.field()) {
        case 1 -> messageId = head.int32();
        case 7 -> serverType = head.int32();
        default -> head.skip();
      }
    }
    byte[] body = new byte[rawEnd - bodyStart];
    System.arraycopy(frame, bodyStart, body, 0, body.length);
    return new Packet(messageId, serverType, body);
  }

  // ---- requests ----

  static byte[] findServer(RoomKey room) {
    return packet(
        GET_SERVER_BY_SHARE,
        BROADCAST_MANAGER,
        null,
        null,
        new FoxProto.Writer().bytes(1, room.encode()).toByteArray());
  }

  static byte[] tempId(Server server) {
    return packet(GET_TEMP_ID, server.type(), server.id(), null, new byte[0]);
  }

  static byte[] enterRoom(Server server, long touristId, RoomKey room) {
    return packet(
        ENTER_ROOM_NO_LOGIN,
        server.type(),
        server.id(),
        touristId,
        new FoxProto.Writer().bytes(1, room.encode()).toByteArray());
  }

  static byte[] heartBeat(Server server, long touristId, int seq) {
    return packet(
        HEART_BEAT,
        server.type(),
        server.id(),
        touristId,
        new FoxProto.Writer().varint(1, seq).toByteArray());
  }

  static byte[] leaveRoom(Server server, long touristId) {
    return packet(LEAVE_ROOM, server.type(), server.id(), touristId, new byte[0]);
  }

  // ---- responses ----

  /** The broadcast manager's answer: the result and the server holding the room. */
  record ServerAnswer(int result, Server server, RoomSummary summary) {}

  /** What the manager says about a room before entering it. */
  public record RoomSummary(String title, String black, String white, int moves) {}

  static ServerAnswer serverAnswer(byte[] body) {
    int result = -1;
    Server server = null;
    RoomSummary summary = null;
    FoxProto.Reader r = new FoxProto.Reader(body);
    while (r.next()) {
      switch (r.field()) {
        case 1 -> result = r.int32();
        case 2 -> {
          if (server == null) server = serverInfo(r.message());
          else r.skip();
        }
        case 3 -> summary = roomSummary(r.message());
        default -> r.skip();
      }
    }
    return new ServerAnswer(result, server, summary);
  }

  private static Server serverInfo(FoxProto.Reader r) {
    int type = 0, id = 0;
    while (r.next()) {
      switch (r.field()) {
        case 1 -> type = r.int32();
        case 2 -> id = r.int32();
        default -> r.skip();
      }
    }
    return new Server(type, id);
  }

  private static RoomSummary roomSummary(FoxProto.Reader r) {
    String title = "", black = "", white = "";
    int moves = 0;
    while (r.next()) {
      switch (r.field()) {
        case 2 -> {
          String[] user = userNameAndColor(r.message(), 2, 8);
          if ("2".equals(user[1])) white = user[0];
          else if (black.isEmpty()) black = user[0];
          else white = user[0];
        }
        case 8 -> {
          FoxProto.Reader show = r.message();
          while (show.next()) {
            if (show.field() == 2) title = show.string();
            else show.skip();
          }
        }
        case 17 -> moves = r.int32();
        default -> r.skip();
      }
    }
    return new RoomSummary(title, black, white, moves);
  }

  private static String[] userNameAndColor(FoxProto.Reader r, int nameField, int colorField) {
    String name = "";
    int color = 0;
    while (r.next()) {
      if (r.field() == nameField) name = r.string();
      else if (r.field() == colorField) color = r.int32();
      else r.skip();
    }
    return new String[] {name, Integer.toString(color)};
  }

  /** The tourist id from a temp-id answer, or -1 when refused. */
  static long touristId(byte[] body) {
    int result = -1;
    long id = -1;
    FoxProto.Reader r = new FoxProto.Reader(body);
    while (r.next()) {
      switch (r.field()) {
        case 1 -> result = r.int32();
        case 2 -> {
          FoxProto.Reader t = r.message();
          while (t.next()) {
            if (t.field() == 1) id = t.varint();
            else t.skip();
          }
        }
        default -> r.skip();
      }
    }
    return result == OK ? id : -1;
  }

  /** The operations so far from an enter-room answer; null when the room refused us. */
  static List<Operation> enteredRoom(byte[] body) {
    int result = -1;
    List<Operation> ops = new ArrayList<>();
    FoxProto.Reader r = new FoxProto.Reader(body);
    while (r.next()) {
      switch (r.field()) {
        case 1 -> result = r.int32();
        case 2 -> {
          FoxProto.Reader detail = r.message();
          while (detail.next()) {
            if (detail.field() == 2) operations(detail.message(), 2, ops);
            else detail.skip();
          }
        }
        default -> r.skip();
      }
    }
    return result == OK ? ops : null;
  }

  /** All operations of a room, sent again when the server resets its record of it. */
  static List<Operation> resetOperations(byte[] body) {
    List<Operation> ops = new ArrayList<>();
    operations(new FoxProto.Reader(body), 2, ops);
    return ops;
  }

  private static void operations(FoxProto.Reader list, int field, List<Operation> out) {
    while (list.next()) {
      if (list.field() == field) out.add(operation(list.message()));
      else list.skip();
    }
  }

  static Operation operationNotify(byte[] body) {
    FoxProto.Reader r = new FoxProto.Reader(body);
    while (r.next()) {
      if (r.field() == 1) return operation(r.message());
      r.skip();
    }
    return null;
  }

  private static Operation operation(FoxProto.Reader r) {
    int type = 0, seq = 0;
    byte[] data = new byte[0];
    while (r.next()) {
      switch (r.field()) {
        case 2 -> type = r.int32();
        case 3 -> data = r.bytes();
        case 4 -> seq = r.int32();
        default -> r.skip();
      }
    }
    return new Operation(type, data, seq);
  }

  // ---- operation payloads ----

  /** A player as the game start describes them. */
  record Player(String name, int grade, int color) {}

  /** A stone of the game start: a handicap stone, or a move already played. */
  record StartStone(int flag, int x, int y, int color) {}

  /** The game start: board, rules and players. */
  record Start(
      int boardSize, int handicap, int chessRule, List<Player> players, List<StartStone> stones) {}

  static final int STONE_FLAG_MOVE = 1;
  static final int STONE_FLAG_PASS = 2;
  static final int STONE_FLAG_HANDICAP = 3;

  static Start start(byte[] data) {
    int size = 19, handicap = 0, chessRule = 0;
    List<Player> players = new ArrayList<>();
    List<StartStone> stones = new ArrayList<>();
    FoxProto.Reader r = new FoxProto.Reader(data);
    while (r.next()) {
      switch (r.field()) {
        case 1 -> {
          FoxProto.Reader rule = r.message();
          while (rule.next()) {
            switch (rule.field()) {
              case 1 -> size = rule.int32();
              case 3 -> handicap = rule.int32();
              case 9 -> chessRule = rule.int32();
              default -> rule.skip();
            }
          }
        }
        case 9 -> {
          FoxProto.Reader u = r.message();
          String name = "";
          int grade = 0, color = 0;
          while (u.next()) {
            switch (u.field()) {
              case 3 -> name = u.string();
              case 4 -> grade = u.int32();
              case 6 -> color = u.int32();
              default -> u.skip();
            }
          }
          players.add(new Player(name, grade, color));
        }
        case 18 -> {
          FoxProto.Reader s = r.message();
          int flag = STONE_FLAG_MOVE, x = 0, y = 0, color = 0;
          while (s.next()) {
            switch (s.field()) {
              case 1 -> flag = s.int32();
              case 2 -> x = s.int32();
              case 3 -> y = s.int32();
              case 4 -> color = s.int32();
              default -> s.skip();
            }
          }
          stones.add(new StartStone(flag, x, y, color));
        }
        default -> r.skip();
      }
    }
    if (size != 9 && size != 11 && size != 13 && size != 19) size = 19;
    return new Start(size, handicap, chessRule, players, stones);
  }

  /** A stone: column and row from the top left, colour 1 black, 2 white. */
  record Stone(int x, int y, int color) {}

  static Stone stone(byte[] data) {
    int x = -1, y = -1, color = 0;
    FoxProto.Reader r = new FoxProto.Reader(data);
    while (r.next()) {
      switch (r.field()) {
        case 1 -> x = r.int32();
        case 2 -> y = r.int32();
        case 3 -> color = r.int32();
        default -> r.skip();
      }
    }
    return new Stone(x, y, color);
  }

  static int undoSteps(byte[] data) {
    FoxProto.Reader r = new FoxProto.Reader(data);
    while (r.next()) {
      if (r.field() == 2) return r.int32();
      r.skip();
    }
    return 0;
  }

  /** Winner: 1 black, 2 white, 0 a draw. */
  static int winner(byte[] data) {
    FoxProto.Reader r = new FoxProto.Reader(data);
    while (r.next()) {
      if (r.field() == 2) return r.int32();
      r.skip();
    }
    return 0;
  }
}
