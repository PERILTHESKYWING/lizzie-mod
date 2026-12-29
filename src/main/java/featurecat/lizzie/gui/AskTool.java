package featurecat.lizzie.gui;

import featurecat.lizzie.ask.AskAi;
import featurecat.lizzie.ask.WhyNot;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.study.GameStudy;
import featurecat.lizzie.study.Region;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyQuery;
import java.awt.BorderLayout;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * "Ask why": a click on any point plays it and shows on the board what is wrong with it. With a
 * language model set up, a question can be asked in words too; KataGo tries out what the model
 * wants to say, and each sentence of the answer plays the line that shows it.
 */
final class AskTool implements StudyTool {
  private static final int BEAT = 420;

  /** The model is told this many of the last questions about the position. */
  private static final int EARLIER = 2;

  private final StudyDesk desk;
  private final AskModels models;
  private final WhyNot whyNot;
  private final AskAi ai;
  private final StudyAsk asks = new StudyAsk(this::failed);

  /** The move asked about last. */
  private String asked;

  private final ExecutorService talking =
      Executors.newSingleThreadExecutor(
          r -> {
            Thread t = new Thread(r, "ask-why");
            t.setDaemon(true);
            return t;
          });

  private final JPanel view = new JPanel(new BorderLayout());
  private final StudyText word = new StudyText("", StudyUi.LARGE, true, StudyUi.TEXT);
  private final StudyText line = StudyText.body("");
  private final StudyButton after;
  private final StudyButton better;
  private final JComponent lines;
  private final StudyColumn sentences = new StudyColumn();
  private final StudyNotice notice;
  private final StudyColumn foot = new StudyColumn(StudyUi.PAD);
  private final StudyField field;
  private final StudyButton send;
  private final StudyText connectAbout = StudyText.muted(StudyTexts.get("Study.ask.connect.about"));
  private final StudyButton connect;

  /** The position asked about; null while another mode has the board. */
  private BoardHistoryNode node;

  /** Who plays there; the user can change the turn. */
  private boolean black;

  private WhyNot.Reason reason;
  private AskAi.Reply reply;
  private final List<AskSentence> shown = new ArrayList<>();
  private final List<AskAi.Turn> earlier = new ArrayList<>();

  /** The question being answered in words; stops it when the player moves on. */
  private StudyEngine.Job question = new StudyEngine.Job();

  private volatile AskModels.Talk talk;

  AskTool(StudyDesk desk) {
    this.desk = desk;
    this.models = desk.models();
    this.whyNot = new WhyNot(desk.engine());
    this.ai = new AskAi(desk.engine());
    this.notice = new StudyNotice(desk);
    after = StudyButton.choice("", () -> show(false));
    better = StudyButton.choice("", () -> show(true));
    lines = StudyRow.equal(6, after, better);
    field = new StudyField("", this::send);
    send = StudyButton.main(StudyTexts.get("Study.ask.send"), this::send);
    connect = StudyButton.plain(StudyTexts.get("Study.ask.connect"), this::connect);
    view.setOpaque(false);
    StudyColumn head = new StudyColumn(StudyUi.PAD);
    head.put(word, 6);
    head.put(line, 8);
    head.put(lines, 16);
    head.put(notice.view(), 14);
    head.setBorder(BorderFactory.createEmptyBorder(0, 0, 10, 0));
    view.add(head, BorderLayout.NORTH);
    StudyColumn inset = new StudyColumn(StudyUi.PAD - 12);
    inset.put(sentences, 0);
    view.add(inset.scrolling(), BorderLayout.CENTER);
    foot.setBorder(BorderFactory.createEmptyBorder(0, 0, 16, 0));
    view.add(foot, BorderLayout.SOUTH);
    showFoot();
  }

  @Override
  public String title() {
    return StudyTexts.get("Study.ask");
  }

  @Override
  public JComponent view() {
    return view;
  }

  @Override
  public void opened() {
    at(desk.game().current());
    lookForModel();
  }

  /** Goes to a position, where nothing was asked yet. */
  private void at(BoardHistoryNode position) {
    node = position;
    black = position == null || position.getData().blackToPlay;
    clear();
  }

  @Override
  public void closed() {
    asks.drop();
    stopTalking();
    desk.hideSuggestions(this, false);
  }

  @Override
  public void boardChanged() {
    BoardHistoryNode now = desk.boardTaken() ? null : desk.game().current();
    if (now != node || now != null && now.getData().blackToPlay != black) at(now);
  }

  /** Forgets the last answer: the board shows another position. */
  private void clear() {
    asks.drop();
    stopTalking();
    earlier.clear();
    reason = null;
    reply = null;
    sentences.clear();
    shown.clear();
    notice.hide();
    word.setText(StudyTexts.get("Study.ask.hint"), StudyUi.TEXT);
    line.setVisible(false);
    lines.setVisible(false);
    desk.drawing().clear();
    desk.hideSuggestions(this, false);
    StudyPanel.refresh(view);
  }

  private void failed(Throwable failure) {
    clear();
    notice.failed(failure, () -> ask(asked));
  }

  // A move on the board

  @Override
  public boolean boardClicked(int x, int y) {
    if (node == null || node != desk.game().current()) return false;
    StudyQuery position = desk.query(node);
    String move = StudyQuery.name(y * position.width() + x, position.width(), position.height());
    if (WhyNot.isLegal(position, move)) ask(move);
    return true;
  }

  private void ask(String move) {
    asked = move;
    StudyQuery position = desk.query(node);
    clear();
    desk.hideSuggestions(this, true); // the engine's own moves would stand among the answer's
    word.setText(StudyTexts.get("Study.ask.trying", move), StudyUi.MUTED);
    desk.drawing().stone(point(move), position.blackToMove(), null, 0).play(desk.boardArea());
    asks.ask(job -> whyNot.ask(position, move, job), this::found);
  }

  private void found(WhyNot.Reason found) {
    reason = found;
    boolean best = found.move().equalsIgnoreCase(found.best());
    after.setText(found.move());
    better.setText(StudyTexts.get("Study.ask.better", found.best()));
    lines.setVisible(true);
    better.setVisible(!best);
    show(false);
  }

  /** What the column says about the move, or about the better one while that is on the board. */
  private void say(boolean better) {
    boolean best = better || reason.move().equalsIgnoreCase(reason.best());
    String points = // a point more or less only matters when there are few
        reason.lost() < 3
            ? String.format(Locale.ROOT, "%.1f", reason.lost())
            : String.valueOf(Math.round(reason.lost()));
    word.setText(
        best
            ? StudyTexts.get("Study.ask.best", reason.best())
            : reason.isGood()
                ? StudyTexts.get("Study.ask.good", reason.move())
                : StudyTexts.get("Study.ask.loses", reason.move(), points),
        best || reason.isGood() ? StudyUi.GREEN : StudyUi.RED);
    GrillMeHost game = desk.game();
    String why = better ? "" : why(reason, game.boardWidth(), game.boardHeight());
    line.setText(why);
    line.setVisible(!why.isEmpty());
    StudyPanel.refresh(view);
  }

  private static String side(boolean black) {
    return StudyTexts.get(black ? "Study.black" : "Study.white");
  }

  /** The answer to the move, and what it decides. */
  static String why(WhyNot.Reason reason, int width, int height) {
    if (reason.isGood()) return "";
    String text = "";
    if (reason.line().size() > 1) {
      text = StudyTexts.get("Study.ask.answer", side(!reason.black()), reason.line().get(1));
    }
    int shown = 0;
    for (WhyNot.Fate fate : reason.fates()) {
      if (shown++ == 2) break;
      String group =
          StudyTexts.get(
              fate.dies() ? "Study.ask.dies" : "Study.ask.lives",
              side(fate.black()),
              StudyQuery.name(fate.name(width), width, height));
      text = text.isEmpty() ? group : StudyTexts.join(text, group);
    }
    return text;
  }

  /** Plays what follows the move, or what follows the best one. */
  private void show(boolean best) {
    if (reason == null) return;
    say(best);
    after.chosen(!best);
    better.chosen(best);
    StudyBoard board = desk.drawing().clear();
    List<String> moves = best ? reason.better() : reason.line();
    int end = play(board, moves, reason.black());
    if (!best) {
      for (Region area : reason.areas()) {
        board.area(area.points(), StudyUi.RED, end + 80);
        board.tag(
            free(area, moves).middle(desk.game().boardWidth()),
            "\u2212" + Math.round(area.sum()),
            StudyUi.SURFACE,
            StudyUi.TEXT,
            end + 200);
      }
      for (WhyNot.Fate fate : reason.fates()) {
        board.triangles(fate.stones(), fate.black(), end + 80);
      }
    }
    board.play(desk.boardArea());
  }

  /** The part of an area without stones, where a number can stand; all of it when it is full. */
  private Region free(Region area, List<String> moves) {
    int width = desk.game().boardWidth();
    List<Integer> line = moves.stream().map(this::point).toList();
    List<Integer> free =
        area.points().stream()
            .filter(p -> !line.contains(p) && !desk.game().occupied(p % width, p / width))
            .toList();
    return free.isEmpty() ? area : new Region(free, area.sum());
  }

  private int play(StudyBoard board, List<String> moves, boolean black) {
    List<Integer> points = new ArrayList<>();
    for (String move : moves) points.add(point(move));
    board.line(points, black, 1, 160, BEAT);
    return 160 + BEAT * points.size();
  }

  private int point(String move) {
    return StudyQuery.point(move, desk.game().boardWidth(), desk.game().boardHeight());
  }

  // A question in words

  private void lookForModel() {
    if (models == null) return;
    talking.execute(
        () -> {
          AskModels.Talk found = null;
          try {
            found = models.connect().orElse(null);
          } catch (IOException | RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger(AskTool.class)
                .info("No language model for questions: {}", e.toString());
          }
          talk = found;
          SwingUtilities.invokeLater(this::showFoot);
        });
  }

  private void showFoot() {
    foot.clear();
    if (models == null) return;
    if (talk == null) {
      foot.put(connectAbout, 12);
      foot.put(connect, 10);
    } else {
      foot.put(field, 12);
      foot.put(send, 8);
    }
    StudyPanel.refresh(view);
  }

  private void connect() {
    if (models.setUp(view)) lookForModel();
  }

  void send() {
    String text = field.getText().trim();
    if (!text.isEmpty() && send(text)) field.setText("");
  }

  private boolean send(String text) {
    AskModels.Talk model = talk;
    if (model == null || node == null) return false;
    List<AskAi.Turn> before = List.copyOf(earlier);
    clear();
    earlier.addAll(before);
    desk.hideSuggestions(this, true);
    word.setText(text, StudyUi.TEXT);
    line.setText(StudyTexts.get("Study.ask.thinking"), StudyUi.MUTED);
    line.setVisible(true);
    StudyQuery position = desk.query(node);
    StudyEngine.Job own = new StudyEngine.Job();
    question = own;
    talking.execute(
        () -> {
          try {
            AskAi.Reply got =
                ai.ask(
                    model,
                    text,
                    language(StudyTexts.locale()),
                    position,
                    before,
                    own,
                    moves -> later(own, () -> trying(moves)));
            later(own, () -> said(text, got));
          } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
          } catch (IOException | RuntimeException e) {
            later(own, () -> notSaid(text, e));
          }
        });
    return true;
  }

  private void later(StudyEngine.Job own, Runnable then) {
    SwingUtilities.invokeLater(
        () -> {
          if (own == question && !own.isCancelled()) then.run();
        });
  }

  private void stopTalking() {
    question.cancel();
    AskModels.Talk now = talk;
    if (now != null) now.stop();
  }

  private void trying(List<String> moves) {
    if (moves.isEmpty()) return;
    line.setText(StudyTexts.get("Study.ask.trying", String.join(" ", moves)), StudyUi.MUTED);
    StudyBoard board = desk.drawing().clear();
    int at = 0;
    boolean black = desk.query(node).blackToMove();
    for (String move : moves) {
      if (point(move) >= 0) board.stone(point(move), black, null, at);
      black = !black;
      at += 160;
    }
    board.play(desk.boardArea());
  }

  private void said(String text, AskAi.Reply got) {
    reply = got;
    line.setVisible(false);
    desk.drawing().clear();
    JSONArray say = new JSONArray();
    for (AskAi.Said said : got.said()) {
      AskSentence sentence = new AskSentence(said.text(), () -> show(said));
      shown.add(sentence);
      sentences.put(sentence, 2);
      say.put(new JSONObject().put("text", said.text()).put("test", said.test()));
    }
    earlier.add(new AskAi.Turn("user", text));
    earlier.add(new AskAi.Turn("assistant", new JSONObject().put("say", say).toString()));
    while (earlier.size() > 2 * EARLIER) earlier.remove(0);
    show(got.said().get(0));
    StudyPanel.refresh(view);
  }

  private void notSaid(String text, Exception failure) {
    if (GameStudy.isCancelled(failure)) return;
    line.setVisible(false);
    desk.drawing().clear();
    desk.hideSuggestions(this, false);
    if (failure instanceof AskAi.NothingShown) {
      notice.show(StudyTexts.get("Study.ask.nothing"));
    } else notice.failed(failure, () -> send(text));
  }

  /** Plays the line a sentence is about. */
  private void show(AskAi.Said said) {
    for (int i = 0; i < shown.size(); i++) shown.get(i).setChosen(reply.said().get(i) == said);
    AskAi.Test test = reply.tests().get(said.test());
    List<String> moves = test.line();
    StudyBoard board = desk.drawing().clear();
    play(board, moves.subList(0, Math.min(10, moves.size())), test.blackFirst());
    board.play(desk.boardArea());
  }

  /** The language of the app in English, as the model is told. */
  static String language(Locale locale) {
    if (!locale.getLanguage().equals("zh")) {
      return locale.getLanguage().isEmpty() ? "English" : locale.getDisplayLanguage(Locale.ENGLISH);
    }
    return "CN".equals(locale.getCountry()) ? "Simplified Chinese" : "Traditional Chinese";
  }

  // For tests

  StudyButton betterButton() {
    return better;
  }

  String word() {
    return word.text();
  }

  String line() {
    return line.isVisible() ? line.text() : "";
  }

  List<AskSentence> sentences() {
    return shown;
  }

  StudyField field() {
    return field;
  }

  boolean canTalk() {
    return talk != null;
  }

  StudyNotice notice() {
    return notice;
  }
}
