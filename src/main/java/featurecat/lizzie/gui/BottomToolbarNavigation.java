package featurecat.lizzie.gui;

import java.awt.Component;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The move navigation group in the middle of the bottom toolbar. */
final class BottomToolbarNavigation {
  private BottomToolbarNavigation() {}

  /**
   * The visible navigation controls, left to right. Back one and forward one sit together, so the
   * pair used most is one short mouse move apart; the move field and Go to follow the transport.
   */
  static List<Component> visibleComponents(BottomToolbar toolbar) {
    List<Component> visible = new ArrayList<>();
    for (Component component :
        new Component[] {
          toolbar.firstButton,
          toolbar.backward10,
          toolbar.backward1,
          toolbar.forward1,
          toolbar.forward10,
          toolbar.lastButton,
          toolbar.txtMoveNumber,
          toolbar.gotomove,
          toolbar.autoPlay
        }) {
      if (component != null && component.isVisible()) visible.add(component);
    }
    return visible;
  }

  /**
   * The {@code controls} that fit into {@code width}: a narrow window first does without Auto play,
   * then without the move field and its Go to button, then without the steps of ten.
   */
  static List<Component> fitting(
      BottomToolbar toolbar, List<Component> controls, int width, int gap) {
    List<Component> kept = new ArrayList<>(controls);
    for (List<Component> spare :
        List.of(
            Arrays.<Component>asList(toolbar.autoPlay),
            Arrays.<Component>asList(toolbar.txtMoveNumber, toolbar.gotomove),
            Arrays.<Component>asList(toolbar.backward10, toolbar.forward10))) {
      int needed = -gap;
      for (Component control : kept) needed += toolbar.componentWidth(control) + gap;
      if (needed <= width) break;
      kept.removeAll(spare);
    }
    return kept;
  }
}
