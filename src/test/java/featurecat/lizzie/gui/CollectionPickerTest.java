package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import featurecat.lizzie.explorer.OpeningDatabase;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import javax.swing.JList;
import org.junit.jupiter.api.Test;

class CollectionPickerTest {
  @Test
  void swipingDownTheListTicksEveryCollectionPassedInOneChange() throws Exception {
    List<OpeningDatabase.Collection> collections =
        List.of(
            new OpeningDatabase.Collection(1, "A", 10),
            new OpeningDatabase.Collection(2, "B", 20),
            new OpeningDatabase.Collection(3, "C", 30),
            new OpeningDatabase.Collection(4, "D", 40));
    List<Set<Integer>> reported = new ArrayList<>();
    CollectionPicker picker =
        new CollectionPicker(
            collections,
            Set.of(),
            key -> key,
            new CollectionPicker.Listener() {
              @Override
              public void selected(Set<Integer> ids) {
                reported.add(ids);
              }

              @Override
              public void combine(List<OpeningDatabase.Collection> chosen) {}
            });
    java.lang.reflect.Field f = CollectionPicker.class.getDeclaredField("rows");
    f.setAccessible(true);
    @SuppressWarnings("unchecked")
    JList<OpeningDatabase.Collection> list =
        ((SwipeTickList<OpeningDatabase.Collection>) f.get(picker)).component();
    list.setSize(list.getPreferredSize());
    int h = list.getCellBounds(0, 0).height;
    mouse(list, MouseEvent.MOUSE_PRESSED, h / 2);
    mouse(list, MouseEvent.MOUSE_DRAGGED, h + h / 2);
    mouse(list, MouseEvent.MOUSE_DRAGGED, 2 * h + h / 2);
    mouse(list, MouseEvent.MOUSE_RELEASED, 2 * h + h / 2);
    assertEquals(List.of(Set.of(1, 2, 3)), reported);
  }

  @Test
  void allCollectionsUnticksEveryCollection() throws Exception {
    List<Set<Integer>> reported = new ArrayList<>();
    CollectionPicker picker =
        new CollectionPicker(
            List.of(
                new OpeningDatabase.Collection(1, "A", 10),
                new OpeningDatabase.Collection(2, "B", 20)),
            Set.of(1, 2),
            key -> key,
            new CollectionPicker.Listener() {
              @Override
              public void selected(Set<Integer> ids) {
                reported.add(ids);
              }

              @Override
              public void combine(List<OpeningDatabase.Collection> chosen) {}
            });
    java.lang.reflect.Field f = CollectionPicker.class.getDeclaredField("all");
    f.setAccessible(true);
    ((javax.swing.JCheckBox) f.get(picker)).doClick(0);
    assertEquals(List.of(Set.of()), reported);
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
