package featurecat.lizzie.phone;

import featurecat.lizzie.logging.LogCategories;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONException;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * What is said between this computer and one phone, whichever way it goes ({@link PhoneLink} or
 * {@link Reception}): whole questions out of pieces, and none of them is answered before the phone
 * has shown that it knows the code. Everything here happens on the link's thread, except {@link
 * #send}.
 */
abstract class Talk implements PhoneLink.Phone {
  private static final Logger LOG = LoggerFactory.getLogger(LogCategories.REMOTE);

  private static final int LONGEST = 8 << 20;

  /** This many letters always fit into one message. */
  private static final int PIECE = 60_000;

  private final PhoneIdentity identity;
  private final PhoneLink.Questions questions;
  private final StringBuilder pieces = new StringBuilder();
  private boolean known;
  volatile boolean gone;

  Talk(PhoneIdentity identity, PhoneLink.Questions questions) {
    this.identity = identity;
    this.questions = questions;
  }

  /** Runs a task on the link's thread. */
  abstract void handOver(Runnable task);

  /** Sends one message to the phone; on the link's thread. */
  abstract void put(String text);

  /** How the phone came, for the log. */
  abstract String way();

  /** Whether the phone has shown that it knows the code. */
  boolean isKnown() {
    return known;
  }

  /**
   * Browsers know no message longer than 256 KB, so a long one comes and goes in pieces: "+" in
   * front of a piece says that more follow, "." that it is the last.
   */
  void piece(String text) {
    char first = text.isEmpty() ? '{' : text.charAt(0);
    if (first != '+' && first != '.') {
      hear(text);
      return;
    }
    pieces.append(text, 1, text.length());
    if (pieces.length() > LONGEST || !known) {
      gone = true;
    } else if (first == '.') {
      String whole = pieces.toString();
      pieces.setLength(0);
      hear(whole);
    }
  }

  private void hear(String text) {
    JSONObject said;
    try {
      said = new JSONObject(text);
    } catch (JSONException e) {
      return;
    }
    if (!known) {
      byte[] key = said.optString("key").getBytes(StandardCharsets.UTF_8);
      byte[] ours = identity.key().getBytes(StandardCharsets.UTF_8);
      if (!MessageDigest.isEqual(key, ours)) {
        gone = true;
        return;
      }
      known = true;
      LOG.info("A paired phone connected {}", way());
    }
    questions.ask(said, this);
  }

  @Override
  public void send(JSONObject answer) {
    List<String> all = pieces(answer.toString());
    handOver(
        () -> {
          for (String text : all) if (!gone) put(text);
        });
  }

  @Override
  public boolean isGone() {
    return gone;
  }

  static List<String> pieces(String text) {
    if (text.length() <= PIECE) return List.of(text);
    List<String> all = new ArrayList<>();
    for (int from = 0, to; from < text.length(); from = to) {
      to = Math.min(text.length(), from + PIECE);
      // a letter of two halves stays together
      if (to < text.length() && Character.isHighSurrogate(text.charAt(to - 1))) to--;
      all.add((to < text.length() ? "+" : ".") + text.substring(from, to));
    }
    return all;
  }
}
