package featurecat.lizzie.phone;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class PhoneLinkTest {
  private final PhoneIdentity identity = PhoneIdentity.create();
  private final List<JSONObject> asked = new CopyOnWriteArrayList<>();
  private final BlockingQueue<Integer> counts = new LinkedBlockingQueue<>();
  private PhoneLink link;
  private volatile PhoneLink.Phone last;

  private PhoneLink open() throws Exception {
    link =
        new PhoneLink(
            identity,
            0,
            (question, phone) -> {
              asked.add(question);
              last = phone;
              if (question.has("break")) throw new IllegalStateException("broken on purpose");
              phone.send(new JSONObject().put("id", question.get("id")).put("heard", true));
            },
            () -> counts.add(link == null ? 0 : link.phones()));
    return link;
  }

  @AfterEach
  void close() {
    if (link != null) link.close();
  }

  private void untilPhones(int count) throws InterruptedException {
    Integer now;
    do {
      now = counts.poll(20, TimeUnit.SECONDS);
      assertNotNull(now, "no news of " + count + " phones");
    } while (now != count);
  }

  @Test
  void aPairedPhoneAsksAndGetsItsAnswers() throws Exception {
    try (FakePhone phone = new FakePhone(identity, open().port())) {
      phone.connect();
      JSONObject hello = new JSONObject().put("id", 1).put("key", identity.key());
      assertEquals(1, phone.ask(hello).getInt("id"));
      untilPhones(1);
      assertTrue(phone.ask(new JSONObject().put("id", 2)).getBoolean("heard"));
      // a long one comes in pieces
      int before = phone.sctp.heard.size();
      String longOne = new JSONObject().put("id", 3).put("sgf", "x".repeat(100_000)).toString();
      phone.sctp.send("+" + longOne.substring(0, 60_000));
      phone.sctp.send("." + longOne.substring(60_000));
      phone.until(() -> phone.sctp.heard.size() > before);
      assertEquals(100_000, asked.get(2).getString("sgf").length());
      assertFalse(last.isGone());
      link.close();
      assertTrue(last.isGone());
      phone.until(() -> phone.sctp.over);
    }
  }

  /** A firewall lets nobody in, but it lets in the answer to what went out first. */
  @Test
  void aPhoneThatDoesNotGetInIsCalledFromTheSamePort() throws Exception {
    BlockingQueue<byte[]> answers = new LinkedBlockingQueue<>();
    Meeting meeting = (topic, note) -> answers.add(note);
    String password = "abcdefghijklmnopqrstuvwx";
    try (FakePhone phone = new FakePhone(identity, open().port())) {
      InetSocketAddress own = new InetSocketAddress("127.0.0.1", link.port());
      link.place(new Reception.Place(List.of(own), false));
      JSONObject note =
          new JSONObject()
              .put("call", "0a".repeat(16))
              .put("user", "fone")
              .put("password", password)
              .put("places", List.of(List.of("127.0.0.1", phone.port())));
      byte[] nonce = new byte[Seal.NONCE];
      byte[] closed = identity.notes().close(Seal.From.PHONE, nonce, note.toString());
      link.take(meeting, Seal.join(new byte[] {Reception.CALL}, nonce, closed));
      assertNotNull(answers.poll(20, TimeUnit.SECONDS));
      // the phone's packet carries the address and port of the link, so the way is open now
      assertTrue(phone.isCalled("fone", password, 5000));
      phone.connect();
      assertEquals(
          1, phone.ask(new JSONObject().put("id", 1).put("key", identity.key())).get("id"));
    }
  }

  @Test
  void aLongAnswerGoesInPiecesThatFitAndCutNoLetter() {
    assertEquals(List.of("{}"), Talk.pieces("{}"));
    String text = "x".repeat(59_999) + "\uD83C\uDF32" + "y".repeat(70_000);
    List<String> pieces = Talk.pieces(text);
    assertEquals("++.", pieces.stream().map(p -> p.substring(0, 1)).collect(Collectors.joining()));
    assertEquals(text, pieces.stream().map(p -> p.substring(1)).collect(Collectors.joining()));
    for (String p : pieces) {
      assertTrue(p.length() <= 60_001);
      assertFalse(Character.isHighSurrogate(p.charAt(p.length() - 1)));
    }
  }

  @Test
  void someoneWithoutTheSecretGetsNoAnswer() throws Exception {
    try (FakePhone phone = new FakePhone(identity, open().port())) {
      assertFalse(phone.knock("not the password", 300));
      assertTrue(phone.knock(identity.password(), 5000));
      phone.connect();
      // it got in, but what it says first is not what the code says
      phone.say(new JSONObject().put("id", 1).put("key", "guess"));
      phone.until(() -> phone.sctp.over);
      assertTrue(asked.isEmpty());
      assertEquals(0, link.phones());
    }
  }

  @Test
  void aQuestionThatBreaksSomethingEndsOnlyThatPhone() throws Exception {
    try (FakePhone good = new FakePhone(identity, open().port());
        FakePhone bad = new FakePhone(identity, link.port())) {
      JSONObject hello = new JSONObject().put("id", 1).put("key", identity.key());
      good.connect();
      good.ask(hello);
      bad.connect();
      bad.say(new JSONObject().put("key", identity.key()).put("break", true));
      bad.until(() -> bad.sctp.over);
      assertTrue(good.ask(new JSONObject().put("id", 2)).getBoolean("heard"));
    }
  }

  @Test
  void aKnockIsOnlyAnsweredWhenItIsWhole() {
    InetSocketAddress from = new InetSocketAddress("127.0.0.1", 5);
    byte[] good = FakePhone.request("abc", "secret");
    assertNotNull(Stun.answer(good, "abc", "secret", from));
    assertNull(Stun.answer(good, "abd", "secret", from));
    assertNull(Stun.answer(good, "abc", "secrets", from));
    for (int length = 0; length < good.length; length++) {
      assertNull(Stun.answer(java.util.Arrays.copyOf(good, length), "abc", "secret", from));
    }
    for (int i = 0; i < good.length - 20; i++) {
      byte[] changed = good.clone();
      changed[i] ^= 4;
      assertNull(Stun.answer(changed, "abc", "secret", from), "byte " + i);
    }
  }

  @Test
  void thePortIsFreeAgainOnceClosed() throws Exception {
    int port = open().port();
    for (int i = 0; i < 5; i++) {
      link.close();
      link = new PhoneLink(identity, port, (question, phone) -> {}, () -> {});
    }
    assertEquals(port, link.port());
  }
}
