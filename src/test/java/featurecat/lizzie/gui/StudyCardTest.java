package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.awt.Point;
import java.awt.Rectangle;
import javax.swing.JLayeredPane;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

class StudyCardTest {
  @Test
  void itStaysInItsCornerWhenTheWindowChangesItsSize() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          JLayeredPane window = new JLayeredPane();
          window.setSize(1200, 900);
          StudyCard card = new StudyCard();
          window.add(card);
          card.show(
              new Rectangle(0, 0, 1200, 860),
              "Move 90",
              "One move",
              "See",
              () -> {},
              "Later",
              () -> {});
          int x = 1200 - card.getWidth() - 18;
          int y = 860 - card.getHeight() - 18;

          window.setSize(700, 600);
          assertEquals(new Point(x - 500, y - 300), card.getLocation());

          window.setSize(1600, 1000);
          assertEquals(new Point(x + 400, y + 100), card.getLocation());
        });
  }

  @Test
  void onAPhoneItStandsInTheMiddle() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          StudyCard card = new StudyCard();
          card.show(
              new Rectangle(0, 0, 340, 600), "Move 90", "", "See", () -> {}, "Later", () -> {});
          assertEquals(5, card.getX());
          assertEquals(330, card.getWidth());
        });
  }
}
