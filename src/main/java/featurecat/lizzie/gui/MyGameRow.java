package featurecat.lizzie.gui;

import featurecat.lizzie.mygames.MyGame;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.time.LocalDate;
import java.time.format.FormatStyle;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * One of the player's own games in the list: the stone they had, who it was against, and how it
 * went. One not looked at yet has a mark at its end.
 */
final class MyGameRow extends StudyPart {
  private static final int HEIGHT = 66;
  private static final int LEFT = 42;

  private MyGame game;
  private double progress;
  private boolean chosen;
  private String line = "";
  private boolean hover;

  /**
   * @param clicked gets the game when it is ready to be looked at
   */
  MyGameRow(Consumer<MyGame> clicked) {
    addMouseListener(
        new MouseAdapter() {
          @Override
          public void mousePressed(MouseEvent event) {
            if (event.getButton() == MouseEvent.BUTTON1 && isReady()) clicked.accept(game);
          }

          @Override
          public void mouseEntered(MouseEvent event) {
            hover = isReady();
            repaint();
          }

          @Override
          public void mouseExited(MouseEvent event) {
            hover = false;
            repaint();
          }
        });
  }

  /**
   * Shows {@code game} as it is now. The row stays the same one while its game is analysed, so that
   * a finger on the list does not lose what it is about to press.
   *
   * @param progress the share that is analysed while it is searched, or -1
   */
  MyGameRow show(MyGame game, double progress, boolean chosen, LocalDate today) {
    this.game = game;
    this.progress = progress;
    this.chosen = chosen;
    line = line(game, progress, today);
    describe(
        game.opponent() + " " + line + (isNew() ? "  " + StudyTexts.get("Study.fox.new") : ""));
    if (isReady()) setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    repaint();
    return this;
  }

  private boolean isReady() {
    return game.state() == MyGame.State.READY;
  }

  /** Analysed, and not looked at yet. */
  private boolean isNew() {
    return isReady() && !game.opened();
  }

  /** What is said about the game under its opponent's name. */
  static String line(MyGame game, double progress, LocalDate today) {
    String result = StudyTexts.get("Study.fox." + game.result().name().toLowerCase(Locale.ROOT));
    String state =
        game.state() == MyGame.State.READY
            ? mistakes(game.mistakes().size())
            : progress < 0
                ? StudyTexts.get("Study.fox.waiting")
                : StudyTexts.get("Study.fox.analysing", (int) Math.floor(100 * progress));
    String date = date(game.date(), today);
    return result + "  \u00b7  " + state + (date.isEmpty() ? "" : "  \u00b7  " + date);
  }

  static String mistakes(int count) {
    if (count == 0) return StudyTexts.get("Study.fox.noMistakes");
    return count == 1
        ? StudyTexts.get("Study.fox.oneMistake")
        : StudyTexts.get("Study.fox.mistakes", count);
  }

  /** The button that starts a round on the biggest mistakes of a game that has some. */
  static String replay(MyGame game) {
    int round = game.biggest().size();
    if (round == 1) return StudyTexts.get("Study.fox.grillOne");
    boolean all = round == game.mistakes().size();
    return StudyTexts.get(all ? "Study.fox.grillAll" : "Study.fox.grill", round);
  }

  private static String date(LocalDate date, LocalDate today) {
    if (date == null) return "";
    if (date.equals(today)) return StudyTexts.get("Study.fox.today");
    if (date.equals(today.minusDays(1))) return StudyTexts.get("Study.fox.yesterday");
    return StudyTexts.day(date, FormatStyle.MEDIUM, date.getYear() != today.getYear());
  }

  @Override
  public Dimension getPreferredSize() {
    return new Dimension(300, HEIGHT);
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      StudyUi.smooth(g);
      if (chosen || hover) {
        g.setColor(StudyUi.RAISED);
        g.fillRoundRect(0, 0, getWidth(), getHeight(), StudyUi.ARC, StudyUi.ARC);
      }
      g.setColor(game.black() ? StudyStoneButton.BLACK_STONE : StudyStoneButton.WHITE_STONE);
      g.fill(new Ellipse2D.Double(10, HEIGHT / 2.0 - 10, 20, 20));
      if (game.black()) {
        g.setColor(StudyUi.MUTED);
        g.draw(new Ellipse2D.Double(10, HEIGHT / 2.0 - 10, 20, 20));
      }
      String fresh = isNew() ? StudyTexts.get("Study.fox.new") : "";
      g.setFont(StudyUi.font(fresh, true, StudyUi.BODY));
      int word = fresh.isEmpty() ? 0 : g.getFontMetrics().stringWidth(fresh);
      if (word > 0) {
        g.setColor(StudyUi.WOOD);
        g.drawString(fresh, getWidth() - 12 - word, StudyUi.baseline(g.getFontMetrics(), 22));
      }
      int room = getWidth() - LEFT - 12 - (word > 0 ? word + 10 : 0);
      String name = game.opponent() + (game.rank().isEmpty() ? "" : "  " + game.rank());
      g.setFont(StudyUi.font(name, true, StudyUi.LARGE));
      FontMetrics metrics = g.getFontMetrics();
      g.setColor(isReady() ? StudyUi.TEXT : StudyUi.MUTED);
      g.drawString(StudyUi.fit(metrics, name, room), LEFT, StudyUi.baseline(metrics, 22));
      g.setFont(StudyUi.font(line, false, StudyUi.BODY));
      metrics = g.getFontMetrics();
      g.setColor(StudyUi.MUTED);
      g.drawString(
          StudyUi.fit(metrics, line, getWidth() - LEFT - 12), LEFT, StudyUi.baseline(metrics, 46));
      if (progress >= 0) {
        g.setColor(StudyUi.LINE);
        g.fillRect(LEFT, HEIGHT - 4, getWidth() - LEFT - 12, 2);
        g.setColor(StudyUi.WOOD);
        g.fillRect(LEFT, HEIGHT - 4, (int) ((getWidth() - LEFT - 12) * progress), 2);
      }
    } finally {
      g.dispose();
    }
  }
}
