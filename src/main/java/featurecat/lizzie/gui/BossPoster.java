package featurecat.lizzie.gui;

import featurecat.lizzie.boss.Boss;
import featurecat.lizzie.boss.Climb;
import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.RoundRectangle2D;
import java.util.function.Consumer;
import javax.swing.JPanel;

/**
 * The card beside the mountain: who was chosen, how they fight, the position that waits, and the
 * one button that begins.
 */
final class BossPoster extends JPanel {
  private final PracticeBoard board;
  private final BossKeys keys = new BossKeys(this);
  private final BossArt art;
  private final Runnable fight;
  private final Consumer<Boss> choose;
  private Boss boss = Boss.DRAGON;
  private Climb climb;
  private BossArena.Start start;
  private boolean waiting;
  private boolean slim;

  /**
   * @param fight begins the fight that is shown
   * @param choose shows another one
   */
  BossPoster(PracticeDesk desk, BossArt art, Runnable fight, Consumer<Boss> choose) {
    super(null);
    this.art = art;
    this.fight = fight;
    this.choose = choose;
    setOpaque(false);
    board = new PracticeBoard(desk);
    add(board);
  }

  void slim(boolean slim) {
    this.slim = slim;
  }

  /**
   * @param start where the fight begins, or null when nobody knows yet
   * @param waiting whether it was begun already
   */
  void show(Boss boss, Climb climb, BossArena.Start start, boolean waiting) {
    this.boss = boss;
    this.climb = climb;
    this.start = start;
    this.waiting = waiting;
    board.setVisible(start != null);
    if (start != null) {
      board.show(start.position());
      board.last(start.last());
      board.ring(start.target(), BossStage.mark(boss));
    }
    revalidate();
    repaint();
  }

  /** Whom it shows. */
  Boss boss() {
    return boss;
  }

  /** Whether the button that begins is there. */
  boolean isReady() {
    return climb != null && climb.isOpen(boss) && start != null;
  }

  @Override
  public void doLayout() {
    if (slim) {
      int side = Math.max(60, getHeight() - 28);
      board.setBounds(14, 14, side, side);
      return;
    }
    int side = Math.max(120, Math.min(getWidth() - 56, getHeight() - 28 - 250));
    board.setBounds((getWidth() - side) / 2, 178, side, side);
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    keys.begin();
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      StudyUi.smooth(g);
      g.setColor(XianjingStyle.LACQUER);
      if (slim) g.fillRect(0, 0, getWidth(), getHeight());
      else g.fill(new RoundRectangle2D.Double(0, 0, getWidth(), tall(g), 20, 20));
      if (climb == null) return;
      if (slim) paintSlim(g);
      else paintWide(g);
    } finally {
      g.dispose();
    }
  }

  /** The summit is closed: who has to be beaten before. */
  private boolean isClosed() {
    return climb != null && !climb.isOpen(boss);
  }

  /** The card is as high as what is on it. */
  private int tall(Graphics2D g) {
    if (climb == null || start != null) return getHeight();
    int words = 92 + high(g, about(), 19, getWidth() - 56);
    return isClosed() ? words + 58 + 2 * (seat() + 26) : words + 8;
  }

  private int seat() {
    return Math.min(84, (getWidth() - 56 - 3 * 14) / 4);
  }

  /** The seven below, with the stones the player has from them, and how many are beaten. */
  private void paintSeven(Graphics2D g, int x, int y, int size, int row, int gap) {
    int i = 0;
    for (Boss each : Boss.PATH) {
      if (each == Boss.IMMORTAL) continue;
      int left = x + i % row * (size + gap);
      int top = y + i / row * (size + 26);
      int marks = climb.record(each).marks();
      boolean over = keys.area(new Rectangle(left, top, size, size), () -> choose.accept(each));
      BossFaces.face(g, art, each, left, top, size, climb.isBeaten(each) ? 0 : 0.35);
      BossFaces.edge(g, left, top, size, over ? XianjingStyle.BRASS : XianjingStyle.PAPER, 2);
      BossFaces.stones(g, marks, left + size / 2.0, top + size - 1, size / 10.0 + 1);
      i++;
    }
  }

  private String beaten() {
    long done =
        Boss.PATH.stream().filter(b -> b != Boss.IMMORTAL).filter(climb::isBeaten).count();
    return StudyTexts.get("Boss.beaten", String.valueOf(done), "7");
  }

  private void paintWide(Graphics2D g) {
    int pad = 28;
    int width = getWidth() - 2 * pad;
    write(g, BossWords.name(boss), true, 34, XianjingStyle.PAPER, pad, 54);
    lines(g, about(), 19, XianjingStyle.PAPER, pad, 92, width, 3);
    if (isClosed()) {
      int y = 92 + high(g, about(), 19, width);
      write(g, beaten(), true, 26, XianjingStyle.BRASS, pad, y + 18);
      paintSeven(g, pad, y + 42, seat(), 4, (width - 4 * seat()) / 3);
      return;
    }
    int foot = getHeight() - 28 - 54;
    String odds = odds();
    if (!odds.isEmpty()) {
      write(g, odds, false, 17, XianjingStyle.PAPER_SOFT, pad, foot - 20);
    }
    if (isReady()) keys.put(g, go(), new Rectangle(pad, foot, width, 54), 22, true, fight);
  }

  private void paintSlim(Graphics2D g) {
    int left = board.isVisible() ? board.getX() + board.getWidth() + 16 : 16;
    int width = getWidth() - left - 14;
    write(g, BossWords.name(boss), true, 25, XianjingStyle.PAPER, left, 34);
    int key = getHeight() < 150 ? 42 : 48;
    int foot = isReady() ? 12 + key + 6 : isClosed() ? 66 : 12;
    int room = getHeight() - foot - 42;
    int size = 17;
    while (size > 14 && high(g, about(), size, width) > room) size--;
    lines(g, about(), size, XianjingStyle.PAPER, left, 42 + size, width, 9);
    if (isReady()) {
      keys.put(g, go(), new Rectangle(left, getHeight() - 12 - key, width, key), 19, true, fight);
    } else if (isClosed()) {
      int face = Math.min(48, (width - 6 * 6) / 7);
      paintSeven(g, left, getHeight() - face - 16, face, 7, (width - 7 * face) / 6);
      int text = g.getFontMetrics(StudyUi.font(beaten(), true, 20)).stringWidth(beaten());
      write(g, beaten(), true, 20, XianjingStyle.BRASS, getWidth() - 16 - text, 34);
    }
  }

  private String go() {
    return StudyTexts.get(waiting ? "Boss.goOn" : "Boss.fight");
  }

  private String about() {
    if (!climb.isOpen(boss)) return StudyTexts.get("Boss.closed");
    if (start == null) return StudyTexts.get("Boss." + boss.id() + ".none");
    return BossWords.about(boss, start.from());
  }

  /** What became of others who stood here, or how often the player did. */
  private String odds() {
    Climb.Record record = climb.record(boss);
    if (record.won() == 0 && record.lost() > 0) {
      return StudyTexts.get("Boss.lost", String.valueOf(record.lost()));
    }
    if (start == null || start.chance() <= 0) return "";
    return StudyTexts.get("Boss.chance", String.valueOf(Math.round(start.chance() / 10.0)));
  }

  private static int high(Graphics2D g, String words, int size, int width) {
    FontMetrics metrics = g.getFontMetrics(StudyUi.font(words, false, size));
    return Math.round(StudyUi.wrap(metrics, words, width).size() * size * 1.35f);
  }

  private static void lines(
      Graphics2D g, String words, int size, Color colour, int x, int y, int width, int most) {
    g.setFont(StudyUi.font(words, false, size));
    FontMetrics metrics = g.getFontMetrics();
    g.setColor(colour);
    int at = y;
    int count = 0;
    for (String line : StudyUi.wrap(metrics, words, width)) {
      if (count++ == most) break;
      g.drawString(line, x, at);
      at += Math.round(size * 1.35f);
    }
  }

  private static void write(
      Graphics2D g, String words, boolean strong, int size, Color colour, int x, int y) {
    g.setFont(StudyUi.font(words, strong, size));
    g.setColor(colour);
    g.drawString(words, x, y);
  }
}
