package featurecat.lizzie.gui;

import featurecat.lizzie.boss.Boss;
import featurecat.lizzie.boss.Climb;
import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.RoundRectangle2D;
import javax.swing.JPanel;

/**
 * The card beside the mountain: who was chosen, how they fight, the position that waits, and the
 * one button that begins.
 */
final class BossPoster extends JPanel {
  private final PracticeBoard board;
  private final BossKeys keys = new BossKeys(this);
  private final Runnable fight;
  private Boss boss = Boss.DRAGON;
  private Climb climb;
  private BossArena.Start start;
  private boolean waiting;
  private boolean slim;

  BossPoster(PracticeDesk desk, Runnable fight) {
    super(null);
    this.fight = fight;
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
      else g.fill(new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), 20, 20));
      if (climb == null) return;
      if (slim) paintSlim(g);
      else paintWide(g);
    } finally {
      g.dispose();
    }
  }

  private void paintWide(Graphics2D g) {
    int pad = 28;
    int width = getWidth() - 2 * pad;
    write(g, BossWords.name(boss), true, 34, XianjingStyle.PAPER, pad, 54);
    lines(g, about(), 19, XianjingStyle.PAPER, pad, 92, width, 3);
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
    int room = getHeight() - 14 - 48 - 8 - 42;
    int size = 17;
    while (size > 14 && high(g, about(), size, width) > room) size--;
    lines(g, about(), size, XianjingStyle.PAPER, left, 42 + size, width, 9);
    if (isReady()) {
      keys.put(g, go(), new Rectangle(left, getHeight() - 14 - 48, width, 48), 19, true, fight);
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
