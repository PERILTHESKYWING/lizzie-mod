package featurecat.lizzie.gui;

import featurecat.lizzie.progress.MyGame;
import featurecat.lizzie.progress.Opponents;
import featurecat.lizzie.progress.Progress;
import featurecat.lizzie.rating.Unrated;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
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
    /** Whether the page is on the computer that has the games: a phone has nothing to drop. */
    default boolean home() {
      return true;
    }

    void choose();

    void paste();

    void board();

    void undo();

    void date(ProgressGames.Row game);

    /** Which side of a game that names nobody was the player's. */
    void side(int game, boolean black);

    /** One of the names is the player's. */
    void alsoMe(String name);

    void noneOfThem();

    void addFox();

    /** A Fox name was not the player's after all. */
    void removeFox(String name);

    void addFolder();

    void removeFolder(String path);

    void opponents(boolean on);

    void opponentsDepth(int depth);
  }

  static final int ROW = 46;
  private static final int PAINTING = ProgressPlayersPage.PAINTING;
  private static final int GAP = 18;
  private static final int DROP = 188;
  private static final int LINE = 44;
  private static final int LIST_HEAD = 62;

  /** Games that came in and are listed right where they came in; more of them have a list. */
  static final int SHOWN = 6;

  /** Under this width what stands side by side goes one below the other. */
  private static final int NARROW = 780;

  /** Under this one, a phone's, a game has two lines. */
  private static final int SLIM = 500;

  private static final int TALL_ROW = 78;
  private static final int TALL_DROP = 304;

  private static final String[] DEPTHS = {"quick", "fast", "normal", "precise"};

  /** Which of the games the list holds. */
  enum Shown {
    ALL,
    /** Those that came in last, when they are too many to stand where they came in. */
    NEW,
    UNDATED
  }

  private final Desk desk;
  private ProgressGames games;
  private List<ProgressGames.Row> listed = List.of();
  private Shown shown = Shown.ALL;
  private Map<Integer, MyGame> played = Map.of();
  private ScoutState opponents;

  /** Games that came while the page was not in view: their stones fall when it is. */
  private int falling;

  /** The games that came in last. */
  private Set<Integer> seen = Set.of();

  /** Whether kifus are being read. */
  private boolean reading;

  private boolean inView;

  // the measures of the width that is laid out
  private boolean slim;
  private int pad = ProgressStyle.PAD;
  private int side = 24;
  private int rowHeight = ROW;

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
      seen = ids;
      falling = ids.size();
      // what the player has just brought is there to be checked, wherever its dates put it
      shown = many() && a.undo() ? Shown.NEW : Shown.ALL;
      if (falling > 0 && inView) fall();
    }
    if (rows(shown).isEmpty()) shown = Shown.ALL;
    fill();
    revalidate();
    repaint();
  }

  /** Whether kifus are being read just now. */
  void reading(boolean now) {
    if (now == reading) return;
    reading = now;
    revalidate();
    repaint();
  }

  void opponents(ScoutState now) {
    boolean taller = opponents == null || opponents.on() != now.on();
    opponents = now;
    if (taller) revalidate();
    repaint();
  }

  private void fill() {
    listed = rows(shown);
  }

  /** Whether more came in than stand where they came in. */
  private boolean many() {
    return games.arrival() != null && games.arrival().games().size() > SHOWN;
  }

  private List<ProgressGames.Row> rows(Shown which) {
    return switch (which) {
      case ALL -> games.rows();
      case NEW -> many() ? games.arrival().games() : List.of();
      case UNDATED -> games.rows().stream().filter(r -> r.day() == null).toList();
    };
  }

  /** The games that stand where they came in: with too many, those that need an answer first. */
  private List<ProgressGames.Row> arrived() {
    if (games.arrival() == null) return List.of();
    List<ProgressGames.Row> all = games.arrival().games();
    if (!many()) return all;
    return all.stream()
        .sorted(Comparator.comparingInt(r -> r.asks() ? 0 : r.day() == null ? 1 : 2))
        .limit(SHOWN)
        .toList();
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

  private void measure(int width) {
    slim = width < SLIM;
    pad = slim ? 12 : ProgressStyle.PAD;
    side = slim ? 16 : 24;
    rowHeight = slim ? TALL_ROW : ROW;
  }

  /** The painting at the top; a phone has the page's name above it already. */
  private int painting() {
    return slim ? 56 : PAINTING;
  }

  /** The height of what adds games, without what came in. */
  private double addHeight() {
    return slim ? TALL_DROP : DROP;
  }

  private double dropHeight() {
    if (reading) return addHeight() + 56 + (slim ? 25 : 0);
    ProgressGames.Arrival a = games.arrival();
    if (a == null) return addHeight();
    double undo = slim ? 25 + (a.undo() && !a.games().isEmpty() ? 40 : 0) : 0;
    int rows = arrived().size();
    return addHeight()
        + 56
        + undo
        + whoHeight(a.names().size())
        + (rows == 0 ? 0 : rows * rowHeight + 12);
  }

  /** The height of the question which of the names is the player's. */
  private double whoHeight(int names) {
    if (names == 0) return 0;
    return slim ? 34 + (names + 2) / 2 * 50 : 52;
  }

  private double selfHeight() {
    int lines = games.accounts().size() + games.folders().size();
    return 70 + Math.max(1, lines) * LINE + 66 + (slim && lines == 0 ? ABOUT : 0);
  }

  private double opponentsHeight() {
    return (opponents != null && opponents.on() ? 236 : 136) + (slim ? ABOUT : 0);
  }

  private double sourcesHeight(double wide) {
    return narrow(wide)
        ? selfHeight() + GAP + opponentsHeight()
        : Math.max(selfHeight(), opponentsHeight());
  }

  /** What the lines about the opponents need more where they are short. */
  private static final int ABOUT = 26;

  @Override
  int heightFor(int width) {
    measure(width);
    double wide = width - 2.0 * pad;
    double top = painting() + GAP + dropHeight() + GAP + sourcesHeight(wide) + GAP + listHead();
    return (int) (top + Math.max(1, listed.size()) * rowHeight + 12 + GAP);
  }

  @Override
  void paint(Graphics2D g, int width, int height) {
    measure(width);
    double wide = width - 2.0 * pad;
    ProgressStyle.cover(g, ProgressStyle.picture("valley"), 0, 0, width, painting(), 0.5, 0.3);
    if (!slim) {
      ProgressStyle.fitted(g, texts.get("page.games"), true, 34, ProgressStyle.TEXT, pad, 58, wide);
    }
    double y = painting() + GAP;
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
    if (slim) slimAdd(g, x, y, w);
    else add(g, x, y, w);
    ProgressGames.Arrival a = games.arrival();
    double under = y + addHeight();
    if (reading) came(g, texts.get("people.adding"), x, under, w - 2 * side);
    else if (a != null) arrival(g, a, x, under, w);
  }

  /** What adds games on a phone: nothing can be dropped there, so files come first. */
  private void slimAdd(Graphics2D g, double x, double y, double w) {
    double left = x + side;
    double right = x + w - side;
    double corner = 104;
    corner(g, right - corner, y + 18, corner);
    double room = w - 2 * side - corner - 14;
    String title = texts.get(desk.home() ? "games.drop" : "people.add");
    ProgressStyle.lines(g, title, true, ProgressStyle.HEAD, ProgressStyle.TEXT, left, y + 46, room);
    String about = texts.get(desk.home() ? "games.dropAbout" : "games.addAbout");
    ProgressStyle.lines(
        g, about, false, ProgressStyle.BODY, ProgressStyle.MUTED, left, y + 152, w - 2 * side);
    double at = press(g, "games.choose", left, y + 192, right, true, desk::choose);
    press(g, "games.paste", at, y + 192, right, false, desk::paste);
    press(g, "games.board", left, y + 192 + BUTTON + 10, right, false, desk::board);
  }

  /** The corner of a board on which the games that came are stones. */
  private void corner(Graphics2D g, double x, double y, double size) {
    int stones = games.arrival() == null ? 0 : games.arrival().ids().size();
    ProgressCorner.paint(g, x, y, size, stones, falling > 0 ? 0 : moved);
  }

  private void add(Graphics2D g, double x, double y, double w) {
    double left = x + 24;
    // the board gives way to the buttons in a small window
    double size = Math.min(DROP - 40, Math.max(90, w - 48 - 30 - buttons(g)));
    double room = w - 48 - size - 30;
    corner(g, x + w - 24 - size, y + 20 + (DROP - 40 - size) / 2, size);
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
  }

  /** The room that the buttons for adding games take. */
  private double buttons(Graphics2D g) {
    double room = -12;
    for (String key : List.of("games.choose", "games.paste", "games.board")) {
      room += buttonWidth(g, texts.get(key)) + 12;
    }
    return room + 1;
  }

  /** A button, if there is room for it; returns where the next one begins. */
  private double press(
      Graphics2D g, String key, double x, double y, double end, boolean main, Runnable press) {
    String words = texts.get(key);
    double w = buttonWidth(g, words);
    if (x + w > end) return x;
    button(g, words, x, y, main, ProgressStyle.TRACK, press);
    return x + w + 12;
  }

  /** A line of words under what adds games. */
  private void came(Graphics2D g, String words, double x, double y, double room) {
    g.setColor(ProgressStyle.TRACK);
    g.setStroke(new BasicStroke(1.4f));
    g.draw(new Line2D.Double(x + side, y + 2, x + getWidth() - 2.0 * pad - side, y + 2));
    int body = ProgressStyle.BODY;
    if (slim) ProgressStyle.lines(g, words, true, body, ProgressStyle.TEXT, x + side, y + 37, room);
    else ProgressStyle.fitted(g, words, true, body, ProgressStyle.TEXT, x + side, y + 37, room);
  }

  /** What came in last, game by game, and what is not known of it. */
  private void arrival(Graphics2D g, ProgressGames.Arrival a, double x, double y, double w) {
    double undo = 0;
    double line = y + 56 + (slim ? 25 : 0);
    if (a.undo() && !a.games().isEmpty()) {
      String words = texts.get("games.undo");
      if (slim) {
        double tw = ProgressStyle.width(g, words, true, ProgressStyle.BODY);
        link(g, words, x + side + tw, y + 94, desk::undo);
        line += 40;
      } else {
        undo = link(g, words, x + w - side, y + 37, desk::undo) + 20;
      }
    }
    came(g, said(a), x, y, w - 2 * side - undo);
    if (!a.names().isEmpty()) {
      if (slim) whoBelow(g, a.names(), x + side, line, w - 2 * side);
      else who(g, a.names(), x + side, line, w - 2 * side);
      line += whoHeight(a.names().size());
    }
    List<ProgressGames.Row> rows = arrived();
    for (int i = 0; i < rows.size(); i++) {
      row(g, rows.get(i), i, x, line + i * rowHeight, w, true);
    }
  }

  /** Asks which of the names is the player's. */
  private void who(Graphics2D g, List<String> names, double x, double y, double w) {
    double at = x + words(g, texts.get("games.who"), x, y + 27, w * 0.34) + 14;
    double none = chipWidth(g, texts.get("games.none"));
    for (String name : names) {
      double cw = Math.min(240, chipWidth(g, name));
      if (at + cw + 10 + none > x + w) break;
      chip(g, name, at, y, cw, CHIP, true, () -> desk.alsoMe(name));
      at += cw + 10;
    }
    chip(g, texts.get("games.none"), at, y, none, CHIP, false, desk::noneOfThem);
  }

  /** The same with the names two by two under the question. */
  private void whoBelow(Graphics2D g, List<String> names, double x, double y, double w) {
    words(g, texts.get("games.who"), x, y + 20, w);
    double each = (w - 10) / 2;
    for (int i = 0; i <= names.size(); i++) {
      double at = x + i % 2 * (each + 10);
      double top = y + 34 + i / 2 * 50;
      if (i == names.size()) {
        chip(g, texts.get("games.none"), at, top, each, CHIP, false, desk::noneOfThem);
      } else {
        String name = names.get(i);
        chip(g, name, at, top, each, CHIP, true, () -> desk.alsoMe(name));
      }
    }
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
    if (a.older() > 0) {
      parts.add(counted("games.older", a.older()));
      return texts.list(parts);
    }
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
      Graphics2D g,
      String words,
      double x,
      double y,
      double w,
      double h,
      boolean filled,
      Runnable press) {
    boolean over = over(x, y, w, h);
    if (filled || over) {
      g.setColor(over ? ProgressStyle.RAISED : ProgressStyle.TRACK);
      g.fill(new RoundRectangle2D.Double(x, y, w, h, 14, 14));
    }
    ProgressStyle.fitted(
        g,
        words,
        true,
        ProgressStyle.BODY,
        filled ? ProgressStyle.TEXT : ProgressStyle.MUTED,
        x + 17,
        y + h / 2 + 6.5,
        w - 28);
    zone(x, y, w, h, press);
  }

  private static double sideWidth(Graphics2D g, String words) {
    return chipWidth(g, words) + 18;
  }

  /** A stone with its name, for the player to say that it was theirs. */
  private void side(
      Graphics2D g, String words, boolean black, double x, double y, ProgressGames.Row r) {
    double h = ROW - 10;
    double w = sideWidth(g, words);
    boolean chosen = r.side() == (black ? 1 : -1);
    if (chosen) {
      g.setColor(ProgressStyle.UP);
      g.fill(new RoundRectangle2D.Double(x, y, w, h, 14, 14));
    } else {
      chip(g, "", x, y, w, h, true, () -> desk.side(r.id(), black));
    }
    ProgressStyle.stone(g, x + 22, y + h / 2, 9, black);
    Color ink = chosen ? Color.WHITE : ProgressStyle.TEXT;
    ProgressStyle.text(g, words, true, ProgressStyle.BODY, ink, x + 37, y + h / 2 + 6.5);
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
  static String from(String source) {
    if (source.startsWith(ProgressGames.FOX)) return "Fox";
    return source.substring(source.lastIndexOf('/') + 1);
  }

  /** A game as it is known without its date: by its players, or by its file. */
  static String whose(ProgressGames.Row game) {
    if (game.nameless()) return from(game.source());
    return game.black() + " – " + game.white();
  }

  // ---- by themselves

  private void self(Graphics2D g, double x, double y, double w, double h) {
    ProgressStyle.card(g, x, y, w, h, ProgressStyle.CARD);
    double left = x + side;
    ProgressStyle.fitted(
        g,
        texts.get("games.self"),
        true,
        ProgressStyle.HEAD - 2,
        ProgressStyle.TEXT,
        left,
        y + 42,
        w - 2 * side);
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
          w - 2 * side);
    }
    for (ProgressGames.Account account : games.accounts()) {
      ProgressArt.fox(g, left + 11, at + LINE / 2.0, 12);
      double cross = account.added() ? 40 : 0;
      double fox = ProgressStyle.width(g, "Fox", false, ProgressStyle.BODY);
      double room = w - 2 * side - 34 - cross - fox - 16;
      if (account.added()) {
        remove(
            g,
            left,
            at,
            w - 2 * side,
            texts.get("games.notMe"),
            () -> desk.removeFox(account.name()));
      }
      ProgressStyle.fitted(
          g,
          account.name(),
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
          x + w - side - cross,
          at + LINE / 2.0 + 6.5);
      at += LINE;
    }
    for (ProgressGames.Folder f : games.folders()) {
      folder(g, f, left, at, w - 2 * side);
      at += LINE;
    }
    double foot = y + h - 62;
    double next = press(g, "games.addFox", left, foot, x + w - 16, false, desk::addFox);
    if (desk.home()) {
      press(g, "games.addFolder", next, foot, x + w - 16, false, desk::addFolder);
    }
  }

  private void folder(Graphics2D g, ProgressGames.Folder f, double x, double y, double w) {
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
        w - 34 - 40 - 16 - nw);
    ProgressStyle.right(
        g, note, false, ProgressStyle.BODY, ProgressStyle.HONEY, x + w - 40, cy + 6.5);
    zone(new Rectangle((int) x, (int) y, (int) w - 40, LINE), null, f.path());
    remove(g, x, y, w, texts.get("games.unwatch"), () -> desk.removeFolder(f.path()));
  }

  /** The cross at the end of a line. */
  private void remove(Graphics2D g, double x, double y, double w, String what, Runnable press) {
    double cy = y + LINE / 2.0;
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
    zone(new Rectangle((int) bx - 6, (int) cy - 17, 34, 34), press, what);
  }

  private void opponents(Graphics2D g, double x, double y, double w, double h) {
    ProgressStyle.card(g, x, y, w, h, ProgressStyle.CARD);
    double left = x + side;
    boolean on = opponents != null && opponents.on();
    toggle(g, x + w - side - 52, y + 21, on);
    zone(x + w - side - 58, y + 14, 64, 42, () -> desk.opponents(!on));
    ProgressStyle.fitted(
        g,
        texts.get("games.opponents"),
        true,
        ProgressStyle.HEAD - 2,
        ProgressStyle.TEXT,
        left,
        y + 42,
        w - 2 * side - 70);
    ProgressStyle.lines(
        g,
        texts.format("games.opponentsAbout", Opponents.ENOUGH),
        false,
        ProgressStyle.BODY,
        ProgressStyle.MUTED,
        left,
        y + 78,
        w - 2 * side);
    if (!on) return;
    double line = y + 144 + (slim ? ABOUT : 0);
    if (opponents.all() > 0) {
      String known =
          texts.format("games.known", texts.count(opponents.known()), texts.count(opponents.all()));
      double kw =
          ProgressStyle.fitted(
              g,
              known,
              true,
              ProgressStyle.BODY,
              ProgressStyle.TEXT,
              left,
              line,
              (w - 2 * side) * 0.75);
      ProgressArt.bar(
          g,
          left + kw + 16,
          line - 10,
          w - 2 * side - kw - 16,
          8,
          opponents.known() / (double) opponents.all(),
          ProgressStyle.JADE);
    }
    ProgressStyle.fitted(
        g, doing(), false, ProgressStyle.BODY, ProgressStyle.MUTED, left, line + 27, w - 2 * side);
    List<String> depths = Arrays.stream(DEPTHS).map(d -> texts.get("people.depth." + d)).toList();
    double tw = tabsWidth(g, depths);
    double depth = left;
    String about = texts.get("games.depth");
    double aw = ProgressStyle.width(g, about, false, ProgressStyle.BODY);
    if (aw + 22 + tw <= w - 2 * side) {
      ProgressStyle.text(
          g, about, false, ProgressStyle.BODY, ProgressStyle.MUTED, left, y + h - 28);
      depth += aw + 22;
    }
    tabs(g, depths, opponents.depth(), depth + tw, y + h - 28, desk::opponentsDepth);
  }

  /** What is going on about the opponents. */
  private String doing() {
    ScoutState.Doing doing = opponents.doing();
    return doing == ScoutState.Doing.FAILED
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

  /** The height above the list: where the words are short of room its choices have a line. */
  private double listHead() {
    return LIST_HEAD + (slim && kinds().size() > 1 ? 40 : 0);
  }

  /** What the list can hold, if there is any of it. */
  private List<Shown> kinds() {
    List<Shown> kinds = new ArrayList<>(List.of(Shown.ALL));
    for (Shown more : List.of(Shown.NEW, Shown.UNDATED)) if (!rows(more).isEmpty()) kinds.add(more);
    return kinds;
  }

  private void table(Graphics2D g, double x, double y, double w) {
    double h = listHead() + Math.max(1, listed.size()) * rowHeight + 12.0;
    ProgressStyle.card(g, x, y, w, h, ProgressStyle.CARD);
    double right = x + w - side;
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
            x + side,
            y + 38,
            right - pw - 24 - x - side);
    List<Shown> which = kinds();
    if (which.size() > 1) {
      List<String> names = which.stream().map(this::kind).toList();
      double from = x + side + (slim ? 0 : all + 40);
      double line = y + (slim ? 78 : 38);
      tabs(
          g,
          names,
          which.indexOf(shown),
          from + tabsWidth(g, names),
          line,
          i -> show(which.get(i)));
    }
    double top = y + listHead();
    if (listed.isEmpty()) {
      ProgressStyle.fitted(
          g,
          texts.get("games.empty"),
          false,
          ProgressStyle.BODY,
          ProgressStyle.MUTED,
          x + side,
          top + 28,
          w - 2 * side);
      return;
    }
    Rectangle view = getVisibleRect();
    if (view.isEmpty()) view = new Rectangle(0, 0, getWidth(), getHeight());
    int first = (int) Math.max(0, (view.y - top) / rowHeight);
    int last = (int) Math.min(listed.size() - 1, (view.y + view.height - top) / rowHeight);
    for (int i = first; i <= last; i++) {
      row(g, listed.get(i), i, x, top + i * rowHeight, w, shown == Shown.NEW);
    }
  }

  private String kind(Shown which) {
    String count = texts.count(rows(which).size());
    return switch (which) {
      case ALL -> texts.get("games.all");
      case NEW -> texts.format("games.new", count);
      case UNDATED -> texts.format("games.undated", count);
    };
  }

  private static final double DATE = 140;

  /**
   * One game.
   *
   * @param fresh whether it has just come in: then its file's name is there to check it by, and
   *     what the record does not say is asked
   */
  private void row(
      Graphics2D g, ProgressGames.Row r, int i, double x, double y, double w, boolean fresh) {
    boolean over = over(x, y, w, rowHeight);
    boolean marked = !fresh && seen.contains(r.id());
    if (over || marked) {
      g.setColor(over ? ProgressStyle.RAISED : new Color(0xE9, 0xF2, 0xE2));
      g.fill(new RoundRectangle2D.Double(x + 8, y + 1, w - 16, rowHeight - 2, 16, 16));
    } else if (i > 0) {
      g.setColor(ProgressStyle.TRACK);
      g.setStroke(new BasicStroke(1.2f));
      g.draw(new Line2D.Double(x + side, y, x + w - side, y));
    }
    double base = y + ROW / 2.0 + 6.5;
    zone(
        new Rectangle((int) x, (int) y, (int) w, rowHeight),
        () -> host.openGame(r.id()),
        from(r.source()));
    if (slim) {
      twoLines(g, r, x + side, x + w - side, y, fresh);
      return;
    }
    date(g, r, x + 24, y, base, fresh);
    double left = x + 24 + DATE + 20;
    double right = x + w - 24;
    if (fresh && r.nameless()) {
      asks(g, r, left, right, y, base);
      return;
    }
    boolean mine = r.side() != 0;
    double end = right - (mine ? LEVEL + 80 : 70) - 14;
    double need = mine ? opponentWidth(g, r) : bothWidth(g, r);
    // the names of files stand below each other, where there is room for them
    double file = left + (end - left) * (mine ? 0.52 : 0.58);
    boolean room = fresh && end - left > 300 && need <= file - 16 - left;
    if (mine) opponent(g, r, left, y, base, room ? file - 16 - left : end - left);
    else both(g, r, left, y, base, end - left);
    if (room) source(g, r, file, base, end - file);
    if (!mine) {
      double rw = ProgressStyle.width(g, r.result(), false, ProgressStyle.BODY);
      ProgressStyle.fitted(
          g,
          r.result(),
          false,
          ProgressStyle.BODY,
          ProgressStyle.MUTED,
          right - Math.min(70, rw),
          base,
          70);
      return;
    }
    outcome(g, r, end + 14, base);
    level(g, r, right, base);
  }

  private static final double LEVEL = 150;

  /** A game on a phone: who and how strong above, when and how it ended below. */
  private void twoLines(
      Graphics2D g, ProgressGames.Row r, double left, double right, double y, boolean fresh) {
    int body = ProgressStyle.BODY;
    double above = y + 30;
    double below = y + 57;
    if (fresh && r.nameless()) {
      double at = right - Math.min(DATE, ProgressStyle.width(g, day(r), r.day() == null, body));
      source(g, r, left, above, at - 12 - left);
      date(g, r, at, y, above, true);
      sides(g, r, left, right, y + 38);
      return;
    }
    double level = 0;
    if (r.side() != 0) {
      level(g, r, right, above);
      level = Math.min(LEVEL, levelWidth(g, r)) + 14;
      opponent(g, r, left, y + 24 - ROW / 2.0, above, right - level - left);
    } else {
      both(g, r, left, y + 24 - ROW / 2.0, above, right - left);
    }
    date(g, r, left + 28, y + TALL_ROW - ROW, below, fresh);
    if (r.outcome() != 0) {
      outcome(g, r, right - ProgressStyle.width(g, ended(r), true, body), below);
    } else {
      ProgressStyle.right(g, r.result(), false, body, ProgressStyle.MUTED, right, below);
    }
  }

  /** A game of which only the player knows who played it; the answer can be changed. */
  private void asks(
      Graphics2D g, ProgressGames.Row r, double left, double right, double y, double base) {
    double at = sides(g, r, left, right, y + 5);
    double rw = ProgressStyle.width(g, r.result(), false, ProgressStyle.BODY);
    if (rw > 0 && at - 24 - rw - left > 180) {
      ProgressStyle.right(
          g, r.result(), false, ProgressStyle.BODY, ProgressStyle.MUTED, at - 24, base);
      at -= 24 + rw;
    }
    source(g, r, left, base, at - 16 - left);
  }

  /** "You were" and the two stones, ending at {@code right}; returns where it begins. */
  private double sides(Graphics2D g, ProgressGames.Row r, double left, double right, double y) {
    String black = texts.get("games.black");
    String white = texts.get("games.white");
    double at = right - sideWidth(g, white);
    side(g, white, false, at, y, r);
    at -= sideWidth(g, black) + 8;
    side(g, black, true, at, y, r);
    String you = texts.get("games.side");
    double yw = ProgressStyle.width(g, you, false, ProgressStyle.BODY);
    at = slim ? left : at - yw - 12;
    ProgressStyle.text(
        g, you, false, ProgressStyle.BODY, ProgressStyle.TEXT, at, y + (ROW - 10) / 2.0 + 6.5);
    return at;
  }

  private void source(Graphics2D g, ProgressGames.Row r, double x, double base, double room) {
    ProgressStyle.fitted(
        g, from(r.source()), false, ProgressStyle.BODY, ProgressStyle.MUTED, x, base, room);
  }

  private String name(String written) {
    return written.isEmpty() ? texts.get("games.nobody") : written;
  }

  private double bothWidth(Graphics2D g, ProgressGames.Row r) {
    return 2 * 28
        + 14
        + ProgressStyle.width(g, name(r.black()), true, ProgressStyle.BODY)
        + ProgressStyle.width(g, name(r.white()), true, ProgressStyle.BODY);
  }

  /** The two players of a game that is not known as the player's. */
  private void both(
      Graphics2D g, ProgressGames.Row r, double x, double y, double base, double room) {
    double each = bothWidth(g, r) <= room ? room : (room - 14) / 2 - 28;
    double at = x;
    for (boolean black : new boolean[] {true, false}) {
      ProgressStyle.stone(g, at + 9, y + ROW / 2.0, 8.5, black);
      at += 28 + player(g, black ? r.black() : r.white(), at + 28, base, each) + 14;
    }
  }

  private double player(Graphics2D g, String written, double x, double base, double room) {
    return ProgressStyle.fitted(
        g,
        name(written),
        true,
        ProgressStyle.BODY,
        written.isEmpty() ? ProgressStyle.MUTED : ProgressStyle.TEXT,
        x,
        base,
        room);
  }

  /** The room an opponent's rank takes after the name. */
  private double rankWidth(Graphics2D g, ProgressGames.Row r) {
    if (r.rank().isBlank()) return 0;
    double w = ProgressStyle.width(g, texts.rank(r.rank()), false, ProgressStyle.BODY);
    return Math.min(110, w + 10);
  }

  private static final String VERSUS = "vs";

  private double opponentWidth(Graphics2D g, ProgressGames.Row r) {
    return 28
        + ProgressStyle.width(g, VERSUS, false, ProgressStyle.BODY)
        + 7
        + ProgressStyle.width(g, name(r.opponent()), true, ProgressStyle.BODY)
        + rankWidth(g, r);
  }

  /** The stone the player had, and the other player. */
  private void opponent(
      Graphics2D g, ProgressGames.Row r, double x, double y, double base, double room) {
    ProgressStyle.stone(g, x + 9, y + ROW / 2.0, 8.5, r.side() > 0);
    double rw = rankWidth(g, r);
    double nx = x + 28;
    // the stone is the player's own; in a narrow window it goes without saying
    if (room > 180) {
      ProgressStyle.text(g, VERSUS, false, ProgressStyle.BODY, ProgressStyle.MUTED, nx, base);
      nx += ProgressStyle.width(g, VERSUS, false, ProgressStyle.BODY) + 7;
    }
    double nw = player(g, r.opponent(), nx, base, x + room - nx - rw);
    if (rw == 0) return;
    ProgressStyle.fitted(
        g,
        texts.rank(r.rank()),
        false,
        ProgressStyle.BODY,
        ProgressStyle.MUTED,
        nx + nw + 10,
        base,
        rw - 10);
  }

  private void outcome(Graphics2D g, ProgressGames.Row r, double x, double base) {
    if (r.outcome() == 0) return;
    ProgressStyle.fitted(
        g,
        ended(r),
        true,
        ProgressStyle.BODY,
        r.outcome() > 0 ? ProgressStyle.UP : ProgressStyle.DOWN,
        x,
        base,
        74);
  }

  private String ended(ProgressGames.Row r) {
    return texts.get(r.outcome() > 0 ? "legend.won" : "legend.lost");
  }

  private double levelWidth(Graphics2D g, ProgressGames.Row r) {
    MyGame game = played.get(r.id());
    return ProgressStyle.width(
        g, game == null ? why(r) : texts.level(game.shown()), game != null, ProgressStyle.BODY);
  }

  /** How strong the player was in it, or why that is not known. */
  private void level(Graphics2D g, ProgressGames.Row r, double right, double base) {
    int body = ProgressStyle.BODY;
    MyGame game = played.get(r.id());
    if (game != null) {
      ProgressStyle.right(
          g, texts.level(game.shown()), true, body, ProgressStyle.TEXT, right, base);
      return;
    }
    String why = why(r);
    double ww = Math.min(LEVEL, ProgressStyle.width(g, why, false, body));
    ProgressStyle.fitted(g, why, false, body, ProgressStyle.MUTED, right - ww, base, LEVEL);
  }

  private String day(ProgressGames.Row r) {
    return r.day() == null ? texts.get("games.setDate") : texts.dayAndYear(r.day());
  }

  /** The day, which a click corrects. */
  private void date(
      Graphics2D g, ProgressGames.Row r, double x, double y, double base, boolean fresh) {
    LocalDate day = r.day();
    boolean over = over(x - 8, y, DATE + 12, ROW);
    Color c =
        day == null
            ? over ? ProgressStyle.JADE : ProgressStyle.HONEY
            : over ? ProgressStyle.UP : ProgressStyle.MUTED;
    double w = ProgressStyle.fitted(g, day(r), day == null, ProgressStyle.BODY, c, x, base, DATE);
    // of a game that has just come in the date is there to be checked; a finger cannot hover
    if (over || fresh || slim) {
      g.setColor(over || day == null ? c : ProgressStyle.LINE);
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
    Unrated why = r.why();
    return texts.get("games.why." + why.name().toLowerCase(Locale.ROOT));
  }
}
