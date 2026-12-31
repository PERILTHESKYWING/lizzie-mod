package featurecat.lizzie.gui;

import featurecat.lizzie.house.House;
import featurecat.lizzie.house.HouseSorter;
import featurecat.lizzie.house.Houses;
import featurecat.lizzie.house.Sorting;
import java.awt.Graphics2D;
import java.awt.Point;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The four houses: which one the player belongs to by the way they play, where everybody of the
 * library stands among them, and which houses the player was in before.
 */
class ProgressHousesPage extends ProgressPage {
  /** What the page has done. */
  interface Desk {
    /** The player goes to a house. */
    void join(House house);

    /** The player has seen which house is theirs, so that it may be said elsewhere, too. */
    void found();

    /** Whether there is a page about somebody. */
    default boolean knows(String id) {
      return true;
    }
  }

  /** Under this width the map and the houses lie below one another. */
  static final int SLIM = 720;

  /** From this width on what brings the player to their house stands beside it, not below. */
  private static final int BROAD = 850;

  private static final int GAP = 18;
  private static final int TOP = 216;

  /** With the button to change the house, and with the two scales below. */
  private static final int TOP_CHOICE = 32;

  private static final int TOP_SCALES = 92;
  private static final int TOP_SLIM = 340;
  private static final int TOP_SLIM_CHOICE = 108;
  private static final int SCALE = 276;
  private static final int ROWS_BETWEEN = 12;
  private static final int SLIM_ROW = 96;
  private static final int BEFORE = 176;
  private static final int CREST = 132;

  /** A crest of the row of older ones, and how far apart they stand. */
  private static final int OLD = 52;

  private static final int APART = 96;

  /** The part of the first visit in which game after game is laid on the scales. */
  private static final double WEIGHING = 0.74;

  private final Desk desk;
  private Houses houses;
  private HouseMap map;

  /** The house whose people stand out on the map, or null for all. */
  private House chosen;

  /** The first visit: the player sees how the house is found. */
  private boolean sorting;

  /** And has seen it. */
  private boolean told;

  /** The house the player just left for another one. */
  private House left;

  /** Where the player stood the last time they looked. */
  private Sorting.Stand before;

  ProgressHousesPage(Host host, Desk desk) {
    super(host);
    this.desk = desk;
  }

  @Override
  boolean ready() {
    return houses != null;
  }

  void houses(Houses now) {
    Houses.Member was = houses == null ? null : me();
    houses = now;
    map = new HouseMap(texts, now);
    revalidate();
    repaint();
    if (me() == null || !isShowing()) return;
    if (was == null || !was.id().equals(me().id())) {
      enter();
    } else if (was.house() != me().house()) {
      moves(was.house());
    }
  }

  /** The crest turns from the house the player was in to the one they are in now. */
  private void moves(House from) {
    sorting = false;
    before = null;
    left = from;
    host.seen().put("house.home", me().house().ordinal());
    play(700);
  }

  private Houses.Member me() {
    return houses.member(houses.me());
  }

  @Override
  void enter() {
    left = null;
    if (!ready() || me() == null) return;
    Sorting now = me().sorting();
    boolean known = isFound();
    double reach = host.seen().number("house.reach", now.reach());
    double height = host.seen().number("house.height", now.height());
    int home = (int) host.seen().number("house.home", me().house().ordinal());
    sorting = !known && !now.walk().isEmpty();
    told = false;
    before = known ? new Sorting.Stand(reach, height, 0) : null;
    host.seen().put("house.reach", now.reach());
    host.seen().put("house.height", now.height());
    host.seen().put("house.home", me().house().ordinal());
    host.seen().put("house.of", me().id().hashCode());
    if (sorting) play(3600);
    else if (known && home != me().house().ordinal()) moves(House.values()[home]);
    else if (before != null
        && Math.hypot(now.reach() - before.reach(), now.height() - before.height()) > 0.02) {
      play(900);
    } else {
      before = null;
    }
  }

  @Override
  void leave() {
    super.leave();
    boolean missed = sorting && !told;
    sorting = false;
    before = null;
    left = null;
    if (missed) desk.found();
  }

  @Override
  void moving(double t) {
    if (!sorting || told || t < WEIGHING) return;
    told = true;
    desk.found();
  }

  // ---- where things are

  private static boolean slim(int width) {
    return width < SLIM;
  }

  private double pad(int width) {
    return slim(width) ? 14 : ProgressStyle.PAD;
  }

  private double mapSize(int width) {
    double wide = width - 2 * pad(width);
    return slim(width) ? wide : Math.min(520, Math.round((wide - GAP) * 0.56));
  }

  private double top(int width) {
    boolean choice = other() != null;
    if (me() == null) return slim(width) ? TOP + 84 : TOP;
    if (slim(width)) return TOP_SLIM + (choice ? TOP_SLIM_CHOICE : 0);
    return TOP + (choice ? TOP_CHOICE : 0) + (width < BROAD ? TOP_SCALES : 0);
  }

  /** Another house the player may choose, or null. */
  private House other() {
    return me() == null ? null : me().other();
  }

  private boolean moved() {
    return me() != null && !me().sorting().way().isEmpty();
  }

  @Override
  int heightFor(int width) {
    double pad = pad(width);
    double h = pad + top(width) + GAP + mapSize(width) + GAP;
    if (slim(width)) h += 4 * (SLIM_ROW + ROWS_BETWEEN) + 6;
    if (moved()) h += BEFORE + GAP;
    return (int) Math.ceil(h + 8);
  }

  @Override
  void paint(Graphics2D g, int width, int height) {
    double x = pad(width);
    double wide = width - 2 * x;
    double y = x;
    mine(g, x, y, wide, top(width), slim(width));
    y += top(width) + GAP;
    double size = mapSize(width);
    map.paint(g, x, y, size, chosen, pointed(x, y, size), stand(), moved() && !weighing());
    Houses.Member at = map.at(mouse);
    if (at != null && desk.knows(at.id())) {
      zone(mouse.x - 12, mouse.y - 12, 24, 24, () -> host.player(at.id()));
    }
    double left = slim(width) ? x : x + size + GAP;
    double right = slim(width) ? wide : wide - size - GAP;
    double row = slim(width) ? SLIM_ROW : (size - 3 * ROWS_BETWEEN) / 4;
    double at0 = slim(width) ? y + size + GAP : y;
    for (House house : House.values()) {
      row(g, house, left, at0 + house.ordinal() * (row + ROWS_BETWEEN), right, row);
    }
    y = slim(width) ? at0 + 4 * (row + ROWS_BETWEEN) + 6 : y + size + GAP;
    if (moved()) before(g, x, y, wide);
  }

  /** The player's house once they have seen how it was found, or null. */
  House known() {
    return houses == null || me() == null || !isFound() || weighing() ? null : me().house();
  }

  /** Whether the player saw before which house is theirs, and not somebody else at this place. */
  private boolean isFound() {
    return host.seen().number("house.of", Double.NaN) == me().id().hashCode();
  }

  /** Whether the player's house is still being found, so that nothing on the page says it yet. */
  private boolean weighing() {
    return me() != null && sorting && moved < WEIGHING;
  }

  private Point pointed(double x, double y, double size) {
    return over(x, y, size, size) ? mouse : null;
  }

  /** Where the player's stone is at this moment. */
  private Sorting.Stand stand() {
    if (me() == null) return null;
    Sorting now = me().sorting();
    Sorting.Stand there = new Sorting.Stand(now.reach(), now.height(), now.games());
    if (moved >= 1) return there;
    if (before != null) return between(before, there, StudyMotion.settle(moved));
    if (!sorting) return there;
    List<Sorting.Stand> walk = now.walk();
    double step = StudyMotion.part(moved, 0, WEIGHING) * (walk.size() - 1);
    int i = Math.min(walk.size() - 2, (int) step);
    return i < 0 ? there : between(walk.get(i), walk.get(i + 1), step - i);
  }

  private static Sorting.Stand between(Sorting.Stand a, Sorting.Stand b, double t) {
    return new Sorting.Stand(
        a.reach() + t * (b.reach() - a.reach()),
        a.height() + t * (b.height() - a.height()),
        Math.round(a.at() + t * (b.at() - a.at())));
  }

  // ---- the player's house

  private void mine(Graphics2D g, double x, double y, double w, double h, boolean slim) {
    ProgressStyle.card(g, x, y, w, h, ProgressStyle.CARD);
    Houses.Member me = me();
    boolean broad = w + 2 * ProgressStyle.PAD >= BROAD;
    double crest = slim ? 96 : CREST;
    double cx = x + (slim ? 18 : 34);
    double tall = me == null || slim || broad ? h : h - TOP_SCALES;
    double cy = y + (slim ? 20 : (tall - crest * HouseCrest.TALL) / 2);
    crest(g, cx, cy, crest);
    double tx = cx + crest + (slim ? 18 : 34);
    double end = x + w - 24;
    if (me == null) {
      double at = slim ? y + 58 : y + 88;
      ProgressStyle.fitted(
          g, texts.get("houses.none"), true, slim ? 26 : 34, ProgressStyle.TEXT, tx, at, end - tx);
      double from = slim ? x + 20 : tx;
      double under = slim ? cy + crest * HouseCrest.TALL + 40 : at + 38;
      ProgressStyle.lines(
          g, why(), false, ProgressStyle.BODY, ProgressStyle.TEXT, from, under, end - from);
      return;
    }
    Sorting.Stand stand = stand();
    boolean told = !weighing();
    double from = slim ? x + 20 : x + 34;
    double under;
    if (broad && !slim) {
      double left = x + w - 34 - SCALE;
      double top = y + (h - 162) / 2;
      double next = HouseScale.REACH.paint(g, texts, stand, told, left, top, SCALE);
      HouseScale.HEIGHT.paint(g, texts, stand, told, left, Math.max(next + 14, top + 86), SCALE);
      end = left - 24;
      under = 0;
    } else if (slim) {
      double top = cy + crest * HouseCrest.TALL + 18;
      double next = HouseScale.REACH.paint(g, texts, stand, told, from, top, end - from);
      under =
          HouseScale.HEIGHT.paint(
              g, texts, stand, told, from, Math.max(next + 14, top + 88), end - from);
    } else {
      double each = (w - 68 - 34) / 2;
      HouseScale.REACH.paint(g, texts, stand, told, from, y + tall - 6, each);
      HouseScale.HEIGHT.paint(g, texts, stand, told, from + each + 34, y + tall - 6, each);
      under = 0;
    }
    double middle = cy + crest * HouseCrest.TALL / 2;
    if (!told) {
      String finding = texts.get("houses.finding");
      String games = texts.counted("houses.games", stand.at());
      ProgressStyle.lines(
          g, finding, true, slim ? 22 : 30, ProgressStyle.TEXT, tx, middle - 8, end - tx);
      ProgressStyle.fitted(
          g, games, false, slim ? 20 : 22, ProgressStyle.TEXT, tx, middle + 30, end - tx);
      return;
    }
    House other = other();
    String key = HouseCrest.key(me.house());
    double at = other == null || slim ? middle - 8 : cy + 34;
    ProgressStyle.fitted(
        g, texts.get(key), true, slim ? 26 : 38, ProgressStyle.TEXT, tx, at, end - tx);
    double line =
        ProgressStyle.lines(
            g,
            texts.get(key + ".words"),
            false,
            slim ? 20 : 22,
            HouseCrest.colour(me.house()),
            tx,
            at + (slim ? 32 : 36),
            end - tx);
    if (other == null) return;
    String name = texts.get(HouseCrest.key(other));
    double start = slim ? from : tx;
    double next =
        ProgressStyle.lines(
            g,
            texts.format("houses.near", name),
            false,
            ProgressStyle.BODY,
            ProgressStyle.TEXT,
            start,
            slim ? under + 34 : line + 2,
            end - start);
    String words = texts.format("houses.join", name);
    button(g, words, start, next - 8, false, ProgressStyle.RAISED, () -> desk.join(other));
  }

  /** The player's crest; when they see it first it turns around once, and there it is. */
  private void crest(Graphics2D g, double x, double y, double w) {
    if (me() == null || weighing()) {
      HouseCrest.blank(g, x, y, w, 1);
      return;
    }
    double turn = sorting ? StudyMotion.part(moved, WEIGHING, 1) : left == null ? 1 : moved;
    double shown = Math.abs(Math.cos(Math.PI * Math.min(1, turn)));
    House front = turn < 0.5 ? (sorting ? null : left) : me().house();
    HouseCrest.paint(g, front, x, y, w, shown);
  }

  /** Why the player has no house yet. */
  private String why() {
    if (houses.me().isEmpty()) return texts.get("houses.nobody");
    if (houses.games() >= HouseSorter.FEWEST) return texts.get("houses.ungraded");
    return texts.format("houses.few", HouseSorter.FEWEST, houses.games());
  }

  // ---- the four of them

  private void row(Graphics2D g, House house, double x, double y, double w, double h) {
    boolean warm = house == chosen || over(x, y, w, h);
    // the player is not in it before the page says so
    boolean own = me() != null && !weighing() && me().house() == house;
    ProgressStyle.card(g, x, y, w, h, warm || own ? ProgressStyle.RAISED : ProgressStyle.CARD);
    double crest = Math.min(64, (h - 28) / HouseCrest.TALL);
    HouseCrest.paint(g, house, x + 18, y + (h - crest * HouseCrest.TALL) / 2, crest);
    List<Houses.Member> people =
        houses.of(house).stream().filter(m -> !m.id().equals(houses.me())).toList();
    double left = x + 18 + crest + 18;
    double right = x + w - 22;
    String count = texts.count(people.size() + (own ? 1 : 0));
    double cw = ProgressStyle.width(g, count, true, ProgressStyle.HEAD);
    ProgressStyle.right(
        g, count, true, ProgressStyle.HEAD, ProgressStyle.TEXT, right, y + h / 2 - 4);
    ProgressStyle.fitted(
        g,
        texts.get(HouseCrest.key(house) + ".short"),
        true,
        ProgressStyle.HEAD,
        HouseCrest.colour(house),
        left,
        y + h / 2 - 4,
        right - cw - 12 - left);
    String names =
        Stream.concat(
                own ? Stream.of(texts.get("you")) : Stream.empty(),
                people.stream().limit(12).map(Houses.Member::name))
            .collect(Collectors.joining(", "));
    ProgressStyle.fitted(
        g,
        names,
        false,
        ProgressStyle.BODY,
        ProgressStyle.TEXT,
        left,
        y + h / 2 + 24,
        right - left);
    zone(x, y, w, h, () -> choose(house));
  }

  private void choose(House house) {
    chosen = chosen == house ? null : house;
    repaint();
  }

  // ---- and the ones before

  private void before(Graphics2D g, double x, double y, double w) {
    ProgressStyle.card(g, x, y, w, BEFORE, ProgressStyle.CARD);
    ProgressStyle.fitted(
        g,
        texts.get("houses.before"),
        true,
        ProgressStyle.HEAD,
        ProgressStyle.TEXT,
        x + 24,
        y + 40,
        w - 48);
    List<Sorting.Stand> way = me().sorting().way();
    int room = Math.max(1, (int) ((w - 24) / APART) - 1);
    List<Sorting.Stand> shown = way.subList(Math.max(0, way.size() - room), way.size());
    double at = x + APART / 2.0 + 6;
    for (Sorting.Stand s : shown) {
      old(g, s.house(), texts.yearAndMonth(LocalDate.ofEpochDay(s.at())), at, y + 62, false);
      at += APART;
    }
    old(g, weighing() ? null : me().house(), texts.get("houses.now"), at, y + 62, true);
  }

  private static void old(
      Graphics2D g, House house, String when, double cx, double y, boolean now) {
    if (house == null) HouseCrest.blank(g, cx - OLD / 2.0, y, OLD, 1);
    else HouseCrest.paint(g, house, cx - OLD / 2.0, y, OLD);
    ProgressStyle.centred(
        g, when, now, ProgressStyle.SMALL, ProgressStyle.TEXT, cx, y + OLD * HouseCrest.TALL + 26);
  }

  // ---- the mouse

  @Override
  void click(Point p, int count) {
    Houses.Member at = map == null ? null : map.at(p);
    if (at != null && desk.knows(at.id())) host.player(at.id());
    else super.click(p, count);
  }

  // ---- for tests

  HouseMap map() {
    return map;
  }

  House chosen() {
    return chosen;
  }
}
