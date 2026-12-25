package featurecat.lizzie.gui;

import featurecat.lizzie.progress.MyGame;
import featurecat.lizzie.progress.Progress;
import featurecat.lizzie.progress.WatchedFolders;
import featurecat.lizzie.rating.GameRater;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Where games come in: dropped, picked, copied or by themselves, with every game of the player
 * below, and what is not known of one asked right there.
 */
final class ProgressGamesPage extends ProgressPage {
  /** What the page has done. */
  interface Desk {
    void choose();

    void paste();

    void board();

    void undo();

    void date(ProgressGames.Row game);

    /** Which side of a game that names nobody was the player's. */
    void side(int game, boolean black);

    /** One of the names is the player's. */
    void alsoMe(String name);

    void settle(int question);

    void addFox();

    void addFolder();

    void removeFolder(Path folder);

    void opponents(boolean on);

    void opponentsDepth(int depth);
  }

  static final int ROW = 46;
  private static final int PAINTING = ProgressPlayersPage.PAINTING;
  private static final int GAP = 18;
  private static final int DROP = 188;
  private static final int LINE = 44;
  private static final int LIST_HEAD = 62;

  /** Under this width what stands side by side goes one below the other. */
  private static final int NARROW = 780;

  private static final String[] DEPTHS = {"quick", "fast", "normal", "precise"};

  /** Which of the games the list holds. */
  enum Shown {
    ALL,
    /** Those that came in last. */
    NEW,
    UNDATED
  }

  private final Desk desk;
  private ProgressGames games;
  private List<ProgressGames.Row> listed = List.of();
  private Shown shown = Shown.ALL;
  private Map<Integer, MyGame> played = Map.of();
  private OpponentScout.State opponents;

  /** Games that came while the page was not in view: their stones fall when it is. */
  private int falling;

  private Set<Integer> seen = Set.of();

  /** Whether the list has turned to the games that came last. */
  private boolean turned;

  private boolean inView;

  ProgressGamesPage(Host host, Desk desk) {
    super(host);
    this.desk = desk;
  }

  @Override
  boolean ready() {
    return games != null;
  }

  @Override
  void show(Progress progress) {
    Map<Integer, MyGame> now = new HashMap<>();
    for (MyGame g : progress.games()) now.put(g.id(), g);
    played = now;
    super.show(progress);
  }

  void games(ProgressGames now) {
    games = now;
    ProgressGames.Arrival a = now.arrival();
    Set<Integer> ids = a == null ? Set.of() : a.ids();
    if (!ids.equals(seen)) {
      turned = false;
      falling = ids.size();
      if (falling > 0 && inView) fall();
    }
    seen = ids;
    // what the player has just brought is there to be checked, wherever its dates put it
    if (!turned && a != null && a.undo() && count(Shown.NEW) > 0) {
      turned = true;
      shown = Shown.NEW;
    }
    if (count(shown) == 0) shown = Shown.ALL;
    fill();
    revalidate();
    repaint();
  }

  void opponents(OpponentScout.State now) {
    boolean taller = opponents == null || opponents.on() != now.on();
    opponents = now;
    if (taller) revalidate();
    repaint();
  }

  private void fill() {
    listed = games.rows().stream().filter(r -> holds(shown, r)).toList();
  }

  private boolean holds(Shown which, ProgressGames.Row r) {
    return which == Shown.ALL || (which == Shown.NEW ? seen.contains(r.id()) : r.day() == null);
  }

  private int count(Shown which) {
    return (int) games.rows().stream().filter(r -> holds(which, r)).count();
  }

  @Override
  void enter() {
    inView = true;
    if (falling > 0) fall();
  }

  @Override
  void leave() {
    super.leave();
    inView = false;
  }

  /** The stones of the games that came fall, and the last one is heard. */
  private void fall() {
    int stones = falling;
    falling = 0;
    motion.play(
        ProgressCorner.millis(stones),
        t -> {
          moved = t;
          repaint();
        },
        host::knock);
  }

  // ---- for tests

  List<ProgressGames.Row> listed() {
    return listed;
  }

  Shown shown() {
    return shown;
  }

  void show(Shown which) {
    shown = which;
    fill();
    revalidate();
    repaint();
  }

  // ---- the page

  private static boolean narrow(double wide) {
    return wide < NARROW;
  }

  private double dropHeight() {
    return DROP + (games.arrival() == null ? 0 : 56) + (asks() ? 56 : 0);
  }

  /** Whether what came in left a question. */
  private boolean asks() {
    ProgressGames.Arrival a = games.arrival();
    return a != null && (!a.names().isEmpty() || a.nameless() != null);
  }

  private double selfHeight() {
    int lines = games.accounts().size() + games.folders().size();
    return 70 + Math.max(1, lines) * LINE + 66;
  }

  private double opponentsHeight() {
    return opponents != null && opponents.on() ? 236 : 136;
  }

  private double sourcesHeight(double wide) {
    return narrow(wide)
        ? selfHeight() + GAP + opponentsHeight()
        : Math.max(selfHeight(), opponentsHeight());
  }

  @Override
  int heightFor(int width) {
    double wide = width - 2.0 * ProgressStyle.PAD;
    double top = PAINTING + GAP + dropHeight() + GAP + sourcesHeight(wide) + GAP + LIST_HEAD;
    return (int) (top + Math.max(1, listed.size()) * ROW + 12 + GAP);
  }

  @Override
  void paint(Graphics2D g, int width, int height) {
    double pad = ProgressStyle.PAD;
    double wide = width - 2 * pad;
    ProgressStyle.cover(g, ProgressStyle.picture("valley"), 0, 0, width, PAINTING, 0.5, 0.3);
    ProgressStyle.fitted(g, texts.get("page.games"), true, 34, ProgressStyle.TEXT, pad, 58, wide);
    double y = PAINTING + GAP;
    drop(g, pad, y, wide);
    y += dropHeight() + GAP;
    double tall = sourcesHeight(wide);
    if (narrow(wide)) {
      self(g, pad, y, wide, selfHeight());
      opponents(g, pad, y + selfHeight() + GAP, wide, opponentsHeight());
    } else {
      double half = (wide - GAP) / 2;
      self(g, pad, y, half, tall);
      opponents(g, pad + half + GAP, y, half, tall);
    }
    table(g, pad, y + tall + GAP, wide);
  }

  // ---- adding

  private void drop(Graphics2D g, double x, double y, double w) {
    ProgressStyle.card(g, x, y, w, dropHeight(), ProgressStyle.CARD);
    double side = DROP - 40;
    double left = x + 24;
    double room = w - 48 - side - 30;
    ProgressGames.Arrival a = games.arrival();
    int stones = a == null ? 0 : a.ids().size();
    ProgressCorner.paint(g, x + w - 24 - side, y + 20, side, stones, falling > 0 ? 0 : moved);
    ProgressStyle.fitted(
        g,
        texts.get("games.drop"),
        true,
        ProgressStyle.HEAD,
        ProgressStyle.TEXT,
        left,
        y + 48,
        room);
    ProgressStyle.lines(
        g,
        texts.get("games.dropAbout"),
        false,
        ProgressStyle.BODY,
        ProgressStyle.MUTED,
        left,
        y + 80,
        room);
    double at = left;
    double end = left + room;
    at = press(g, "games.choose", at, y + 126, end, true, desk::choose);
    at = press(g, "games.paste", at, y + 126, end, false, desk::paste);
    press(g, "games.board", at, y + 126, end, false, desk::board);
    if (a != null) arrival(g, a, x, y + DROP, w);
  }

  /** A button, if there is room for it; returns where the next one begins. */
  private double press(
      Graphics2D g, String key, double x, double y, double end, boolean main, Runnable press) {
    String words = texts.get(key);
    double w = buttonWidth(g, words);
    if (x + w > end) return x;
    button(g, words, x, y, main, press);
    return x + w + 12;
  }

  /** What came in last, and the question it left. */
  private void arrival(Graphics2D g, ProgressGames.Arrival a, double x, double y, double w) {
    g.setColor(ProgressStyle.TRACK);
    g.setStroke(new BasicStroke(1.4f));
    g.draw(new Line2D.Double(x + 24, y + 2, x + w - 24, y + 2));
    double left = x + 24;
    double undo = 0;
    if (a.undo() && !a.ids().isEmpty()) {
      undo = link(g, texts.get("games.undo"), x + w - 24, y + 37, desk::undo) + 20;
    }
    ProgressStyle.fitted(
        g, said(a), true, ProgressStyle.BODY, ProgressStyle.TEXT, left, y + 37, w - 48 - undo);
    if (!asks()) return;
    double line = y + 56;
    if (!a.names().isEmpty()) {
      double at = left + words(g, texts.get("games.who"), left, line + 27, w * 0.34) + 14;
      double skip = chipWidth(g, texts.get("games.none")) + 10;
      for (String name : a.names()) {
        double cw = Math.min(240, chipWidth(g, name));
        if (at + cw + skip > x + w - 24) break;
        chip(g, name, at, line, cw, true, () -> desk.alsoMe(name));
        at += cw + 10;
      }
      chip(g, texts.get("games.none"), at, line, skip - 10, false, () -> desk.settle(0));
      return;
    }
    ProgressGames.Nameless n = a.nameless();
    String black = texts.get("games.black");
    String white = texts.get("games.white");
    String skip = texts.get("games.skip");
    double chips = chipWidth(g, black) + chipWidth(g, white) + chipWidth(g, skip) + 48 + 34;
    String asked = texts.format("games.side", from(n.source()));
    double at = left + words(g, asked, left, line + 27, w - 48 - chips) + 14;
    at = side(g, black, true, at, line, n.id());
    at = side(g, white, false, at, line, n.id());
    chip(g, skip, at, line, chipWidth(g, skip), false, () -> desk.settle(n.id()));
  }

  private double words(Graphics2D g, String words, double x, double y, double room) {
    return ProgressStyle.fitted(
        g, words, false, ProgressStyle.BODY, ProgressStyle.TEXT, x, y, room);
  }

  /** "12 games added, 3 were here already, 1 could not be read". */
  private String said(ProgressGames.Arrival a) {
    List<String> parts = new ArrayList<>();
    if (!a.undo()) return a.added() == 1 ? texts.get("newGame") : newGames(a.added());
    if (a.added() > 0) parts.add(counted("games.added", a.added()));
    else if (a.there() == 0) parts.add(texts.get("people.noKifus"));
    if (a.there() > 0) parts.add(counted("games.there", a.there()));
    if (a.failed() > 0) parts.add(counted("games.unread", a.failed()));
    return texts.list(parts);
  }

  private String newGames(int count) {
    return texts.format("newGames", texts.count(count));
  }

  private String counted(String key, int count) {
    return count == 1 ? texts.get(key + "One") : texts.format(key, texts.count(count));
  }

  private static final int CHIP = 40;

  private static double chipWidth(Graphics2D g, String words) {
    return ProgressStyle.width(g, words, true, ProgressStyle.BODY) + 34;
  }

  private void chip(
      Graphics2D g, String words, double x, double y, double w, boolean filled, Runnable press) {
    boolean over = over(x, y, w, CHIP);
    if (filled || over) {
      g.setColor(over ? ProgressStyle.RAISED : ProgressStyle.TRACK);
      g.fill(new RoundRectangle2D.Double(x, y, w, CHIP, 14, 14));
    }
    ProgressStyle.fitted(
        g,
        words,
        true,
        ProgressStyle.BODY,
        filled ? ProgressStyle.TEXT : ProgressStyle.MUTED,
        x + 17,
        y + CHIP / 2.0 + 6.5,
        w - 28);
    zone(x, y, w, CHIP, press);
  }

  /** The stone the player had, with its name. */
  private double side(Graphics2D g, String words, boolean black, double x, double y, int game) {
    double w = chipWidth(g, words) + 24;
    chip(g, "", x, y, w, true, () -> desk.side(game, black));
    ProgressStyle.stone(g, x + 24, y + CHIP / 2.0, 10, black);
    ProgressStyle.text(
        g, words, true, ProgressStyle.BODY, ProgressStyle.TEXT, x + 41, y + CHIP / 2.0 + 6.5);
    return x + w + 10;
  }

  /** Words that do something, ending at {@code right}; returns their width. */
  private double link(Graphics2D g, String words, double right, double y, Runnable press) {
    double w = ProgressStyle.width(g, words, true, ProgressStyle.BODY);
    boolean over = over(right - w - 8, y - 26, w + 16, 40);
    ProgressStyle.text(
        g,
        words,
        true,
        ProgressStyle.BODY,
        over ? ProgressStyle.JADE : ProgressStyle.UP,
        right - w,
        y);
    zone(right - w - 8, y - 26, w + 16, 40, press);
    return w;
  }

  /** What a record came from, as the player knows it. */
  private String from(String source) {
    if (source.startsWith(ProgressShelf.FOX)) return "Fox";
    return source.substring(source.lastIndexOf('/') + 1);
  }

  // ---- by themselves

  private void self(Graphics2D g, double x, double y, double w, double h) {
    ProgressStyle.card(g, x, y, w, h, ProgressStyle.CARD);
    double left = x + 24;
    ProgressStyle.fitted(
        g,
        texts.get("games.self"),
        true,
        ProgressStyle.HEAD - 2,
        ProgressStyle.TEXT,
        left,
        y + 42,
        w - 48);
    double at = y + 66;
    if (games.accounts().isEmpty() && games.folders().isEmpty()) {
      ProgressStyle.lines(
          g,
          texts.get("games.selfNone"),
          false,
          ProgressStyle.BODY,
          ProgressStyle.MUTED,
          left,
          at + 16,
          w - 48);
    }
    for (String account : games.accounts()) {
      ProgressArt.fox(g, left + 11, at + LINE / 2.0, 12);
      double room = w - 48 - 36 - 60;
      ProgressStyle.fitted(
          g,
          account,
          true,
          ProgressStyle.BODY,
          ProgressStyle.TEXT,
          left + 34,
          at + LINE / 2.0 + 6.5,
          room);
      ProgressStyle.right(
          g,
          "Fox",
          false,
          ProgressStyle.BODY,
          ProgressStyle.MUTED,
          x + w - 24,
          at + LINE / 2.0 + 6.5);
      at += LINE;
    }
    for (WatchedFolders.Folder f : games.folders()) {
      folder(g, f, left, at, w - 48);
      at += LINE;
    }
    double foot = y + h - 62;
    double next = press(g, "games.addFox", left, foot, x + w - 16, false, desk::addFox);
    press(g, "games.addFolder", next, foot, x + w - 16, false, desk::addFolder);
  }

  private void folder(Graphics2D g, WatchedFolders.Folder f, double x, double y, double w) {
    double cy = y + LINE / 2.0;
    g.setColor(ProgressStyle.GOLD);
    g.fill(new RoundRectangle2D.Double(x + 1, cy - 9, 9, 6, 3, 3));
    g.fill(new RoundRectangle2D.Double(x + 1, cy - 6, 20, 14, 4, 4));
    boolean there = f.there();
    String note = there ? "" : texts.get("games.folderGone");
    double nw = ProgressStyle.width(g, note, false, ProgressStyle.BODY);
    ProgressStyle.fitted(
        g,
        f.name(),
        true,
        ProgressStyle.BODY,
        there ? ProgressStyle.TEXT : ProgressStyle.MUTED,
        x + 34,
        cy + 6.5,
        w - 34 - 44 - nw);
    ProgressStyle.right(
        g, note, false, ProgressStyle.BODY, ProgressStyle.HONEY, x + w - 40, cy + 6.5);
    double bx = x + w - 28;
    boolean over = over(bx - 6, cy - 17, 34, 34);
    g.setColor(over ? ProgressStyle.DOWN : ProgressStyle.MUTED);
    g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    Path2D.Double cross = new Path2D.Double();
    cross.moveTo(bx + 6, cy - 5);
    cross.lineTo(bx + 16, cy + 5);
    cross.moveTo(bx + 16, cy - 5);
    cross.lineTo(bx + 6, cy + 5);
    g.draw(cross);
    zone(new Rectangle((int) x, (int) y, (int) w - 40, LINE), null, f.path().toString());
    zone(
        new Rectangle((int) bx - 6, (int) cy - 17, 34, 34),
        () -> desk.removeFolder(f.path()),
        texts.get("games.unwatch"));
  }

  private void opponents(Graphics2D g, double x, double y, double w, double h) {
    ProgressStyle.card(g, x, y, w, h, ProgressStyle.CARD);
    double left = x + 24;
    boolean on = opponents != null && opponents.on();
    toggle(g, x + w - 24 - 52, y + 21, on);
    zone(x + w - 24 - 58, y + 14, 64, 42, () -> desk.opponents(!on));
    ProgressStyle.fitted(
        g,
        texts.get("games.opponents"),
        true,
        ProgressStyle.HEAD - 2,
        ProgressStyle.TEXT,
        left,
        y + 42,
        w - 48 - 70);
    ProgressStyle.lines(
        g,
        texts.get("games.opponentsAbout"),
        false,
        ProgressStyle.BODY,
        ProgressStyle.MUTED,
        left,
        y + 78,
        w - 48);
    if (!on) return;
    double bar = y + 134;
    if (opponents.all() > 0) {
      String known = texts.count(opponents.known()) + " / " + texts.count(opponents.all());
      double kw = ProgressStyle.width(g, known, true, ProgressStyle.BODY);
      ProgressStyle.right(
          g, known, true, ProgressStyle.BODY, ProgressStyle.TEXT, x + w - 24, bar + 10);
      ProgressArt.bar(
          g,
          left,
          bar,
          w - 48 - kw - 16,
          8,
          opponents.known() / (double) opponents.all(),
          ProgressStyle.JADE);
    }
    ProgressStyle.fitted(
        g, doing(), false, ProgressStyle.BODY, ProgressStyle.TEXT, left, bar + 34, w - 48);
    List<String> depths = Arrays.stream(DEPTHS).map(d -> texts.get("people.depth." + d)).toList();
    double tw = tabsWidth(g, depths);
    tabs(g, depths, opponents.depth(), left + tw, y + h - 28, desk::opponentsDepth);
  }

  /** What is going on about the opponents. */
  private String doing() {
    OpponentScout.Doing doing = opponents.doing();
    return doing == OpponentScout.Doing.FAILED
        ? texts.format("failed", opponents.detail())
        : texts.format("games.doing." + doing.name().toLowerCase(Locale.ROOT), opponents.detail());
  }

  private static void toggle(Graphics2D g, double x, double y, boolean on) {
    g.setColor(on ? ProgressStyle.JADE : ProgressStyle.LINE);
    g.fill(new RoundRectangle2D.Double(x, y, 52, 28, 28, 28));
    g.setColor(ProgressStyle.CARD);
    g.fill(new Ellipse2D.Double(x + (on ? 27 : 3), y + 3, 22, 22));
  }

  // ---- the games

  private void table(Graphics2D g, double x, double y, double w) {
    double h = LIST_HEAD + Math.max(1, listed.size()) * ROW + 12.0;
    ProgressStyle.card(g, x, y, w, h, ProgressStyle.CARD);
    double right = x + w - 24;
    String played = texts.get("playedAt");
    double pw = ProgressStyle.width(g, played, false, ProgressStyle.BODY);
    if (!listed.isEmpty()) {
      ProgressStyle.right(g, played, false, ProgressStyle.BODY, ProgressStyle.MUTED, right, y + 38);
    }
    double all =
        ProgressStyle.fitted(
            g,
            texts.games(games.rows().size()),
            true,
            ProgressStyle.HEAD - 2,
            ProgressStyle.TEXT,
            x + 24,
            y + 38,
            right - pw - 24 - x - 24);
    List<Shown> which = new ArrayList<>(List.of(Shown.ALL));
    List<String> names = new ArrayList<>(List.of(texts.get("games.all")));
    for (Shown more : List.of(Shown.NEW, Shown.UNDATED)) {
      int count = count(more);
      if (count == 0) continue;
      which.add(more);
      names.add(
          texts.format(more == Shown.NEW ? "games.new" : "games.undated", texts.count(count)));
    }
    if (which.size() > 1) {
      double tw = tabsWidth(g, names);
      tabs(g, names, which.indexOf(shown), x + 24 + all + 40 + tw, y + 38, i -> show(which.get(i)));
    }
    double top = y + LIST_HEAD;
    if (listed.isEmpty()) {
      ProgressStyle.fitted(
          g,
          texts.get("games.empty"),
          false,
          ProgressStyle.BODY,
          ProgressStyle.MUTED,
          x + 24,
          top + 28,
          w - 48);
      return;
    }
    Rectangle view = getVisibleRect();
    if (view.isEmpty()) view = new Rectangle(0, 0, getWidth(), getHeight());
    int first = (int) Math.max(0, (view.y - top) / ROW);
    int last = (int) Math.min(listed.size() - 1, (view.y + view.height - top) / ROW);
    for (int i = first; i <= last; i++) row(g, listed.get(i), i, x, top + i * ROW, w);
  }

  private static final double DATE = 140;

  private void row(Graphics2D g, ProgressGames.Row r, int i, double x, double y, double w) {
    boolean over = over(x, y, w, ROW);
    boolean fresh = shown == Shown.ALL && seen.contains(r.id());
    if (over || fresh) {
      g.setColor(over ? ProgressStyle.RAISED : new Color(0xE9, 0xF2, 0xE2));
      g.fill(new RoundRectangle2D.Double(x + 8, y + 1, w - 16, ROW - 2, 16, 16));
    } else if (i > 0) {
      g.setColor(ProgressStyle.TRACK);
      g.setStroke(new BasicStroke(1.2f));
      g.draw(new Line2D.Double(x + 24, y, x + w - 24, y));
    }
    double base = y + ROW / 2.0 + 6.5;
    int body = ProgressStyle.BODY;
    zone(
        new Rectangle((int) x, (int) y, (int) w, ROW),
        () -> host.openGame(r.id()),
        from(r.source()));
    date(g, r, x + 24, y, base);
    double sx = x + 24 + DATE + 20;
    ProgressStyle.stone(g, sx + 9, y + ROW / 2.0, 8.5, r.black());
    double playedAt = x + w - 24;
    double level = 150;
    double resultAt = playedAt - level - 80;
    double nx = sx + 28;
    double room = resultAt - 14 - nx;
    String rank = r.rank().isBlank() ? "" : texts.rank(r.rank());
    double rw = rank.isEmpty() ? 0 : Math.min(110, ProgressStyle.width(g, rank, false, body) + 10);
    String opponent = r.opponent().isEmpty() ? texts.get("games.nobody") : r.opponent();
    double nw =
        ProgressStyle.fitted(
            g,
            opponent,
            true,
            body,
            r.opponent().isEmpty() ? ProgressStyle.MUTED : ProgressStyle.TEXT,
            nx,
            base,
            room - rw);
    if (rw > 0) {
      ProgressStyle.fitted(g, rank, false, body, ProgressStyle.MUTED, nx + nw + 10, base, rw - 10);
    }
    if (r.outcome() != 0) {
      ProgressStyle.fitted(
          g,
          texts.get(r.outcome() > 0 ? "legend.won" : "legend.lost"),
          true,
          body,
          r.outcome() > 0 ? ProgressStyle.UP : ProgressStyle.DOWN,
          resultAt,
          base,
          74);
    }
    MyGame game = played.get(r.id());
    if (game != null) {
      ProgressStyle.right(
          g, texts.level(game.shown()), true, body, ProgressStyle.TEXT, playedAt, base);
    } else {
      String why = why(r);
      double ww = Math.min(level, ProgressStyle.width(g, why, false, body));
      ProgressStyle.fitted(g, why, false, body, ProgressStyle.MUTED, playedAt - ww, base, level);
    }
  }

  /** The day, which a click corrects. */
  private void date(Graphics2D g, ProgressGames.Row r, double x, double y, double base) {
    LocalDate day = r.day();
    boolean over = over(x - 8, y, DATE + 12, ROW);
    Color c =
        day == null
            ? over ? ProgressStyle.JADE : ProgressStyle.HONEY
            : over ? ProgressStyle.UP : ProgressStyle.MUTED;
    double w =
        ProgressStyle.fitted(
            g,
            day == null ? texts.get("games.setDate") : texts.dayAndYear(day),
            day == null,
            ProgressStyle.BODY,
            c,
            x,
            base,
            DATE);
    if (over) {
      g.setColor(c);
      g.setStroke(new BasicStroke(1.4f));
      g.draw(new Line2D.Double(x, base + 5, x + w, base + 5));
    }
    zone(
        new Rectangle((int) x - 8, (int) y, (int) DATE + 12, ROW),
        () -> desk.date(r),
        texts.get("games.when"));
  }

  private String why(ProgressGames.Row r) {
    if (r.why() == null) return texts.get("people.ungraded");
    GameRater.Unrated why = r.why();
    return texts.get("games.why." + why.name().toLowerCase(Locale.ROOT));
  }
}
