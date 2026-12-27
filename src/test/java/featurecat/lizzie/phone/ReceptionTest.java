package featurecat.lizzie.phone;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class ReceptionTest {
  private static final String PASSWORD = "abcdefghijklmnopqrstuvwx";
  private static final String CALL = "0a".repeat(16);
  private static final InetSocketAddress HOME = new InetSocketAddress("192.168.1.20", 41_717);

  private record Packet(byte[] data, InetSocketAddress to) {}

  private record Note(String topic, byte[] note) {}

  private final PhoneIdentity identity = PhoneIdentity.create();
  private final List<Packet> packets = new ArrayList<>();
  private final List<Note> notes = new ArrayList<>();
  private final List<Runnable> lookUps = new ArrayList<>();
  private final List<JSONObject> asked = new ArrayList<>();
  private final Meeting meeting = (topic, note) -> notes.add(new Note(topic, note));
  private PhoneLink.Phone phone;

  private final PhoneLink.Post post =
      new PhoneLink.Post() {
        @Override
        public void transmit(byte[] data, InetSocketAddress to) {
          packets.add(new Packet(data, to));
        }

        @Override
        public void handOver(Runnable task) {
          task.run();
        }
      };

  private final Reception reception =
      new Reception(
          identity,
          (question, from) -> {
            asked.add(question);
            phone = from;
          },
          post,
          List.of("127.0.0.1:3478"),
          lookUps::add,
          new Random(5));

  private void place(boolean outside) {
    reception.place(new Reception.Place(List.of(HOME), outside));
  }

  /** A phone leaves its note. */
  private void call(String id, Object[]... places) {
    JSONArray all = new JSONArray();
    for (Object[] one : places) all.put(new JSONArray(one));
    JSONObject said = new JSONObject().put("call", id).put("user", "fone");
    leave(said.put("password", PASSWORD).put("places", all));
  }

  private void leave(JSONObject said) {
    byte[] nonce = new byte[Seal.NONCE];
    nonce[3] = 9;
    byte[] closed = identity.notes().close(Seal.From.PHONE, nonce, said.toString());
    reception.take(meeting, Seal.join(new byte[] {Reception.CALL}, nonce, closed), 0);
  }

  /** What the computer's last note says. */
  private JSONObject answer() {
    Note last = notes.get(notes.size() - 1);
    assertEquals(identity.topic() + "/" + CALL, last.topic());
    byte[] note = last.note();
    assertEquals(Reception.CALL, note[0]);
    byte[] nonce = Arrays.copyOfRange(note, 1, 13);
    String text =
        identity.notes().open(Seal.From.COMPUTER, nonce, Arrays.copyOfRange(note, 13, note.length));
    return new JSONObject(text);
  }

  private List<String> knockedAt() {
    List<String> all =
        packets.stream()
            .filter(p -> Stun.answer(p.data(), "fone", PASSWORD, HOME) != null)
            .map(p -> p.to().getAddress().getHostAddress() + ":" + p.to().getPort())
            .collect(Collectors.toList());
    packets.clear();
    return all;
  }

  /** A letter of the phone in the talk that the last answer allowed. */
  private void letter(Seal seal, int number, String text) {
    byte[] closed = seal.close(Seal.From.PHONE, Seal.nonce(Seal.From.PHONE, number), text);
    byte[] count = ByteBuffer.allocate(4).putInt(number).array();
    byte[] id = HexFormat.of().parseHex(CALL);
    reception.take(meeting, Seal.join(new byte[] {Reception.TALK}, id, count, closed), 0);
  }

  /** What the {@code number}th letter of the computer says; it is the last note. */
  private String heard(Seal seal, int number) {
    byte[] note = notes.get(notes.size() - 1).note();
    assertEquals(Reception.TALK, note[0]);
    assertEquals(number, ByteBuffer.wrap(note).getInt(17));
    return seal.open(
        Seal.From.COMPUTER,
        Seal.nonce(Seal.From.COMPUTER, number),
        Arrays.copyOfRange(note, 21, note.length));
  }

  @Test
  void thePhoneIsCalledWhereverItMayBe() {
    place(true);
    call(CALL, new Object[] {"192.168.1.30", 5000}, new Object[] {"81.2.69.160", 6000});
    JSONObject answer = answer();
    assertEquals(CALL, answer.getString("call"));
    assertEquals("[[\"192.168.1.20\",41717]]", answer.getJSONArray("places").toString());
    reception.tick(0);
    assertEquals(List.of("192.168.1.30:5000", "81.2.69.160:6000"), knockedAt());
    reception.tick(100);
    assertEquals(List.of(), knockedAt());
    // the phone tells more as it learns more, and it is the same call
    call(CALL, new Object[] {"2001:db8::7", 7000});
    reception.tick(200);
    assertEquals(3, knockedAt().size());
    reception.tick(16_000);
    assertEquals(List.of(), knockedAt());
    assertTrue(reception.isBusy());
    reception.tick(31_000);
    assertFalse(reception.isBusy());
    int before = notes.size();
    call(CALL, new Object[] {"192.168.1.30", 5000});
    assertEquals(before, notes.size(), "a note of an old call means nothing");
  }

  @Test
  void whatStrangersLeaveIsNotAnswered() {
    place(true);
    reception.take(meeting, new byte[] {Reception.CALL}, 0);
    reception.take(meeting, new byte[80], 0);
    reception.take(meeting, new byte[] {Reception.TALK, 1, 2}, 0);
    PhoneIdentity other = PhoneIdentity.create();
    byte[] nonce = new byte[Seal.NONCE];
    byte[] closed = other.notes().close(Seal.From.PHONE, nonce, "{\"call\":\"" + CALL + "\"}");
    reception.take(meeting, Seal.join(new byte[] {Reception.CALL}, nonce, closed), 0);
    // and what is no call although it is closed well
    leave(new JSONObject());
    leave(new JSONObject().put("call", "x").put("user", "fone").put("password", PASSWORD));
    call(CALL.substring(2), new Object[] {"192.168.1.30", 5000});
    assertTrue(notes.isEmpty());
    assertFalse(reception.isBusy());
    // names are only looked up in the home network
    call(CALL, new Object[] {"example.org", 80}, new Object[] {"192.168.1.30", 70_000});
    assertEquals(1, lookUps.size(), "only the public server's");
    reception.tick(0);
    assertEquals(List.of(), knockedAt());
  }

  @Test
  void theComputerLearnsHowItLooksFromOutsideAndSaysSo() throws Exception {
    place(true);
    call(CALL, new Object[] {"0a1b-2c.local", 5000}, new Object[] {"81.2.69.7", 5000});
    assertEquals(2, lookUps.size());
    lookUps.get(1).run();
    Packet question = packets.remove(0);
    assertEquals(new InetSocketAddress("127.0.0.1", 3478), question.to());
    byte[] number = Arrays.copyOfRange(question.data(), 8, 20);
    byte[] seen = {1, 1, 0, 12, 0x21, 0x12, (byte) 0xA4, 0x42};
    byte[] address = {0, 0x20, 0, 8, 0, 1, 0x21 ^ 0x12, 0x12 ^ 0x34, 0, 0, 0, 0};
    byte[] ip = {81, 2, 69, 7};
    for (int i = 0; i < 4; i++) address[8 + i] = (byte) (ip[i] ^ seen[4 + i]);
    reception.server(Seal.join(seen, new byte[12], address));
    assertEquals(1, answer().getJSONArray("places").length(), "an answer to nobody's question");
    reception.server(Seal.join(seen, number, address));
    assertEquals("[\"81.2.69.7\",4660]", answer().getJSONArray("places").get(1).toString());

    // both are at 81.2.69.7, so the phone is one of the neighbours, though nobody knows its name
    reception.tick(0);
    assertEquals(List.of("81.2.69.7:5000"), knockedAt());
    reception.tick(800);
    List<String> doors = knockedAt();
    assertEquals(254, doors.size());
    assertTrue(doors.contains("192.168.1.254:5000"));
    reception.reached("fone");
    reception.tick(5000);
    assertEquals(1, knockedAt().size(), "found");
  }

  @Test
  void aTalkGoesThroughTheMeetingPointWhereNoWayOpens() {
    place(true);
    call(CALL);
    Seal seal = identity.call(CALL, answer().getString("ours"));
    letter(seal, 0, new JSONObject().put("id", 1).put("key", identity.key()).toString());
    assertEquals(1, asked.size());
    assertEquals(1, reception.phones());
    letter(seal, 0, "{\"id\":7}");
    assertEquals(1, asked.size(), "the same letter again");
    phone.send(new JSONObject().put("id", 1));
    assertEquals("{\"id\":1}", heard(seal, 0));
    letter(seal, 1, "");
    assertEquals("", heard(seal, 1), "both are still there");
    reception.tick(49_000);
    assertFalse(phone.isGone());
    letter(seal, 2, "+{\"id\":2,\"sgf\":\"");
    letter(seal, 3, ".xyz\"}");
    assertEquals("xyz", asked.get(1).getString("sgf"));
    letter(seal, 4, Reception.GOODBYE);
    assertTrue(phone.isGone());
    reception.tick(1);
    assertEquals(0, reception.phones());
    assertFalse(reception.isBusy());
  }

  @Test
  void aTalkEndsWhenALetterIsMissingOrThePhoneIsSilentOrDoesNotKnowTheCode() {
    place(true);
    String hello = new JSONObject().put("id", 1).put("key", identity.key()).toString();
    call(CALL);
    Seal seal = identity.call(CALL, answer().getString("ours"));
    letter(seal, 0, hello);
    letter(seal, 2, "{}");
    assertTrue(phone.isGone());
    reception.tick(0);
    assertEquals(Reception.GOODBYE, heard(seal, 0));

    String next = CALL.replace('a', 'b');
    call(next);
    assertNotNull(notes.get(notes.size() - 1));
    assertTrue(reception.isBusy());
    reception.tick(60_000);
    assertFalse(reception.isBusy());
    assertEquals(1, asked.size());
  }

  @Test
  void aComputerThatStaysAtHomeAnswersOnlyThere() {
    place(false);
    call(CALL, new Object[] {"192.168.1.30", 5000}, new Object[] {"81.2.69.160", 6000});
    assertTrue(lookUps.isEmpty(), "nobody outside is asked");
    JSONObject answer = answer();
    assertFalse(answer.has("ours"));
    reception.tick(0);
    assertEquals(List.of("192.168.1.30:5000"), knockedAt());
    letter(identity.call(CALL, "00".repeat(16)), 0, "{}");
    assertTrue(asked.isEmpty());
    assertNull(phone);
  }
}
