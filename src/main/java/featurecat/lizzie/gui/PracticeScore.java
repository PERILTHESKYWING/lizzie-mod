package featurecat.lizzie.gui;

import java.awt.Dimension;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.JPanel;
import javax.swing.Timer;

/** Where a score is said: who is ahead as a stone, and by how much, in large figures. */
final class PracticeScore extends JPanel {
  private static final int HIGHEST = 300;

  private final StudyStoneButton black;
  private final StudyStoneButton white;
  private final StudyText figure = new StudyText("", StudyUi.HUGE, true, StudyUi.TEXT).oneLine();
  private final StudyButton less = StudyButton.plain("\u2212", () -> {});
  private final StudyButton more = StudyButton.plain("+", () -> {});
  private boolean blackAhead = true;
  private double half;
  private int whole;
  private String typed = "";

  PracticeScore() {
    setOpaque(false);
    setLayout(null);
    black = new StudyStoneButton(true, StudyTexts.get("Study.black"), () -> ahead(true)).withWord();
    white =
        new StudyStoneButton(false, StudyTexts.get("Study.white"), () -> ahead(false)).withWord();
    add(black);
    add(white);
    add(figure);
    add(less);
    add(more);
    repeats(less, -1);
    repeats(more, 1);
    addMouseWheelListener(event -> step(event.getWheelRotation() < 0 ? 1 : -1));
    redraw();
  }

  /** Starts anew; the figure has a half point when the komi has one. */
  void start(double komi) {
    half = komi == Math.rint(komi) ? 0 : 0.5;
    whole = 0;
    typed = "";
    blackAhead = true;
    redraw();
  }

  /** Black's lead, negative when White is ahead. */
  double score() {
    double by = whole + half;
    return blackAhead ? by : -by;
  }

  void set(double score) {
    blackAhead = score >= 0;
    whole = (int) Math.floor(Math.abs(score));
    redraw();
  }

  private void ahead(boolean isBlack) {
    blackAhead = isBlack;
    redraw();
  }

  /** One point towards the side that is ahead, or back; past zero the other side is ahead. */
  void step(int by) {
    typed = "";
    whole += by;
    if (whole < 0) {
      whole = half > 0 ? 0 : 1;
      blackAhead = !blackAhead;
    }
    whole = Math.min(whole, HIGHEST);
    redraw();
  }

  private void repeats(StudyButton button, int by) {
    Timer again = new Timer(70, event -> step(by));
    again.setInitialDelay(380);
    button.addMouseListener(
        new MouseAdapter() {
          @Override
          public void mousePressed(MouseEvent event) {
            step(by);
            again.restart();
          }

          @Override
          public void mouseReleased(MouseEvent event) {
            again.stop();
          }

          @Override
          public void mouseExited(MouseEvent event) {
            again.stop();
          }
        });
  }

  /** Digits write the figure, B and W say who is ahead, and the arrows go step by step. */
  boolean typed(KeyEvent event) {
    int key = event.getKeyCode();
    char c = event.getKeyChar();
    if (c >= '0' && c <= '9') {
      typed = (typed + c).length() > 3 ? String.valueOf(c) : typed + c;
      whole = Math.min(HIGHEST, Integer.parseInt(typed));
      redraw();
      return true;
    }
    switch (key) {
      case KeyEvent.VK_BACK_SPACE -> {
        typed = typed.isEmpty() ? "" : typed.substring(0, typed.length() - 1);
        whole = typed.isEmpty() ? 0 : Integer.parseInt(typed);
        redraw();
      }
      case KeyEvent.VK_UP, KeyEvent.VK_RIGHT -> step(1);
      case KeyEvent.VK_DOWN, KeyEvent.VK_LEFT -> step(-1);
      case KeyEvent.VK_B -> ahead(true);
      case KeyEvent.VK_W -> ahead(false);
      default -> {
        return false;
      }
    }
    return true;
  }

  private void redraw() {
    black.setChosen(blackAhead);
    white.setChosen(!blackAhead);
    figure.setText(CountDrill.number(whole + half));
    revalidate();
    repaint();
  }

  @Override
  public Dimension getPreferredSize() {
    return new Dimension(300, 122);
  }

  @Override
  public void doLayout() {
    int half = (getWidth() - 6) / 2;
    black.setBounds(0, 0, half, 48);
    white.setBounds(half + 6, 0, half, 48);
    int button = 52;
    Dimension size = figure.getPreferredSize();
    figure.setBounds(4, 58, Math.max(size.width, 10), size.height);
    more.setBounds(getWidth() - button, 64, button, 48);
    less.setBounds(getWidth() - 2 * button - 6, 64, button, 48);
  }
}
