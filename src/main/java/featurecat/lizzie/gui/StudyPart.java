package featurecat.lizzie.gui;

import javax.accessibility.AccessibleContext;
import javax.swing.JComponent;

/** A drawn part of a study view, with a name for screen readers. */
abstract class StudyPart extends JComponent {
  @Override
  public AccessibleContext getAccessibleContext() {
    if (accessibleContext == null) accessibleContext = new AccessibleJComponent() {};
    return accessibleContext;
  }

  /** Says {@code name} to screen readers. */
  final void describe(String name) {
    getAccessibleContext().setAccessibleName(name);
  }
}
