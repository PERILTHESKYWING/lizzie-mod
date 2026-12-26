package page.awt.event;

import page.awt.Component;

/** Something above a component changed. */
public record HierarchyEvent(Component changed) {
  public Component getChanged() {
    return changed;
  }
}
