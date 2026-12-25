package page.swing;

import page.awt.LayoutManager;

public class JPanel extends JComponent {
  public JPanel() {
    this(null);
  }

  public JPanel(LayoutManager layout) {
    if (layout != null) setLayout(layout);
    setOpaque(true);
  }
}
