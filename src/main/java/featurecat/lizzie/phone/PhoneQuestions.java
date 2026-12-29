package featurecat.lizzie.phone;

import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.logging.LogCategories;
import featurecat.lizzie.study.HumanLens;
import featurecat.lizzie.study.StudyAnswer;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyQuery;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * What a paired phone may ask of this computer: to search a position, to say what a player of some
 * rank would do in it, what its AI Coach needs (see {@link CoachQuestions}), to keep a game, and
 * for the number of a player on Fox. Every question carries an {@code id} that its answer repeats.
 * Points are numbers, row by row from the top left, with -1 for a pass.
 */
public final class PhoneQuestions implements PhoneLink.Questions {
  private static final Logger LOG = LoggerFactory.getLogger(LogCategories.REMOTE);

  /** Answers what this package knows nothing of, such as the player's progress. */
  @FunctionalInterface
  public interface More {
    /** The answer, which may take its time, or null when the question is not known here either. */
    CompletableFuture<JSONObject> answer(JSONObject question);
  }

  private static final int MOST_VISITS = 200_000;
  private static final int MOST_CANDIDATES = 20;
  private static final int LONGEST_LINE = 24;
  private static final int LONGEST_GAME = 2000;
  private static final Pattern PROFILE = Pattern.compile("[a-z0-9_]{1,40}");

  /** The phone counts handicap points and prisoners into the komi itself. */
  private static JSONObject rules(boolean territory) {
    return new JSONObject()
        .put("ko", "SIMPLE")
        .put("scoring", territory ? "TERRITORY" : "AREA")
        .put("tax", territory ? "SEKI" : "NONE")
        .put("suicide", false)
        .put("hasButton", false)
        .put("whiteHandicapBonus", "0");
  }

  private final StudyEngine engine;
  private final PhoneGames games;
  private final PhonePlayers players;
  private final Supplier<JSONObject> about;
  private final More more;

  public PhoneQuestions(
      StudyEngine engine, PhoneGames games, PhonePlayers players, Supplier<JSONObject> about) {
    this(engine, games, players, about, question -> null);
  }

  /**
   * @param about what the phone should know of this computer, asked again at every greeting
   * @param more answers the questions that are left
   */
  public PhoneQuestions(
      StudyEngine engine,
      PhoneGames games,
      PhonePlayers players,
      Supplier<JSONObject> about,
      More more) {
    this.engine = engine;
    this.games = games;
    this.players = players;
    this.about = about;
    this.more = more;
  }

  @Override
  public void ask(JSONObject question, PhoneLink.Phone phone) {
    Object id = question.opt("id");
    try {
      switch (question.optString("do")) {
        case "hello" -> phone.send(about.get().put("id", id));
        case "wake" -> wake(id, phone);
        case "search" -> search(id, question, phone);
        case "look" -> look(id, question, phone);
        case "turn" -> coach(id, CoachQuestions.turn(position(question), question), phone);
        case "review" ->
            coach(
                id, CoachQuestions.review(position(question), profile(question), question), phone);
        case "save" -> games.save(question, problem -> phone.send(done(id, problem)));
        case "player" ->
            players.find(
                question.getString("name"),
                (uid, problem) ->
                    phone.send(
                        uid == null ? problem(id, problem) : done(id, null).put("uid", uid)));
        default -> more(id, question, phone);
      }
    } catch (JSONException | IllegalArgumentException e) {
      phone.send(problem(id, "The question was not understood: " + e.getMessage()));
    }
  }

  private void more(Object id, JSONObject question, PhoneLink.Phone phone) {
    CompletableFuture<JSONObject> answer = more.answer(question);
    if (answer == null) phone.send(problem(id, "This Lizzie does not know that question yet."));
    else send(id, answer, phone, a -> a);
  }

  private static JSONObject done(Object id, String problem) {
    return problem == null ? new JSONObject().put("id", id) : problem(id, problem);
  }

  private static JSONObject problem(Object id, String text) {
    return new JSONObject().put("id", id).put("error", text);
  }

  /**
   * Starts the engine, so the phone knows when it can count on it. The question is about the usual
   * board, which every engine takes, whatever it is set up for.
   */
  private void wake(Object id, PhoneLink.Phone phone) {
    StudyQuery empty = StudyQuery.of(new GoPosition(19, 19), "chinese", 7);
    answer(id, empty.visits(1), phone, a -> new JSONObject());
  }

  private void search(Object id, JSONObject question, PhoneLink.Phone phone) {
    int visits = Math.max(1, Math.min(MOST_VISITS, question.getInt("visits")));
    StudyQuery query = position(question).visits(visits);
    int size = query.width();
    if (question.optBoolean("ownership")) query = query.ownership();
    if (question.optBoolean("policy")) query = query.policy();
    if (question.has("only")) query = query.only(names(question.getJSONArray("only"), size));
    if (question.has("without")) query = query.without(name(question.getInt("without"), size));
    if (question.has("profile")) {
      query = as(profile(question), query).setting("rootNumSymmetriesToSample", 2);
    }
    answer(id, query, phone, a -> found(a, size));
  }

  private void look(Object id, JSONObject question, PhoneLink.Phone phone) {
    StudyQuery query = as(profile(question), position(question).visits(1).ownership());
    answer(
        id,
        query,
        phone,
        a ->
            standing(a)
                .put("ownership", numbers(a.ownership(), 100))
                .put("policy", numbers(a.human(), 100_000)));
  }

  private static String profile(JSONObject question) {
    String profile = question.getString("profile");
    if (!PROFILE.matcher(profile).matches()) throw new IllegalArgumentException("profile");
    return profile;
  }

  /** People play on from the last moves, which KataGo's analysis leaves out unless told. */
  private static StudyQuery as(String profile, StudyQuery query) {
    return query.human(profile).setting("ignorePreRootHistory", false);
  }

  private static List<String> names(JSONArray points, int size) {
    List<String> names = new ArrayList<>();
    for (int i = 0; i < points.length(); i++) names.add(name(points.getInt(i), size));
    if (names.isEmpty()) throw new IllegalArgumentException("only");
    return names;
  }

  private void answer(
      Object id, StudyQuery query, PhoneLink.Phone phone, Function<StudyAnswer, JSONObject> words) {
    send(id, engine.ask(query, job(phone)), phone, words);
  }

  private void coach(Object id, StudyQuery query, PhoneLink.Phone phone) {
    send(id, engine.askRaw(query, job(phone)), phone, CoachQuestions::answer);
  }

  private static StudyEngine.Job job(PhoneLink.Phone phone) {
    return new StudyEngine.Job() {
      @Override
      public boolean isCancelled() {
        return phone.isGone();
      }
    };
  }

  private static <T> void send(
      Object id, CompletableFuture<T> asked, PhoneLink.Phone phone, Function<T, JSONObject> words) {
    asked
        .thenApply(words)
        .whenComplete(
            (answer, failure) ->
                phone.send(failure == null ? answer.put("id", id) : failed(id, failure)));
  }

  private static JSONObject failed(Object id, Throwable failure) {
    Throwable cause = failure instanceof CompletionException ? failure.getCause() : failure;
    if (cause instanceof HumanLens.NoHumanNetwork) {
      return problem(id, "The human network is not on this computer.").put("human", false);
    }
    if (!(cause instanceof CancellationException)) {
      LOG.warn("A question of the phone was not answered", cause);
    }
    String text = cause.getLocalizedMessage();
    return problem(id, text == null || text.isBlank() ? cause.toString() : text);
  }

  /** The position of a question, checked, since KataGo stops at some it cannot make sense of. */
  static StudyQuery position(JSONObject question) {
    int size = question.getInt("size");
    double komi = question.getDouble("komi");
    if (size < 2 || size > 19) throw new IllegalArgumentException("size");
    if (!(Math.abs(komi) <= 150) || komi * 2 != Math.rint(komi * 2)) {
      throw new IllegalArgumentException("komi");
    }
    JSONArray stones = new JSONArray();
    put(stones, "B", question.optJSONArray("black"), size);
    put(stones, "W", question.optJSONArray("white"), size);
    JSONArray moves = new JSONArray();
    JSONArray line = question.getJSONArray("moves");
    if (line.length() > 2 * LONGEST_GAME) throw new IllegalArgumentException("moves");
    for (int i = 0; i + 1 < line.length(); i += 2) {
      String colour = line.getInt(i) == 1 ? "B" : "W";
      moves.put(new JSONArray().put(colour).put(name(line.getInt(i + 1), size)));
    }
    return StudyQuery.of(
        new JSONObject()
            .put("initialStones", stones)
            .put("initialPlayer", question.optInt("first", 1) == 2 ? "W" : "B")
            .put("moves", moves)
            .put("rules", rules(question.optBoolean("territory")))
            .put("komi", komi)
            .put("boardXSize", size)
            .put("boardYSize", size));
  }

  private static void put(JSONArray stones, String colour, JSONArray points, int size) {
    for (int i = 0; points != null && i < points.length(); i++) {
      int point = points.getInt(i);
      if (point < 0) throw new IllegalArgumentException("stones");
      stones.put(new JSONArray().put(colour).put(name(point, size)));
    }
  }

  private static String name(int point, int size) {
    if (point < -1 || point >= size * size) throw new IllegalArgumentException("point " + point);
    return StudyQuery.name(point, size, size);
  }

  /** The numbers of the position, for the side to move. */
  private static JSONObject standing(StudyAnswer answer) {
    return new JSONObject()
        .put("visits", answer.visits())
        .put("winrate", round(answer.winrate(), 100_000))
        .put("lead", round(answer.lead(), 100));
  }

  static JSONObject found(StudyAnswer answer, int size) {
    JSONArray moves = new JSONArray();
    for (StudyAnswer.Move move : answer.moves()) {
      if (moves.length() >= MOST_CANDIDATES) break;
      List<String> line = move.line();
      JSONArray points = new JSONArray();
      for (int i = 0; i < Math.min(LONGEST_LINE, line.size()); i++) {
        points.put(StudyQuery.point(line.get(i), size, size));
      }
      moves.put(
          new JSONObject()
              .put("point", StudyQuery.point(move.move(), size, size))
              .put("visits", move.visits())
              .put("winrate", round(move.winrate(), 100_000))
              .put("lead", round(move.lead(), 100))
              .put("prior", round(move.prior(), 100_000))
              .put("line", points));
    }
    JSONObject found = standing(answer).put("moves", moves);
    if (answer.ownership().length > 0) found.put("ownership", numbers(answer.ownership(), 100));
    if (answer.policy().length > 0) found.put("policy", numbers(answer.policy(), 100_000));
    if (answer.human().length > 0) found.put("human", numbers(answer.human(), 100_000));
    if (!Double.isNaN(answer.humanWinrate())) {
      found.put("humanWinrate", round(answer.humanWinrate(), 100_000));
    }
    return found;
  }

  private static JSONArray numbers(double[] values, int steps) {
    JSONArray array = new JSONArray();
    for (double value : values) array.put(round(value, steps));
    return array;
  }

  private static double round(double value, int steps) {
    return Double.isFinite(value) ? Math.rint(value * steps) / steps : 0;
  }
}
