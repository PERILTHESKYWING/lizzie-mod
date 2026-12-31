package featurecat.lizzie.gui;

import featurecat.lizzie.house.Houses;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.Line2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import javax.swing.Timer;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Everybody in the computer's library with their level, in place of the desktop's page of that
 * name: the computer finds and sorts them, the phone shows them as far as the player has scrolled.
 */
final class ProgressPlayersPage extends ProgressPage {
  /** What the page of a player asks for. */
  interface Desk {
    void gradePlayer(String id);

    void stop();

    void hang(String name);

    void takeDown(String id);

    void me(String name);

    void alsoIs(ProgressPeople.Person person);

    void wall();

    void houses();
  }

  /** Asks the computer; an answer or what went wrong. */
  interface Computer {
    void ask(JSONObject question, Consumer<JSONObject> then, Consumer<String> problem);
  }

  private static final String[] SORTS = {"games", "level", "name"};
  static final int PAINTING = 92;
  private static final int SCENE = 72;
  private static final int HEAD = 60;
  private static final int ROW = 70;
  private static final int SIDE = 16;
  private static final int CREST = 36;

  /** Somebody in the list; {@code level} is NaN while none of their games is graded. */
  private record Row(
      String id, String name, int games, double level, double margin, String rank, double[] way) {}

  private final Computer computer;
  private final ProgressField search;
  private final List<Row> rows = new ArrayList<>();
  private final Timer written = new Timer(350, e -> begin());
  private final Timer again = new Timer(2000, e -> load());
  private int count = -1;
  private int sort;
  private String me = "";
  private Houses houses = Houses.EMPTY;
  private String said = "";
  private boolean failed;

  /** Counts the questions: an answer to an older one is not listened to. */
  private int asked;

  ProgressPlayersPage(Host host, Computer computer) {
    super(host);
    this.computer = computer;
    search = new ProgressField(texts.get("people.search"), ProgressStyle.BODY, written::restart);
    add(search);
    written.setRepeats(false);
    again.setRepeats(false);
  }

  @Override
  boolean ready() {
    return true;
  }

  @Override
  void enter() {
    if (rows.isEmpty()) begin();
  }

  @Override
  void leave() {
    super.leave();
    written.stop();
    again.stop();
  }

  @Override
  public void doLayout() {
    search.setBounds(PAD, 15, getWidth() - 2 * PAD, 44);
  }

  void houses(Houses now) {
    houses = now;
    repaint();
  }

  /** The figures changed over there. */
  void renew() {
    if (isShowing()) begin();
    else rows.clear();
  }

  private void begin() {
    rows.clear();
    count = -1;
    load();
  }

  private void load() {
    int number = ++asked;
    failed = false;
    said = texts.get("loading");
    changed();
    JSONObject question =
        new JSONObject()
            .put("do", "players")
            .put("find", search.getText().trim())
            .put("sort", sort)
            .put("from", rows.size());
    computer.ask(
        question,
        answer -> {
          if (number == asked) heard(answer);
        },
        problem -> {
          if (number != asked) return;
          failed = true;
          said = problem;
          changed();
        });
  }

  private void heard(JSONObject answer) {
    JSONArray more = answer.optJSONArray("rows");
    if (more == null) {
      // the computer is still reading its library
      said = answer.optString("words");
      changed();
      if (isShowing()) again.restart();
      return;
    }
    said = "";
    me = answer.optString("me");
    count = answer.getInt("count");
    for (int i = 0; i < more.length(); i++) rows.add(row(more.getJSONArray(i)));
    changed();
  }

  private static Row row(JSONArray a) {
    if (a.length() < 7) {
      return new Row(a.getString(0), a.getString(1), a.getInt(2), Double.NaN, 0, "", null);
    }
    JSONArray way = a.getJSONArray(6);
    double[] levels = new double[way.length()];
    for (int i = 0; i < levels.length; i++) levels[i] = way.getDouble(i);
    return new Row(
        a.getString(0),
        a.getString(1),
        a.getInt(2),
        a.getDouble(3),
        a.getDouble(4),
        a.getString(5),
        levels);
  }

  // ---- how it looks

  @Override
  int heightFor(int width) {
    return measured(width);
  }

  @Override
  void paint(Graphics2D g, int width, int height) {
    lay(g, width);
  }

  @Override
  double lay(Graphics2D g, int width) {
    double w = width - 2.0 * PAD;
    ProgressStyle.cover(g, ProgressStyle.picture("valley"), 0, 0, width, SCENE + 2, 0.5, 0.15);
    List<String> orders = new ArrayList<>();
    for (String s : SORTS) orders.add(texts.get("people.sort." + s));
    spread(
        g,
        orders,
        sort,
        PAD,
        SCENE + 34,
        w,
        i -> {
          sort = i;
          begin();
        });
    double y = SCENE + 60;
    if (rows.isEmpty()) return words(g, y, w) + GAP;
    boolean more = rows.size() < count;
    double tall = HEAD + rows.size() * ROW + (more ? BUTTON + 24 : 6);
    ProgressStyle.card(g, PAD, y, w, tall, ProgressStyle.CARD);
    String all = texts.format("people.count", texts.count(count));
    ProgressStyle.text(
        g,
        count == 1 ? texts.get("people.one") : all,
        true,
        ProgressStyle.HEAD - 2,
        ProgressStyle.TEXT,
        PAD + SIDE,
        y + 38);
    double top = y + HEAD;
    Rectangle seen = g.getClipBounds();
    for (int i = 0; i < rows.size(); i++) {
      double at = top + i * ROW;
      if (seen == null || seen.intersects(PAD, at, w, ROW)) row(g, rows.get(i), i, at, w);
    }
    if (more) {
      String words = said.isEmpty() ? texts.get("people.more") : said;
      double bw = Math.min(w - 2 * SIDE, buttonWidth(g, words));
      double at = top + rows.size() * ROW + 8;
      button(g, words, PAD + (w - bw) / 2, at, false, said.isEmpty() || failed ? this::load : null);
    }
    return y + tall + GAP;
  }

  /** What there is instead of a list. */
  private double words(Graphics2D g, double y, double w) {
    String words = count == 0 ? texts.get("people.noMatch") : said;
    double in = w - 2 * SIDE;
    double end = 0;
    for (Graphics2D on : new Graphics2D[] {Graphics2D.blind(0, 0, 1, 1), g}) {
      if (on == g) ProgressStyle.card(g, PAD, y, w, end - y, ProgressStyle.CARD);
      end =
          ProgressStyle.lines(
              on, words, false, ProgressStyle.BODY, ProgressStyle.TEXT, PAD + SIDE, y + 36, in);
      if (failed) {
        button(on, "Try again", PAD + SIDE, end - 6, false, this::load);
        end += BUTTON + 14;
      }
    }
    return end;
  }

  private void row(Graphics2D g, Row r, int i, double y, double w) {
    double x = PAD + SIDE;
    double right = PAD + w - SIDE;
    boolean mine = r.id.equals(me);
    Houses.Member member = houses.member(r.id);
    if (mine) {
      g.setColor(ProgressStyle.RAISED);
      g.fill(new RoundRectangle2D.Double(PAD + 6, y + 2, w - 12, ROW - 4, 20, 20));
    } else if (i > 0) {
      g.setColor(ProgressStyle.TRACK);
      g.setStroke(new BasicStroke(1.2f));
      g.draw(new Line2D.Double(x, y, right, y));
    }
    int body = ProgressStyle.BODY;
    double level = 0;
    if (Double.isNaN(r.level)) {
      String none = texts.get("people.ungraded");
      ProgressStyle.right(g, none, false, body, ProgressStyle.MUTED, right, y + 41);
      level = ProgressStyle.width(g, none, false, body);
    } else {
      String words = texts.level(r.level);
      ProgressStyle.right(g, words, true, 20, ProgressStyle.TEXT, right, y + 30);
      String doubt = "\u00B1 " + ProgressTexts.one(r.margin);
      ProgressStyle.right(g, doubt, false, body, ProgressStyle.MUTED, right, y + 55);
      level = ProgressStyle.width(g, words, true, 20);
    }
    double end = right - Math.max(72, level) - 16;
    if (r.way != null && r.way.length >= PhonePlayerPage.FEW) {
      Color c = mine ? ProgressStyle.UP : ProgressStyle.BLUE;
      ProgressGraphsPage.spark(g, r.way, end - 58, y + 18, 54, ROW - 36, 1.2, c);
      end -= 72;
    }
    if (member != null) {
      HouseCrest.beside(g, houses, member, x, y + (ROW - CREST * HouseCrest.TALL) / 2, CREST);
      x += CREST + 10;
    }
    Color name = mine ? ProgressStyle.UP : ProgressStyle.TEXT;
    ProgressStyle.fitted(g, r.name, true, 20, name, x, y + 30, end - x);
    String under = r.rank.isEmpty() ? texts.games(r.games) : texts.games(r.games) + ", " + r.rank;
    ProgressStyle.fitted(g, under, false, body, ProgressStyle.MUTED, x, y + 55, end - x);
    zone(PAD, y, w, ROW, () -> host.player(r.id));
  }

  /** For the tests of the page: how many are shown of how many. */
  String state() {
    return String.format(Locale.US, "%d/%d", rows.size(), count);
  }
}
