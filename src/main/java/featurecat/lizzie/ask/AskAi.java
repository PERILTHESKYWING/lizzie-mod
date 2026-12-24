package featurecat.lizzie.ask;

import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.study.StudyAnswer;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyQuery;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Answers a question about a position in words. A language model asks for experiments, KataGo runs
 * them, and every sentence of the answer names the experiment that shows it. A sentence that names
 * none, or speaks of moves and points its experiment does not have, is left out.
 */
public final class AskAi {
  /** The language model: the whole conversation in, its reply out. Blocks. */
  @FunctionalInterface
  public interface Model {
    String reply(List<Turn> talk) throws IOException, InterruptedException;
  }

  /**
   * @param role "system", "user" or "assistant"
   */
  public record Turn(String role, String text) {}

  /**
   * A position KataGo looked at.
   *
   * @param moves the moves played from the position asked about
   * @param blackFirst who plays the first of them
   * @param answer what KataGo says after them
   */
  public record Test(List<String> moves, boolean blackFirst, StudyAnswer answer) {
    public Test {
      moves = List.copyOf(moves);
    }

    boolean blackToMove() {
      return moves.size() % 2 == 0 == blackFirst;
    }

    /** Black's lead there. */
    public double blackLead() {
      return blackToMove() ? answer.bestLead() : -answer.bestLead();
    }

    /** What was played and what KataGo expects next. */
    public List<String> line() {
      List<String> line = new ArrayList<>(moves);
      answer.best().ifPresent(best -> line.addAll(best.line()));
      return line;
    }
  }

  /**
   * A sentence of the answer and the experiment that shows it, counted from 0; test 0 is the
   * position asked about.
   */
  public record Said(String text, int test) {}

  public record Reply(List<Said> said, List<Test> tests) {
    public Reply {
      said = List.copyOf(said);
      tests = List.copyOf(tests);
    }
  }

  /** The model gave no answer that its experiments show. */
  public static final class NothingShown extends IOException {
    private static final long serialVersionUID = 1L;

    NothingShown() {
      super("no sentence of the answer was backed by a test");
    }
  }

  private static final int ROUNDS = 5;
  private static final int TESTS_A_ROUND = 4;
  private static final int LONGEST = 12;
  private static final int VISITS = 200;
  private static final int LINE = 8;

  /** How far a number may be from what the test says. */
  private static final double OFF = 0.75;

  private static final Pattern POINT =
      Pattern.compile("(?<![A-Za-z0-9])([A-HJ-T])(1[0-9]|[1-9])(?![0-9])");
  private static final Pattern AMOUNT =
      Pattern.compile(
          "(\\d+(?:\\.\\d+)?)\\s*(?:points?|\u76ee|\u70b9|\u9ede|\uc9d1|\u0e41\u0e15\u0e49\u0e21)",
          Pattern.CASE_INSENSITIVE);

  private final StudyEngine engine;
  private final int visits;

  public AskAi(StudyEngine engine) {
    this(engine, VISITS);
  }

  AskAi(StudyEngine engine, int visits) {
    this.engine = engine;
    this.visits = visits;
  }

  /**
   * Answers {@code question}. Blocks, so it is not for the event thread.
   *
   * @param language the language of the answer, in English, such as "Korean"
   * @param earlier what was asked and answered before about this position
   * @param tested hears each experiment as it is started
   */
  public Reply ask(
      Model model,
      String question,
      String language,
      StudyQuery position,
      List<Turn> earlier,
      StudyEngine.Job job,
      Consumer<List<String>> tested)
      throws IOException, InterruptedException {
    boolean black = position.blackToMove();
    List<Test> tests = new ArrayList<>();
    tested.accept(List.of());
    tests.add(test(position, List.of(), black, job));
    List<Turn> talk = new ArrayList<>();
    talk.add(new Turn("system", rules(language)));
    talk.addAll(earlier);
    talk.add(
        new Turn(
            "user", facts(position) + "\n" + words(tests, 0) + "\n\nThe question: " + question));
    boolean told = false;
    for (int round = 0; round < ROUNDS; round++) {
      if (job.isCancelled()) throw new CancellationException();
      String reply = model.reply(talk);
      if (job.isCancelled()) throw new CancellationException();
      talk.add(new Turn("assistant", reply));
      JSONObject said = json(reply);
      JSONArray wanted = said == null ? null : said.optJSONArray("test");
      boolean last = round == ROUNDS - 2;
      if (wanted != null && !wanted.isEmpty()) {
        talk.add(
            new Turn(
                "user",
                run(position, wanted, tests, job, tested)
                    + (last ? "\nNo more tests now. Give the answer." : "")));
        continue;
      }
      JSONArray sentences = said == null ? null : said.optJSONArray("say");
      List<Said> shown = new ArrayList<>();
      List<String> wrong = new ArrayList<>();
      if (sentences == null) wrong.add("The reply was not the JSON object asked for.");
      else check(sentences, position, tests, shown, wrong);
      if (!shown.isEmpty() && (wrong.isEmpty() || told || round >= ROUNDS - 1)) {
        return new Reply(shown, tests);
      }
      told = true;
      talk.add(
          new Turn(
              "user",
              String.join("\n", wrong) + "\nGive the whole answer again, or ask for tests first."));
    }
    throw new NothingShown();
  }

  private String run(
      StudyQuery position,
      JSONArray wanted,
      List<Test> tests,
      StudyEngine.Job job,
      Consumer<List<String>> tested)
      throws IOException {
    StringBuilder said = new StringBuilder();
    for (int i = 0; i < Math.min(TESTS_A_ROUND, wanted.length()); i++) {
      List<String> moves = moves(wanted.optJSONArray(i));
      String problem = problem(position, moves);
      if (problem != null) {
        said.append("Not possible: ").append(String.join(" ", moves)).append(". ");
        said.append(problem).append('\n');
        continue;
      }
      tested.accept(moves);
      tests.add(test(position, moves, position.blackToMove(), job));
      said.append(words(tests, tests.size() - 1)).append('\n');
    }
    return said.isEmpty() ? "No test was asked for." : said.toString().trim();
  }

  private static List<String> moves(JSONArray moves) {
    List<String> list = new ArrayList<>();
    for (int i = 0; moves != null && i < Math.min(LONGEST, moves.length()); i++) {
      String move = moves.optString(i).trim().toUpperCase(Locale.ROOT);
      list.add(move.equals("PASS") ? "pass" : move);
    }
    return list;
  }

  /** What keeps the moves from being played, or null. */
  private static String problem(StudyQuery position, List<String> moves) {
    if (moves.isEmpty()) return "There is no move.";
    StudyQuery at = position;
    for (String move : moves) {
      if (!move.equals("pass") && !WhyNot.isLegal(at, move)) {
        return move + " cannot be played there.";
      }
      at = at.play(move);
    }
    return null;
  }

  private Test test(StudyQuery position, List<String> moves, boolean black, StudyEngine.Job job)
      throws IOException {
    StudyQuery at = position;
    for (String move : moves) at = at.play(move);
    try {
      return new Test(moves, black, engine.ask(at.visits(visits), job).join());
    } catch (CompletionException e) {
      if (e.getCause() instanceof IOException cause) throw cause;
      if (e.getCause() instanceof CancellationException cause) throw cause;
      throw e;
    }
  }

  // What the model is told

  static String rules(String language) {
    return """
        You are a strong and kind Go teacher. You explain one position to an amateur.
        You never judge a position from your own reading: KataGo does that. You may ask for tests:
        KataGo then plays the moves you name from the position and tells you what it sees.

        Reply with one JSON object and nothing else. Either ask for tests, at most %d at a time,
        each a list of moves from the position with the colours taking turns ("pass" is a move):
        {"test": [["Q5", "R4"], ["pass", "Q5"]]}
        or give the answer, two to five short sentences, each with the number of the test that
        shows what it says:
        {"say": [{"text": "...", "test": 2}]}

        How to be a good teacher:
        - Test the move the question is about, the natural answers to it, and the better move.
          To see what a move threatens, let the other side pass after it.
        - Say why in words a player uses: which stones are cut off, which group lacks eyes, who has
          sente, what is too small. Name points like Q5. Do not talk about win rates or visits.
        - Name only moves that are in the test you give, and only its numbers, rounded.
        - No greeting, no praise, no summary at the end.
        - Write in %s.
        """
        .formatted(TESTS_A_ROUND, language);
  }

  /** The board as text, with the side to move. */
  static String facts(StudyQuery query) {
    GoPosition position = query.position();
    StringBuilder text = new StringBuilder("The position. X is Black, O is White.\n");
    StringBuilder columns = new StringBuilder("   ");
    for (int x = 0; x < position.width(); x++) {
      columns.append(' ').append(StudyQuery.name(x, position.width(), 1).charAt(0));
    }
    text.append(columns).append('\n');
    for (int y = 0; y < position.height(); y++) {
      text.append(String.format(Locale.ROOT, "%2d ", position.height() - y));
      for (int x = 0; x < position.width(); x++) {
        byte stone = position.get(y * position.width() + x);
        text.append(' ');
        text.append(stone == GoPosition.BLACK ? 'X' : stone == GoPosition.WHITE ? 'O' : '.');
      }
      text.append('\n');
    }
    text.append(columns).append('\n');
    JSONArray moves = query.json().getJSONArray("moves");
    if (!moves.isEmpty()) {
      text.append("The last moves of the game:");
      for (int i = Math.max(0, moves.length() - 6); i < moves.length(); i++) {
        JSONArray move = moves.getJSONArray(i);
        text.append(' ').append(move.getString(0)).append(' ').append(move.getString(1));
      }
      text.append('\n');
    }
    return text.append(position.isBlackToMove() ? "Black" : "White").append(" to move.").toString();
  }

  /** A test as the model reads it. */
  static String words(List<Test> tests, int index) {
    Test test = tests.get(index);
    boolean black = test.blackToMove();
    double lead = test.blackLead();
    StringBuilder text = new StringBuilder("Test ").append(index).append(": ");
    text.append(
        test.moves().isEmpty() ? "the position itself" : "after " + String.join(" ", test.moves()));
    text.append(". ").append(black ? "Black" : "White").append(" to move, ");
    text.append(lead >= 0 ? "Black" : "White");
    text.append(String.format(Locale.ROOT, " is ahead by %.1f points", Math.abs(lead)));
    if (index > 0) {
      double change = lead - tests.get(0).blackLead();
      text.append(
          String.format(
              Locale.ROOT,
              " (%.1f points better for %s than test 0)",
              Math.abs(change),
              change >= 0 ? "Black" : "White"));
    }
    text.append(". Best moves now:");
    int shown = 0;
    for (StudyAnswer.Move move : test.answer().moves()) {
      if (shown++ == (index == 0 ? 5 : 3)) break;
      double worse = test.answer().bestLead() - move.lead();
      text.append("\n  ").append(move.move());
      if (shown > 1) text.append(String.format(Locale.ROOT, " (%.1f worse)", Math.max(0, worse)));
      List<String> line = move.line();
      text.append(", expected: ");
      text.append(String.join(" ", line.subList(0, Math.min(LINE, line.size()))));
    }
    return text.toString();
  }

  // What the model says

  /** The JSON object in a reply that may have other text around it, or null. */
  static JSONObject json(String reply) {
    int from = reply.indexOf('{');
    int to = reply.lastIndexOf('}');
    if (from < 0 || to < from) return null;
    try {
      return new JSONObject(reply.substring(from, to + 1));
    } catch (JSONException e) {
      return null;
    }
  }

  /** Sorts the sentences into those their tests show and what is wrong with the others. */
  static void check(
      JSONArray sentences,
      StudyQuery position,
      List<Test> tests,
      List<Said> shown,
      List<String> wrong) {
    for (int i = 0; i < sentences.length(); i++) {
      JSONObject sentence = sentences.optJSONObject(i);
      String text = sentence == null ? "" : sentence.optString("text").strip();
      int number = sentence == null ? -1 : sentence.optInt("test", -1);
      if (text.isEmpty()) continue;
      if (number < 0 || number >= tests.size()) {
        wrong.add("\"" + text + "\" names no test there is.");
        continue;
      }
      String problem = problem(text, position, tests, number);
      if (problem == null) shown.add(new Said(text, number));
      else wrong.add("\"" + text + "\": " + problem);
    }
  }

  private static String problem(String text, StudyQuery position, List<Test> tests, int number) {
    Test test = tests.get(number);
    GoPosition board = position.position();
    Set<String> known = new HashSet<>(test.moves());
    for (StudyAnswer.Move move : test.answer().moves()) {
      known.addAll(move.line().subList(0, Math.min(LINE, move.line().size())));
      known.add(move.move());
    }
    tests.get(0).answer().best().ifPresent(best -> known.add(best.move()));
    Matcher point = POINT.matcher(text);
    while (point.find()) {
      String name = point.group(1) + point.group(2);
      int at = StudyQuery.point(name, board.width(), board.height());
      if (at < 0) return name + " is not on the board.";
      if (!known.contains(name) && board.get(at) == GoPosition.EMPTY) {
        return name + " is not in test " + number + ".";
      }
    }
    List<Double> amounts = new ArrayList<>();
    amounts.add(test.blackLead());
    amounts.add(tests.get(0).blackLead());
    amounts.add(test.blackLead() - tests.get(0).blackLead());
    for (StudyAnswer.Move move : test.answer().moves()) {
      amounts.add(test.answer().bestLead() - move.lead());
      amounts.add(move.lead());
    }
    Matcher amount = AMOUNT.matcher(text);
    while (amount.find()) {
      double value = Double.parseDouble(amount.group(1));
      if (amounts.stream().noneMatch(a -> Math.abs(Math.abs(a) - value) <= OFF)) {
        return amount.group(1) + " points is not what test " + number + " says.";
      }
    }
    return null;
  }
}
