package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.OpeningDatabase;
import featurecat.lizzie.house.Houses;
import featurecat.lizzie.rating.SkillTrack;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.geom.Line2D;
import java.awt.geom.RoundRectangle2D;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javax.swing.AbstractAction;
import javax.swing.JTextField;
import javax.swing.KeyStroke;

/**
 * Everybody in the library: how strong they are, and which way they are going. At the top the kifus
 * it is worked out from, and how deeply KataGo looks at them.
 */
final class ProgressPlayersPage extends ProgressPage {
  /** What this page and the one of a single player can have done. */
  interface Desk {
    /** Asks for kifus to take into the library. */
    void addKifus();

    void gradeAll();

    void gradePlayer(String id);

    void stop();

    void tick(Set<Integer> collections);

    void depth(int depth);

    void sort(ProgressPeople.Sort by);

    /** Shows the list of who is who, to be written on. */
    void editNames();

    void join(String name, String other);

    void hang(String name);

    void takeDown(String id);

    /** The player says who they are. */
    void me(String name);

    /** Goes to the list of players, to pick who else {@code person} is. */
    void alsoIs(ProgressPeople.Person person);

    /** Goes to the wall of name plates. */
    void wall();

    /** Goes to the page of the houses. */
    void houses();
  }

  static final int PAINTING = 92;
  static final int ROW = 62;

  /** How wide the crest before a name is. */
  static final int CREST = 34;

  private static final int GAP = 18;
  private static final int CHIP = 38;
  private static final int LIST_HEAD = 62;

  private static final String[] DEPTHS = {"quick", "fast", "normal", "precise"};

  private final Desk desk;
  private final ProgressField search;
  private ProgressPeople people;
  private List<ProgressPeople.Person> found = List.of();
  private ProgressFeed.Status status = ProgressFeed.Status.READING;

  /** All kifus are shown, however many lines they take. */
  private boolean unfolded;

  /** Somebody another name is looked for. */
  private ProgressPeople.Person joining;

  /** What was ticked while the figures for it are still worked out, or null. */
  private Set<Integer> ticking;

  /** The order picked here: the feed hears of it when it has time, the list has it at once. */
  private ProgressPeople.Sort order;

  private double listTop;

  ProgressPlayersPage(Host host, Desk desk) {
    super(host);
    this.desk = desk;
    search = new ProgressField(texts.get("people.search"), ProgressStyle.BODY, this::search);
    clears(search);
    add(search);
  }

  /** Esc takes away what is written; in an empty field it is for the window. */
  private static void clears(JTextField field) {
    field.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "clear");
    field
        .getActionMap()
        .put(
            "clear",
            new AbstractAction() {
              @Override
              public boolean isEnabled() {
                return !field.getText().isEmpty();
              }

              @Override
              public void actionPerformed(ActionEvent e) {
                field.setText("");
              }
            });
  }

  @Override
  boolean ready() {
    return people != null;
  }

  void people(ProgressPeople now) {
    people = order == null ? now : now.in(order);
    if (now.ticked().equals(ticking)) ticking = null;
    if (joining != null) joining = now.person(joining.id());
    search();
  }

  void status(ProgressFeed.Status now) {
    status = now;
    repaint();
  }

  private void search() {
    if (people == null) return;
    found = people.found(search.getText());
    revalidate();
    repaint();
  }

  /** Who else is this? The next click in the list says it. */
  void alsoIs(ProgressPeople.Person person) {
    joining = person;
    search.setText("");
    repaint();
  }

  // ---- for tests

  JTextField searchField() {
    return search;
  }

  List<ProgressPeople.Person> found() {
    return found;
  }

  @Override
  void leave() {
    super.leave();
    joining = null;
  }

  @Override
  public void doLayout() {
    int w = Math.min(300, getWidth() / 3);
    search.setBounds(getWidth() - ProgressStyle.PAD - w, 25, w, 42);
  }

  // ---- the kifus

  /** A collection as it lies on the page; {@code id} is -1 for all of them, -2 for the rest. */
  private record Chip(int id, String words, double x, double y, double w) {}

  /** The collections in lines, two of them until the player asks for all. */
  private List<Chip> chips(Graphics2D g, double x, double y, double room) {
    List<Chip> chips = new java.util.ArrayList<>();
    double cx = x;
    double cy = y;
    List<OpeningDatabase.Collection> all = people.kifus();
    String more = texts.get("people.more");
    double rest = ProgressStyle.width(g, more, true, ProgressStyle.BODY) + 34;
    for (int i = -1; i < all.size(); i++) {
      String words =
          i < 0
              ? texts.get("people.all")
              : all.get(i).name() + "  " + texts.count(all.get(i).games());
      double w = Math.min(320, ProgressStyle.width(g, words, true, ProgressStyle.BODY) + 34);
      boolean last = !unfolded && cy > y && i < all.size() - 1;
      if (cx > x && cx + w > x + room - (last ? rest + 10 : 0)) {
        if (last) {
          chips.add(new Chip(-2, more, cx, cy, rest));
          return chips;
        }
        cx = x;
        cy += CHIP + 10;
      }
      chips.add(new Chip(i < 0 ? -1 : all.get(i).id(), words, cx, cy, w));
      cx += w + 10;
    }
    return chips;
  }

  private void chip(Graphics2D g, Chip c) {
    boolean on = c.id == -1 ? ticked().isEmpty() : ticked().contains(c.id);
    boolean over = over(c.x, c.y, c.w, CHIP);
    g.setColor(on ? ProgressStyle.UP : over ? ProgressStyle.RAISED : ProgressStyle.TRACK);
    g.fill(new RoundRectangle2D.Double(c.x, c.y, c.w, CHIP, 14, 14));
    ProgressStyle.fitted(
        g,
        c.words,
        true,
        ProgressStyle.BODY,
        on ? Color.WHITE : ProgressStyle.TEXT,
        c.x + 17,
        c.y + CHIP / 2.0 + 6.5,
        c.w - 28);
    zone(c.x, c.y, c.w, CHIP, () -> pressed(c.id));
  }

  private Set<Integer> ticked() {
    return ticking == null ? people.ticked() : ticking;
  }

  private void pressed(int id) {
    if (id == -2) {
      unfolded = true;
      revalidate();
      repaint();
      return;
    }
    Set<Integer> now = new HashSet<>(ticked());
    if (id == -1) now.clear();
    else if (!now.remove(id)) now.add(id);
    ticking = Set.copyOf(now);
    desk.tick(now);
    repaint();
  }

  // ---- the page

  /** A picture to measure words on. */
  private static final java.awt.image.BufferedImage MEASURE =
      new java.awt.image.BufferedImage(1, 1, java.awt.image.BufferedImage.TYPE_INT_RGB);

  private double kifusHeight(double room) {
    if (people.kifus().size() < 2) return 0;
    Graphics2D g = MEASURE.createGraphics();
    StudyUi.smooth(g);
    List<Chip> chips = chips(g, 0, 0, room);
    g.dispose();
    return chips.get(chips.size() - 1).y + CHIP + 18;
  }

  private double boxHeight(double wide) {
    return 118 + (people.noRecord() > 0 ? 50 : 0) + kifusHeight(wide - 48);
  }

  @Override
  int heightFor(int width) {
    double top = PAINTING + GAP + boxHeight(width - 2.0 * ProgressStyle.PAD) + GAP + LIST_HEAD;
    return (int) (top + Math.max(1, found.size()) * ROW + 8 + GAP);
  }

  @Override
  void paint(Graphics2D g, int width, int height) {
    double pad = ProgressStyle.PAD;
    double wide = width - 2 * pad;
    ProgressStyle.cover(g, ProgressStyle.picture("valley"), 0, 0, width, PAINTING, 0.5, 0.15);
    ProgressStyle.fitted(
        g,
        texts.get("page.players"),
        true,
        34,
        ProgressStyle.TEXT,
        pad,
        58,
        search.getX() - pad - 20);
    double y = PAINTING + GAP;
    double tall = boxHeight(wide);
    box(g, pad, y, wide, tall);
    list(g, pad, y + tall + GAP, wide);
  }

  /** What the levels are worked out from. */
  private void box(Graphics2D g, double x, double y, double w, double h) {
    ProgressStyle.card(g, x, y, w, h, ProgressStyle.CARD);
    double left = x + 24;
    double at = y + 22;
    String add = texts.get("people.add");
    button(g, add, left, at, false, desk::addKifus);
    double bx = left + buttonWidth(g, add) + 12;
    boolean busy = status.busy();
    if (busy || people.waiting() > 0) {
      String grade =
          busy
              ? texts.get("stop")
              : people.waiting() == 1
                  ? texts.get("people.gradeOne")
                  : texts.format("people.grade", texts.count(people.waiting()));
      button(g, grade, bx, at, true, busy ? desk::stop : desk::gradeAll);
    }
    List<String> depths =
        java.util.Arrays.stream(DEPTHS).map(d -> texts.get("people.depth." + d)).toList();
    tabs(g, depths, people.depth(), x + w - 24, at + 27, desk::depth);
    String said = ProgressWindow.words(texts, status);
    if (said.isEmpty()) {
      said =
          texts.format("people.graded", texts.count(people.graded()), texts.count(people.games()));
      if (people.joined() > 0) {
        said =
            texts.sentences(
                List.of(said, texts.format("people.joined", texts.count(people.joined()))));
      }
    }
    String visits = texts.format("people.visits", PlayerStrengthChoices.DEPTHS[people.depth()]);
    double vw = ProgressStyle.width(g, visits, false, ProgressStyle.BODY);
    ProgressStyle.fitted(
        g, said, false, ProgressStyle.BODY, ProgressStyle.MUTED, left, at + 73, w - 78 - vw);
    ProgressStyle.right(
        g, visits, false, ProgressStyle.BODY, ProgressStyle.MUTED, x + w - 24, at + 73);
    double cy = y + 118;
    if (people.noRecord() > 0) {
      ProgressStyle.lines(
          g,
          texts.counted("people.noRecord", people.noRecord()),
          false,
          ProgressStyle.SMALL,
          ProgressStyle.HONEY,
          left,
          cy,
          w - 48);
      cy += 50;
    }
    if (people.kifus().size() < 2) return;
    for (Chip c : chips(g, left, cy, w - 48)) chip(g, c);
  }

  private void list(Graphics2D g, double x, double y, double w) {
    double h = LIST_HEAD + Math.max(1, found.size()) * ROW + 8.0;
    ProgressStyle.card(g, x, y, w, h, ProgressStyle.CARD);
    listTop = y + LIST_HEAD;
    if (joining != null) {
      String cancel = texts.get("cancel");
      double cw = buttonWidth(g, cancel);
      ProgressStyle.fitted(
          g,
          texts.format("people.alsoIs", joining.name()),
          true,
          ProgressStyle.HEAD - 2,
          ProgressStyle.HONEY,
          x + 24,
          y + 38,
          w - 68 - cw);
      button(
          g,
          cancel,
          x + w - 24 - cw,
          y + 9,
          false,
          () -> {
            joining = null;
            repaint();
          });
    } else {
      List<String> orders =
          java.util.Arrays.stream(ProgressPeople.Sort.values())
              .map(s -> texts.get("people.sort." + s.name().toLowerCase(Locale.ROOT)))
              .toList();
      tabs(
          g,
          orders,
          people.sort(),
          x + w - 24,
          y + 38,
          i -> {
            order = ProgressPeople.Sort.values()[i];
            people = people.in(order);
            desk.sort(order);
            search();
          });
      double sorts = tabsWidth(g, orders);
      double cw =
          ProgressStyle.fitted(
              g,
              found.size() == 1
                  ? texts.get("people.one")
                  : texts.format("people.count", texts.count(found.size())),
              true,
              ProgressStyle.HEAD - 2,
              ProgressStyle.TEXT,
              x + 24,
              y + 38,
              w - 90 - sorts);
      String names = texts.get("people.names");
      double nx = x + 24 + cw + 24;
      double nw = ProgressStyle.width(g, names, true, ProgressStyle.BODY);
      if (nx + nw + 30 < x + w - 24 - sorts) {
        ProgressStyle.text(
            g,
            names,
            true,
            ProgressStyle.BODY,
            over(nx - 8, y + 12, nw + 16, 40) ? ProgressStyle.JADE : ProgressStyle.UP,
            nx,
            y + 38);
        zone(nx - 8, y + 12, nw + 16, 40, desk::editNames);
      }
    }
    if (found.isEmpty()) {
      boolean none = people.all().isEmpty();
      ProgressStyle.fitted(
          g,
          texts.get(none ? "people.empty" : "people.noMatch"),
          false,
          ProgressStyle.BODY,
          ProgressStyle.MUTED,
          x + 24,
          listTop + 34,
          w - 48);
      return;
    }
    Rectangle seen = getVisibleRect();
    if (seen.isEmpty()) seen = new Rectangle(0, 0, getWidth(), getHeight());
    int first = (int) Math.max(0, (seen.y - listTop) / ROW);
    int last = (int) Math.min(found.size() - 1, (seen.y + seen.height - listTop) / ROW);
    for (int i = first; i <= last; i++) row(g, found.get(i), i, x, listTop + i * ROW, w);
  }

  private void row(Graphics2D g, ProgressPeople.Person p, int i, double x, double y, double w) {
    boolean me = p.id().equals(people.me());
    boolean over = over(x, y, w, ROW);
    if (me || over) {
      g.setColor(ProgressStyle.RAISED);
      g.fill(new RoundRectangle2D.Double(x + 8, y + 2, w - 16, ROW - 4, 20, 20));
    } else if (i > 0) {
      g.setColor(ProgressStyle.TRACK);
      g.setStroke(new java.awt.BasicStroke(1.2f));
      g.draw(new Line2D.Double(x + 24, y, x + w - 24, y));
    }
    double base = y + ROW / 2.0 + 7;
    double games = 118;
    double level = 190;
    // on a narrow page the name needs the room of the line
    double spark = w < 760 ? 12 : 150;
    double right = x + w - 24;
    double sx = right - games - level - spark;
    String rank = p.rated() == null ? "" : p.rated().declared();
    double nx = x + 24 + CREST + 12;
    Houses.Member member = people.houses().member(p.id());
    if (member != null) {
      double top = y + (ROW - CREST * HouseCrest.TALL) / 2;
      HouseCrest.beside(g, people.houses(), member, x + 22, top, CREST);
    }
    double nameRoom = sx - 30 - nx;
    double rankRoom =
        rank.isEmpty()
            ? 0
            : Math.min(110, ProgressStyle.width(g, rank, false, ProgressStyle.BODY) + 12);
    double nw =
        ProgressStyle.fitted(
            g,
            p.name(),
            true,
            20,
            me ? ProgressStyle.UP : ProgressStyle.TEXT,
            nx,
            base,
            nameRoom - rankRoom);
    if (rankRoom > 0) {
      ProgressStyle.fitted(
          g, rank, false, ProgressStyle.BODY, ProgressStyle.MUTED, nx + nw + 12, base, rankRoom);
    }
    if (p.rated() != null) {
      SkillTrack track = people.tracks().get(p.id());
      if (spark > 100 && track != null && p.rated().games().size() >= ProgressPlayerPage.FEW) {
        double[] v = recent(track);
        ProgressGraphsPage.spark(
            g,
            v,
            sx,
            y + 15,
            spark - 30,
            ROW - 30,
            1.2,
            me ? ProgressStyle.UP : ProgressStyle.BLUE);
      }
      double lx = sx + spark + 92;
      ProgressStyle.right(g, texts.level(p.level()), true, 20, ProgressStyle.TEXT, lx, base);
      ProgressStyle.text(
          g,
          "\u00B1 " + ProgressTexts.one(p.rated().margin()),
          false,
          ProgressStyle.BODY,
          ProgressStyle.MUTED,
          lx + 14,
          base);
    } else {
      ProgressStyle.fitted(
          g,
          texts.get("people.ungraded"),
          false,
          ProgressStyle.BODY,
          ProgressStyle.MUTED,
          sx,
          base,
          spark + level - 20);
    }
    ProgressStyle.right(
        g, texts.games(p.games()), false, ProgressStyle.BODY, ProgressStyle.MUTED, right, base);
    zone(x, y, w, ROW, () -> chosen(p));
  }

  /** The last stretch of a level, enough for a small line. */
  private static double[] recent(SkillTrack track) {
    List<SkillTrack.Point> points = track.points();
    int from = Math.max(0, points.size() - 40);
    return points.subList(from, points.size()).stream()
        .mapToDouble(SkillTrack.Point::hindsight)
        .toArray();
  }

  private void chosen(ProgressPeople.Person p) {
    if (joining == null) {
      host.player(p.id());
      return;
    }
    if (p.id().equals(joining.id())) return;
    ProgressPeople.Person one = joining;
    joining = null;
    // shown under the name with the most games; the list of names changes it
    boolean first = one.games() >= p.games();
    desk.join(first ? one.name() : p.name(), first ? p.name() : one.name());
  }
}
