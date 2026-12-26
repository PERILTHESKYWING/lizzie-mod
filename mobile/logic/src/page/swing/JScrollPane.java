package page.swing;

import page.awt.Component;
import page.awt.Dimension;

/**
 * On a phone the whole panel scrolls, so what would scroll on the desktop is as high as it needs.
 */
public class JScrollPane extends JComponent {
  private final Component view;
  private final JViewport viewport = new JViewport();
  private final JScrollBar down = new JScrollBar();
  private final JScrollBar across = new JScrollBar();

  public JScrollPane(Component view) {
    this.view = view;
    add(view);
  }

  @Override
  public Dimension getPreferredSize() {
    return view.getPreferredSize();
  }

  @Override
  public void doLayout() {
    view.setSize(getWidth(), view.getHeight());
    view.setBounds(0, 0, getWidth(), view.getPreferredSize().height);
  }

  public JViewport getViewport() {
    return viewport;
  }

  public JScrollBar getVerticalScrollBar() {
    return down;
  }

  public JScrollBar getHorizontalScrollBar() {
    return across;
  }

  public void setHorizontalScrollBarPolicy(int policy) {}
}
