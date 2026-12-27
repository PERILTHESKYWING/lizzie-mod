package featurecat.lizzie.phone;

import featurecat.lizzie.logging.LogCategories;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.UnknownHostException;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Takes the notes that phones leave at the meeting points ({@link MeetingPoints}). A note says
 * where the phone is; the computer then calls the phone, from the same port that it listens on.
 * That is what makes the way safe from firewalls: they let in the answer to a packet that went out
 * from here, whatever they were told about strangers. When no way opens at all, the talk itself
 * goes through the meeting point.
 *
 * <p>Lives on the link's thread. All notes are closed with keys from the code ({@link Seal}), so
 * those of strangers are not even answered.
 */
final class Reception {
  private static final Logger LOG = LoggerFactory.getLogger(LogCategories.REMOTE);

  /** The first byte of a note says what it is: a call, or a part of a talk. */
  static final byte CALL = 1;

  static final byte TALK = 2;

  /** A letter that only says goodbye; an empty one says that somebody is still there. */
  static final String GOODBYE = "-";

  private static final int ID = 16;
  private static final int MOST = 8;
  private static final int MOST_PLACES = 24;
  private static final int REMEMBERED = 256;

  /** For so long the computer knocks at every place where the phone may be. */
  private static final long KNOCKS = 15_000;

  private static final long BETWEEN_KNOCKS = 200;

  /** A name of the home network is looked up by then, or not at all. */
  private static final long LOOKED_UP = 700;

  private static final long BETWEEN_ROUNDS = 1_500;
  private static final int ROUNDS = 3;

  /** A phone says at least every 15 seconds that it is still there. */
  private static final long GONE = 50_000;

  private static final Pattern CALL_NAME = Pattern.compile("[0-9a-f]{32}");
  private static final Pattern USER = Pattern.compile("[A-Za-z0-9+/]{4,256}");
  private static final Pattern PASSWORD = Pattern.compile("[A-Za-z0-9+/]{22,256}");
  private static final Pattern NUMBERS =
      Pattern.compile("\\d{1,3}(\\.\\d{1,3}){3}|[0-9a-fA-F.]*:[0-9a-fA-F:.]*");
  private static final Pattern HOME_NAME = Pattern.compile("[0-9A-Za-z-]{1,63}\\.local");

  /**
   * Where the computer is.
   *
   * @param addresses its own ones that a phone may reach
   * @param outside whether phones may come from outside the home
   */
  record Place(List<InetSocketAddress> addresses, boolean outside) {
    static final Place UNKNOWN = new Place(List.of(), false);
  }

  /** One phone that called. */
  private final class Call extends Talk {
    final String id;
    final String ours;
    final Seal seal;
    final String user;
    final String password;
    final Set<InetSocketAddress> places = new LinkedHashSet<>();

    /** Names of the home network, with the port the phone listens on there. */
    final Map<String, Integer> hidden = new LinkedHashMap<>();

    final long since;
    Meeting at;
    long nextKnock;
    long nextRound;
    int rounds;
    boolean reached;
    boolean talks;
    long heard;
    int in;
    int out;

    Call(String id, String user, String password, Meeting at, long now) {
      super(identity, questions);
      this.id = id;
      this.user = user;
      this.password = password;
      this.at = at;
      this.since = now;
      this.heard = now;
      this.nextRound = now + LOOKED_UP;
      byte[] part = new byte[ID];
      random.nextBytes(part);
      this.ours = HexFormat.of().formatHex(part);
      this.seal = identity.call(id, ours);
    }

    @Override
    void handOver(Runnable task) {
      post.handOver(task);
    }

    @Override
    void put(String text) {
      byte[] closed = seal.close(Seal.From.COMPUTER, Seal.nonce(Seal.From.COMPUTER, out), text);
      byte[] number = ByteBuffer.allocate(4).putInt(out++).array();
      at.leave(
          MeetingPoints.toPhone(topic, id),
          Seal.join(new byte[] {TALK}, HexFormat.of().parseHex(id), number, closed));
    }

    @Override
    String way() {
      return "through a meeting point";
    }

    boolean knocks(long now) {
      return !talks && now - since < KNOCKS;
    }

    boolean isOver(long now) {
      return gone || now - heard > (talks ? GONE : 2 * KNOCKS);
    }
  }

  private final PhoneIdentity identity;
  private final PhoneLink.Questions questions;
  private final PhoneLink.Post post;
  private final Executor names;
  private final Random random;
  private final Outside outside;
  private final String topic;
  private final Seal notes;
  private final Map<String, Call> calls = new LinkedHashMap<>();

  /** Calls that are over; a note that someone copied and leaves again means nothing. */
  private final Set<String> past = new LinkedHashSet<>();

  private Place place = Place.UNKNOWN;

  Reception(
      PhoneIdentity identity,
      PhoneLink.Questions questions,
      PhoneLink.Post post,
      List<String> servers,
      Executor names,
      Random random) {
    this.identity = identity;
    this.questions = questions;
    this.post = post;
    this.names = names;
    this.random = random;
    this.topic = identity.topic();
    this.notes = identity.notes();
    this.outside = new Outside(servers, post, names, random, this::seen);
  }

  void place(Place place) {
    this.place = place;
  }

  /** Whether there is anything to do over time. */
  boolean isBusy() {
    return !calls.isEmpty();
  }

  /** How many phones talk through a meeting point. */
  int phones() {
    return (int) calls.values().stream().filter(call -> call.isKnown() && !call.gone).count();
  }

  void take(Meeting at, byte[] note, long now) {
    if (note[0] == CALL) call(at, note, now);
    else if (note[0] == TALK) talk(at, note, now);
  }

  private void call(Meeting at, byte[] note, long now) {
    int from = 1 + Seal.NONCE;
    if (note.length <= from) return;
    String text =
        notes.open(
            Seal.From.PHONE,
            Arrays.copyOfRange(note, 1, from),
            Arrays.copyOfRange(note, from, note.length));
    if (text == null) return;
    try {
      JSONObject said = new JSONObject(text);
      String id = said.getString("call");
      Call call = calls.get(id);
      if (call == null) {
        String user = said.getString("user");
        String password = said.getString("password");
        boolean sound =
            CALL_NAME.matcher(id).matches()
                && USER.matcher(user).matches()
                && PASSWORD.matcher(password).matches();
        if (!sound || past.contains(id)) return;
        if (calls.size() >= MOST) end(calls.values().iterator().next());
        call = new Call(id, user + ":" + identity.name(), password, at, now);
        calls.put(id, call);
        LOG.info("A phone calls");
      }
      call.at = at;
      if (place.outside()) outside.look(now);
      places(call, said.getJSONArray("places"));
      answer(call);
    } catch (JSONException e) {
      LOG.debug("A phone's note makes no sense", e);
    }
  }

  private void places(Call call, JSONArray told) {
    for (int i = 0; i < Math.min(told.length(), MOST_PLACES); i++) {
      JSONArray one = told.getJSONArray(i);
      String where = one.getString(0);
      int port = one.getInt(1);
      if (port < 1 || port > 65_535) continue;
      if (NUMBERS.matcher(where).matches()) {
        try {
          visit(call, InetAddress.getByName(where), port);
        } catch (UnknownHostException e) {
          LOG.debug("{} is no address", where);
        }
      } else if (HOME_NAME.matcher(where).matches() && call.hidden.put(where, port) == null) {
        names.execute(() -> lookUp(call, where, port));
      }
    }
  }

  /** Browsers hide the phone's address at home behind a name that only the home network knows. */
  private void lookUp(Call call, String name, int port) {
    try {
      InetAddress[] found = InetAddress.getAllByName(name);
      post.handOver(
          () -> {
            call.hidden.remove(name);
            for (InetAddress address : found) visit(call, address, port);
          });
    } catch (UnknownHostException e) {
      LOG.debug("The home network does not know the phone's name");
    }
  }

  private void visit(Call call, InetAddress address, int port) {
    boolean usable =
        !address.isAnyLocalAddress() && !address.isMulticastAddress() && isAllowed(address);
    if (usable && call.places.size() < MOST_PLACES) {
      call.places.add(new InetSocketAddress(address, port));
    }
  }

  private boolean isAllowed(InetAddress address) {
    return place.outside()
        || address.isSiteLocalAddress()
        || address.isLinkLocalAddress()
        || address.isLoopbackAddress();
  }

  /** Tells the phone where to find us, and our part of the call's name. */
  private void answer(Call call) {
    Set<InetSocketAddress> known = new LinkedHashSet<>(place.addresses());
    JSONObject said = new JSONObject().put("call", call.id);
    if (place.outside()) {
      known.addAll(outside.seen());
      said.put("ours", call.ours);
    }
    JSONArray places = new JSONArray();
    for (InetSocketAddress one : known) {
      String address = one.getAddress().getHostAddress();
      places.put(new JSONArray().put(address).put(one.getPort()));
    }
    byte[] nonce = new byte[Seal.NONCE];
    random.nextBytes(nonce);
    byte[] closed = notes.close(Seal.From.COMPUTER, nonce, said.put("places", places).toString());
    call.at.leave(
        MeetingPoints.toPhone(topic, call.id), Seal.join(new byte[] {CALL}, nonce, closed));
  }

  /** A public server said how this computer looks from outside. */
  private void seen() {
    for (Call call : calls.values()) if (!call.talks && !call.reached) answer(call);
  }

  /** Takes a public server's answer. */
  void server(byte[] data) {
    outside.take(data);
  }

  /** A packet of a phone came through to the port. */
  void reached(String user) {
    for (Call call : calls.values()) if (call.user.startsWith(user + ":")) call.reached = true;
  }

  private void talk(Meeting at, byte[] note, long now) {
    int from = 1 + ID + 4;
    if (note.length <= from) return;
    Call call = calls.get(HexFormat.of().formatHex(note, 1, 1 + ID));
    if (call == null || !place.outside()) return;
    int number = ByteBuffer.wrap(note).getInt(1 + ID);
    String text =
        call.seal.open(
            Seal.From.PHONE,
            Seal.nonce(Seal.From.PHONE, number),
            Arrays.copyOfRange(note, from, note.length));
    if (text == null || number < call.in) return;
    call.at = at;
    call.heard = now;
    call.talks = true;
    // letters come in order or not at all, so one that is missing will not come any more
    if (number > call.in || text.equals(GOODBYE)) {
      call.gone = true;
      return;
    }
    call.in++;
    try {
      if (text.isEmpty()) call.put("");
      else call.piece(text);
    } catch (RuntimeException e) {
      // one phone's trouble must not end the line for the others
      LOG.warn("A phone said something that could not be handled", e);
      call.gone = true;
    }
  }

  void tick(long now) {
    for (Iterator<Call> all = calls.values().iterator(); all.hasNext(); ) {
      Call call = all.next();
      if (call.isOver(now)) {
        all.remove();
        leave(call);
      } else if (call.knocks(now)) {
        knock(call, now);
      }
    }
  }

  private void knock(Call call, long now) {
    if (now >= call.nextKnock) {
      call.nextKnock = now + BETWEEN_KNOCKS;
      for (InetSocketAddress one : call.places) knock(call, one);
    }
    if (!call.reached && call.rounds < ROUNDS && now >= call.nextRound && isAtHome(call)) {
      if (call.rounds++ == 0) LOG.info("The phone is at home, but nobody knows its name there");
      call.nextRound = now + BETWEEN_ROUNDS;
      Set<Integer> ports = new HashSet<>(call.hidden.values());
      for (InetSocketAddress own : place.addresses()) {
        for (InetAddress neighbour : LocalAddresses.neighbours(own.getAddress())) {
          for (int port : ports) knock(call, new InetSocketAddress(neighbour, port));
        }
      }
    }
  }

  /**
   * Whether the phone is in the same home: the internet sees both at one address. Then the computer
   * finds it even if nobody knows its name, by knocking at each door of the home.
   */
  private boolean isAtHome(Call call) {
    return !call.hidden.isEmpty()
        && outside.seen().stream()
            .anyMatch(
                own -> call.places.stream().anyMatch(p -> p.getAddress().equals(own.getAddress())));
  }

  private void knock(Call call, InetSocketAddress to) {
    byte[] transaction = new byte[Stun.TRANSACTION];
    random.nextBytes(transaction);
    post.transmit(Stun.knock(call.user, call.password, transaction), to);
  }

  private void end(Call call) {
    calls.remove(call.id);
    leave(call);
  }

  private void leave(Call call) {
    if (call.talks) call.put(GOODBYE);
    call.gone = true;
    past.add(call.id);
    if (past.size() > REMEMBERED) past.remove(past.iterator().next());
  }

  void close() {
    for (Call call : List.copyOf(calls.values())) end(call);
  }
}
