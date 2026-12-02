package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import featurecat.lizzie.explorer.GoRatings;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JList;
import org.junit.jupiter.api.Test;

class TopPlayersDialogTest {
  private static List<GoRatings.Player> ranking(int n) {
    List<GoRatings.Player> players = new ArrayList<>();
    for (int i = 1; i <= n; i++) {
      players.add(new GoRatings.Player(i, "" + i, "棋手" + i, "Player " + i, "cn", 4000 - i));
    }
    players.set(1, new GoRatings.Player(2, "2", "李志賢(男)", "Lee Jihyun (m)", "kr", 3998));
    return players;
  }

  private static TopPlayersDialog dialog() {
    return new TopPlayersDialog(
        key -> key,
        () -> {
          throw new AssertionError("not loaded in this test");
        });
  }

  @Test
  void theTopThirtyAreTickedOnceTheRankingIsLoaded() {
    TopPlayersDialog d = dialog();
    d.loaded(ranking(40));
    List<String> chosen = d.chosen();
    assertEquals(TopPlayersDialog.DEFAULT_TOP, chosen.size());
    assertEquals(List.of("棋手1", "李志賢", "棋手3"), chosen.subList(0, 3));
  }

  @Test
  void tickTheTopAndClear() {
    TopPlayersDialog d = dialog();
    d.loaded(ranking(40));
    d.tickTop(2);
    assertEquals(List.of("棋手1", "李志賢"), d.chosen());
    d.tickTop(0);
    assertEquals(List.of(), d.chosen());
  }

  @Test
  void swipingTicksTheRowsPassedOver() {
    TopPlayersDialog d = dialog();
    d.loaded(ranking(10));
    d.tickTop(0);
    JList<GoRatings.Player> list = d.rows().component();
    list.setSize(list.getPreferredSize());
    int h = list.getCellBounds(0, 0).height;
    mouse(list, MouseEvent.MOUSE_PRESSED, 3 * h + h / 2);
    mouse(list, MouseEvent.MOUSE_DRAGGED, 5 * h + h / 2);
    mouse(list, MouseEvent.MOUSE_RELEASED, 5 * h + h / 2);
    assertEquals(List.of("棋手4", "棋手5", "棋手6"), d.chosen());
  }

  @Test
  void beforeTheRankingIsLoadedNothingIsChosen() {
    TopPlayersDialog d = dialog();
    d.failed("HTTP 503");
    assertEquals(List.of(), d.chosen());
  }

  @Test
  void rowsShowRankNamesCountryAndElo() {
    assertEquals(
        "1.  申眞諝   Shin Jinseo   KR   3906",
        TopPlayersDialog.label(new GoRatings.Player(1, "1313", "申眞諝", "Shin Jinseo", "kr", 3906)));
  }

  private static void mouse(JList<?> list, int id, int y) {
    MouseEvent e =
        new MouseEvent(
            list, id, 0L, MouseEvent.BUTTON1_DOWN_MASK, 5, y, 5, y, 1, false, MouseEvent.BUTTON1);
    for (java.awt.event.MouseListener l : list.getMouseListeners()) {
      if (!l.getClass().getName().startsWith("featurecat")) continue; // not the look and feel's
      if (id == MouseEvent.MOUSE_PRESSED) l.mousePressed(e);
      if (id == MouseEvent.MOUSE_RELEASED) l.mouseReleased(e);
    }
    if (id == MouseEvent.MOUSE_DRAGGED) {
      for (java.awt.event.MouseMotionListener l : list.getMouseMotionListeners()) {
        if (l.getClass().getName().startsWith("featurecat")) l.mouseDragged(e);
      }
    }
  }
}
