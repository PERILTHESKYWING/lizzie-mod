package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import javax.swing.JMenu;
import javax.swing.JMenuItem;
import org.junit.jupiter.api.Test;

class FunctionSearchLockedMenuTest {
  @Test
  void anItemOfALockedMenuIsNotRunFromTheSearch() {
    // While two engines play each other the menu of the engines is greyed out, its items are not.
    JMenu engines = new JMenu("engines");
    JMenu shutdown = new JMenu("shutdown");
    JMenuItem current = new JMenuItem("current engine");
    engines.add(shutdown);
    shutdown.add(current);
    assertFalse(FunctionSearchController.isLocked(current));

    engines.setEnabled(false);
    assertTrue(FunctionSearchController.isLocked(current));

    engines.setEnabled(true);
    current.setEnabled(false);
    assertTrue(FunctionSearchController.isLocked(current));
  }
}
