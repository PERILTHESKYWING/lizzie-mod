package featurecat.lizzie.gui;

import featurecat.lizzie.boss.BoardFight;
import featurecat.lizzie.boss.Boss;
import featurecat.lizzie.boss.Earned;
import featurecat.lizzie.boss.Event;
import featurecat.lizzie.boss.Fight;
import featurecat.lizzie.boss.Grade;
import featurecat.lizzie.boss.TailFight;
import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.util.List;
import javax.swing.JComponent;

/**
 * The card of a fight, solid green lacquer: who it is, how it stands in one large number and a bar,
 * one line of words, and the few buttons.
 */
final class BossCard extends JComponent {
  /** What the buttons do. */
  interface Hands {
    void back();

    void pass();

    void leave();
  }

  /** A button under the result of a fight. */
  record Choice(String words, Runnable press) {}

  /** The time from one stone to the next. */
  private static final int EARN = 420;

  private final Hands hands;
  private final BossKeys keys = new BossKeys(this);
  private final StudyMotion motion = new StudyMotion();
  private Fight fight;
  private String line = "";
  private Color tone = XianjingStyle.PAPER;

  /** Where the number stands, on its way to where it is. */
  private double shown = Double.NaN;

  /** What the boss left open, in the measure of the fight. */
  private double open;

  private boolean looking;
  private boolean slim;
  private Runnable retry;

  /** What came of the fight; "" while it goes on. */
  private String result = "";

  private List<Choice> choices = List.of();

  /** The stones of a won fight, and how many of them are there already. */
  private List<Earned> earned = List.of();

  private double there;

  BossCard(Hands hands) {
    this.hands = hands;
  }

  void slim(boolean slim) {
    this.slim = slim;
  }

  /** A new fight: the line says what it is about. */
  void meet(Fight next) {
    fight = next;
    result = "";
    earned = List.of();
    choices = List.of();
    open = 0;
    looking = false;
    retry = null;
    shown = Double.NaN;
    String job = "";
    if (next instanceof TailFight) job = BossWords.job(next.boss(), 0, 0);
    if (next instanceof BoardFight b) {
      shown = b.bar();
      double lead = Double.isNaN(shown) ? 0 : shown;
      job = BossWords.job(next.boss(), b.challenge().group(next.position()).size(), lead);
    }
    say(job, XianjingStyle.PAPER);
  }

  void say(String words, Color colour) {
    line = words;
    tone = colour;
    repaint();
  }

  /** One more sentence after what was said. */
  void also(String words) {
    say((line + " " + words).trim(), tone);
  }

  /** The words on show, for tests. */
  String line() {
    return line;
  }

  /** KataGo looks at the player's move. */
  void looking() {
    looking = true;
    repaint();
  }

  void turn(Fight of) {
    looking = false;
    repaint();
  }

  /** The player looks at the board: what was said about the last move has been read. */
  void hush() {
    repaint();
  }

  /**
   * The fight is over.
   *
   * @param result in a few large words
   * @param line one line more, or ""
   * @param choices what to do now, the best one first
   */
  void result(String result, String line, List<Choice> choices) {
    this.result = result;
    this.choices = List.copyOf(choices);
    looking = false;
    retry = null;
    say(line, XianjingStyle.PAPER);
  }

  /**
   * The stones of a won fight come down one after the other, each with what it is for.
   *
   * @param click the sound of a stone
   */
  void earn(List<Earned> stones, Runnable click) {
    earned = List.copyOf(stones);
    there = 0;
    motion.play(
        EARN * earned.size(),
        t -> {
          double now = t * earned.size();
          for (int i = (int) there; i < (int) now; i++) if (earned.get(i).got()) click.run();
          there = now;
          repaint();
        });
  }

  /** What the boss's last move left for the player to take. */
  void open(Fight of, double open) {
    this.open = open;
    if (Double.isNaN(shown) && of instanceof BoardFight b) {
      shown = b.bar();
      if (b.turns().isEmpty()) {
        say(
            BossWords.job(of.boss(), b.challenge().group(of.position()).size(), shown),
            XianjingStyle.PAPER);
      }
    }
    if (open > 0) say(StudyTexts.get("Boss.open"), XianjingStyle.BRASS);
    repaint();
  }

  void blow(Fight of, Event.Blow what, double from) {
    looking = false;
    open = 0;
    int hold = of instanceof BoardFight b ? b.toHold() : 0;
    String words = BossWords.blow(of.boss(), what, hold);
    Grade grade = what.turn().grade();
    if (!words.isEmpty()) {
      say(
          words,
          grade == Grade.ONLY
              ? XianjingStyle.BRASS
              : hold > 0 || what.to() >= what.from() ? XianjingStyle.CELADON : XianjingStyle.SEAL);
    }
    double start = Double.isNaN(from) ? what.from() : from;
    motion.play(
        460,
        t -> {
          shown = start + (what.to() - start) * StudyMotion.settle(t);
          repaint();
        });
  }

  /** The player has something to look at, and says when they are ready. */
  void goOn(Runnable next) {
    choices =
        List.of(
            new Choice(
                StudyTexts.get("Boss.goOn"),
                () -> {
                  choices = List.of();
                  next.run();
                }),
            new Choice(StudyTexts.get("Boss.leave"), hands::leave));
    repaint();
  }

  void stage(Fight of, int stage) {
    // In a fight for a group the blow itself has said how many moves are left.
    if (!of.boss().isLife()) say(BossWords.stage(stage), XianjingStyle.CELADON);
  }

  void failed(Throwable why, Runnable again) {
    looking = false;
    retry = again;
    String words = why.getMessage();
    say(words == null ? StudyTexts.get("Boss.failed") : words, XianjingStyle.SEAL);
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    keys.begin();
    if (fight == null) return;
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      StudyUi.smooth(g);
      g.setColor(XianjingStyle.LACQUER);
      if (slim) g.fillRect(0, 0, getWidth(), getHeight());
      else g.fill(new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), 20, 20));
      if (slim) paintSlim(g);
      else paintWide(g);
    } finally {
      g.dispose();
    }
  }

  private void paintWide(Graphics2D g) {
    int pad = 28;
    int width = getWidth() - 2 * pad;
    int foot = getHeight() - 28 - 46;
    // In a small window everything moves up a little, so that the words have their two lines.
    boolean low = getHeight() < 330;
    int first = low ? 34 : 40;
    write(g, BossWords.name(fight), true, 24, XianjingStyle.PAPER, pad, first);
    if (!result.isEmpty()) {
      int big = fitting(g, result, low ? 36 : 44, width);
      int at = low ? 78 : 96;
      write(g, result, true, big, XianjingStyle.PAPER, pad, at);
      if (earned.isEmpty()) paintLine(g, pad, at + (low ? 36 : 50), width, low ? 20 : 22);
      else paintEarned(g, pad, at + (low ? 14 : 26), foot - 12, low ? 32 : 44, low ? 19 : 23);
    } else {
      int at = low ? 86 : 108;
      paintNumber(g, pad, at, low ? 46 : 58, 20);
      paintHeld(g, pad + width, first - 8, 18);
      paintBar(g, pad, at + (low ? 14 : 20), width, 14);
      paintLine(g, pad, at + (low ? 56 : 76), width, low ? 20 : 24);
    }
    int y = foot;
    if (!choices.isEmpty()) {
      choose(g, pad, y, width, 46, 18);
      return;
    }
    int x = pad;
    if (retry != null) x += key(g, StudyTexts.get("Boss.again"), x, y, 46, this::again) + 12;
    if (fight.canGoBack()) {
      x += key(g, StudyTexts.get("Boss.back"), x, y, 46, hands::back) + 12;
    }
    if (canPass()) x += key(g, StudyTexts.get("Boss.pass"), x, y, 46, hands::pass) + 12;
    key(g, StudyTexts.get("Boss.leave"), x, y, 46, hands::leave);
  }

  /** The large number and, next to it, what it counts. */
  private void paintNumber(Graphics2D g, int x, int y, int size, int small) {
    String number = number();
    write(g, number, true, size, XianjingStyle.PAPER, x, y);
    String about = BossWords.about(fight.boss(), measure());
    if (number.isEmpty() || about.isEmpty()) return;
    double after = x + width(g, number, true, size) + small * 0.6;
    write(g, about, false, small, XianjingStyle.PAPER_SOFT, after, y);
  }

  private void paintSlim(Graphics2D g) {
    int pad = 14;
    int width = getWidth() - 2 * pad;
    boolean low = getHeight() < 170;
    int high = low ? 40 : 44;
    int y = getHeight() - high - (low ? 6 : 10);
    if (!result.isEmpty()) {
      int at = low ? 30 : 38;
      write(g, result, true, fitting(g, result, low ? 26 : 30, width), XianjingStyle.PAPER, pad, at);
      if (earned.isEmpty()) paintLine(g, pad, at + (low ? 23 : 28), width, low ? 15 : 17);
      else paintEarned(g, pad, at + (low ? 6 : 12), y - 8, 31, 17);
    } else {
      int at = low ? 28 : 36;
      paintNumber(g, pad, at, low ? 27 : 32, 16);
      paintHeld(g, pad + width, at - 8, 13);
      paintBar(g, pad, at + (low ? 7 : 10), width, 10);
      paintLine(g, pad, at + (low ? 36 : 44), width, low ? 16 : 18);
    }
    if (!choices.isEmpty()) {
      choose(g, pad, y, width, high, 16);
      return;
    }
    int x = pad;
    if (retry != null) x += key(g, StudyTexts.get("Boss.again"), x, y, high, this::again) + 8;
    if (fight.canGoBack()) x += key(g, StudyTexts.get("Boss.back"), x, y, high, hands::back) + 8;
    if (canPass()) x += key(g, StudyTexts.get("Boss.pass"), x, y, high, hands::pass) + 8;
    key(g, StudyTexts.get("Boss.leave"), x, y, high, hands::leave);
  }

  private double measure() {
    return fight instanceof TailFight tails ? tails.tails() : shown;
  }

  private String number() {
    return BossWords.measure(fight.boss(), measure());
  }

  private void again() {
    Runnable again = retry;
    retry = null;
    say("", XianjingStyle.PAPER);
    if (again != null) again.run();
  }

  private boolean canPass() {
    return fight.boss() == Boss.MONKEY || fight.boss() == Boss.IMMORTAL;
  }

  /**
   * The bar says what the number says: the life of the Dragon, which goes down, or what the player
   * has, which goes up. Golden is what the boss has left open.
   */
  private void paintBar(Graphics2D g, double x, double y, double width, double height) {
    if (fight instanceof TailFight tails) {
      paintTails(g, tails, x, y, width, height);
      return;
    }
    if (Double.isNaN(shown)) return;
    boolean theirs = fight.boss() == Boss.DRAGON;
    double share = share(shown);
    double then = share(shown + Math.max(0, open));
    g.setColor(new Color(28, 41, 35));
    fill(g, x, y, width, height);
    if (open > 0 && then > share) {
      g.setColor(XianjingStyle.BRASS);
      fill(g, x, y, width * then, height);
    }
    g.setColor(theirs ? XianjingStyle.SEAL : XianjingStyle.CELADON);
    fill(g, x, y, width * share, height);
    if (open > 0 && then < share) {
      g.setColor(XianjingStyle.BRASS);
      g.fill(
          new java.awt.geom.Rectangle2D.Double(
              x + width * then, y, width * (share - then) - height / 2, height));
    }
    // Where it is won: ahead, or a group that lives or is dead.
    double goal = x + width * share(((BoardFight) fight).goal());
    g.setColor(XianjingStyle.BRASS);
    g.fill(new java.awt.geom.Rectangle2D.Double(goal - 1, y - 4, 2, height + 8));
    if (looking) {
      g.setColor(XianjingStyle.PAPER_SOFT);
      double dot = height * 0.6;
      for (int i = 0; i < 3; i++) {
        g.fill(
            new Ellipse2D.Double(
                x + width - (3 - i) * dot * 1.8, y + (height - dot) / 2, dot, dot));
      }
    }
  }

  /**
   * In a fight for a group: a stone for each move in a row it has to stay as the player wants it,
   * light when it is behind them.
   */
  private void paintHeld(Graphics2D g, double right, double middle, double stone) {
    if (!(fight instanceof BoardFight b) || b.hold() < 2 || b.held() == 0) return;
    double step = stone * 1.35;
    for (int i = 0; i < b.hold(); i++) {
      g.setColor(i < b.held() ? XianjingStyle.PAPER : new Color(28, 41, 35));
      double x = right - (b.hold() - i) * step + (step - stone);
      g.fill(new Ellipse2D.Double(x, middle - stone / 2, stone, stone));
    }
  }

  /**
   * The stones with their words below each other, or without words side by side where that is all
   * there is room for.
   */
  private void paintEarned(Graphics2D g, double x, double top, double bottom, double row, int size) {
    boolean below = bottom - top >= row * earned.size();
    double stone = row * 0.62;
    for (int i = 0; i < earned.size(); i++) {
      Earned one = earned.get(i);
      double down = StudyMotion.settle(StudyMotion.part(there, i, i + 1));
      double left = below ? x : x + i * stone * 1.5;
      double middle = below ? top + row * (i + 0.5) : top + row / 2;
      g.setColor(new Color(28, 41, 35));
      g.fill(new Ellipse2D.Double(left, middle - stone / 2, stone, stone));
      if (one.got() && down > 0) {
        double large = stone * (1.5 - 0.5 * down);
        g.setColor(StudyUi.alpha(XianjingStyle.PAPER, Math.min(1, down * 1.6)));
        g.fill(
            new Ellipse2D.Double(
                left + (stone - large) / 2, middle - large / 2, large, large));
      }
      if (!below) continue;
      String words = BossWords.earned(one.feat());
      Color ink = one.got() ? XianjingStyle.PAPER : XianjingStyle.PAPER_SOFT;
      g.setFont(StudyUi.font(words, false, size));
      g.setColor(ink);
      g.drawString(
          words,
          (float) (left + stone + size * 0.6),
          StudyUi.baseline(g.getFontMetrics(), (float) middle));
    }
  }

  private static void fill(Graphics2D g, double x, double y, double width, double height) {
    g.fill(
        new RoundRectangle2D.Double(x, y, Math.max(height, width), height, height, height));
  }

  /** A piece for each tail that is left, and a stone for each time the player may still miss. */
  private static void paintTails(
      Graphics2D g, TailFight fight, double x, double y, double width, double height) {
    double stone = height * 1.5;
    double room = width - (TailFight.MISSES + 1) * stone * 1.25 - stone;
    double gap = 5;
    double piece = (room - (TailFight.TAILS - 1) * gap) / TailFight.TAILS;
    for (int i = 0; i < TailFight.TAILS; i++) {
      g.setColor(i < fight.tails() ? XianjingStyle.BRASS : new Color(28, 41, 35));
      g.fill(new RoundRectangle2D.Double(x + i * (piece + gap), y, piece, height, height, height));
    }
    int misses = fight.misses().size();
    for (int i = 0; i <= TailFight.MISSES; i++) {
      double left = x + width - (TailFight.MISSES + 1 - i) * stone * 1.25 + stone * 0.25;
      Ellipse2D circle = new Ellipse2D.Double(left, y + (height - stone) / 2, stone, stone);
      g.setColor(i < misses ? new Color(28, 41, 35) : XianjingStyle.PAPER);
      g.fill(circle);
    }
  }

  /** The bar's share for a measure: life as it is, a lead from 20 behind to 20 ahead. */
  private double share(double measure) {
    double share = fight.boss().isLife() ? measure : 0.5 + measure / 40;
    if (fight.boss() == Boss.DRAGON) share = 1 - share;
    return Math.max(0.02, Math.min(1, share));
  }

  private void paintLine(Graphics2D g, double x, double y, int width, int size) {
    if (line.isEmpty()) return;
    g.setFont(StudyUi.font(line, false, size));
    FontMetrics metrics = g.getFontMetrics();
    g.setColor(tone);
    double at = y;
    for (String part : StudyUi.wrap(metrics, line, width)) {
      g.drawString(part, (float) x, (float) at);
      at += size * 1.3;
    }
  }

  /** The choices after a fight: side by side, as wide as their words need. */
  private void choose(Graphics2D g, int x, int y, int width, int height, int size) {
    int needed = -10;
    for (Choice choice : choices) needed += BossKeys.width(g, choice.words(), size) + 10;
    int text = needed > width ? size - 2 : size;
    int at = x;
    for (Choice choice : choices) {
      at += keys.put(g, choice.words(), at, y, height, text, at == x, choice.press()) + 10;
    }
  }

  private static int fitting(Graphics2D g, String words, int size, int width) {
    int fits = size;
    while (fits > 20 && width(g, words, true, fits) > width) fits -= 2;
    return fits;
  }

  private int key(Graphics2D g, String words, int x, int y, int height, Runnable press) {
    return keys.put(g, words, x, y, height, slim ? 16 : 18, false, press);
  }

  private static double width(Graphics2D g, String words, boolean strong, int size) {
    return g.getFontMetrics(StudyUi.font(words, strong, size)).stringWidth(words);
  }

  private static void write(
      Graphics2D g, String words, boolean strong, int size, Color colour, double x, double y) {
    g.setFont(StudyUi.font(words, strong, size));
    g.setColor(colour);
    g.drawString(words, (float) x, (float) y);
  }
}
