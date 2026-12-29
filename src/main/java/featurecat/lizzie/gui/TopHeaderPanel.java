package featurecat.lizzie.gui;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.border.EmptyBorder;

public class TopHeaderPanel extends JPanel {

  public final JPanel leftArea;
  public final JPanel centerArea;
  public final JPanel rightArea;

  private final JPanel contentPanel;
  private final GroupPanel leftGroup;
  private final GroupPanel centerGroup;
  private final GroupPanel rightGroup;
  private final TopBarCustomization customization;

  public TopHeaderPanel() {
    this(defaultCustomizationFile(), defaultShown(), laterDefaults());
  }

  /** {@code customizationFile} keeps the toolbar choice; null keeps it in memory only. */
  TopHeaderPanel(java.nio.file.Path customizationFile) {
    this(customizationFile, null);
  }

  TopHeaderPanel(java.nio.file.Path customizationFile, java.util.Set<String> defaultShown) {
    this(customizationFile, defaultShown, java.util.Map.of());
  }

  TopHeaderPanel(
      java.nio.file.Path customizationFile,
      java.util.Set<String> defaultShown,
      java.util.Map<String, String> laterDefaults) {
    customization = new TopBarCustomization(customizationFile, defaultShown, laterDefaults);
    // during a game New game reads End game (and the engine game's Stop button too), Pause reads
    // Continue: they keep the place the user chose for the button
    customization.alias(label("Menu.endGameBtn"), label("Menu.newGameBtn"));
    customization.alias(label("Menu.continueGameBtn"), label("Menu.pauseGameBtn"));
    setLayout(new BorderLayout());
    setOpaque(false);
    setBorder(new EmptyBorder(2, 6, 2, 6));

    contentPanel = new JPanel(new WrapLayout(FlowLayout.LEFT, 2, 2, this::applyCustomization));
    contentPanel.setOpaque(false);

    leftGroup = new GroupPanel();
    centerGroup = new GroupPanel();
    rightGroup = new GroupPanel();
    leftArea = leftGroup;
    centerArea = centerGroup;
    rightArea = rightGroup;

    super.add(contentPanel, BorderLayout.CENTER);
    javax.swing.JButton customize = new javax.swing.JButton("⚙");
    customize.setFocusable(false);
    customize.setMargin(new Insets(0, 6, 0, 6));
    customize.setContentAreaFilled(false);
    customize.setBorderPainted(false);
    customize.setOpaque(false);
    customize.setFont(customize.getFont().deriveFont(15f));
    customize.setToolTipText(text("TopBar.button"));
    customize.addActionListener(e -> customize());
    super.add(customize, BorderLayout.EAST);
  }

  /** Keys of the everyday buttons the toolbar shows until the user picks their own. */
  static final java.util.List<String> DEFAULT_SHOWN_KEYS =
      java.util.List.of(
          "Menu.foxKifuButton",
          "Menu.playerStrengthEstimateButton",
          "Menu.komi",
          "Menu.rulesBtn",
          "Menu.reanalyzeBtn",
          "TopBar.continueAnalysis",
          "GrillMe.button",
          "TopBar.progress",
          "TopBar.fights",
          "TopBar.undoDelete",
          "Menu.newGameBtn",
          "Menu.gobanBtn",
          "Menu.btnHawkeye.toolTipText",
          "FunctionSearch.title",
          "TopBar.updateMod",
          "TopBar.updateModel",
          "TopBar.theme");

  /**
   * Keys of default buttons added after users could save their own toolbar choice: such a choice
   * shows each of them once (see {@link TopBarCustomization}).
   */
  static final java.util.List<String> LATER_DEFAULT_KEYS =
      java.util.List.of(
          "TopBar.undoDelete", "TopBar.continueAnalysis", "TopBar.progress", "TopBar.fights");

  /** The later default buttons, key to label in the current language. */
  static java.util.Map<String, String> laterDefaults() {
    java.util.Map<String, String> labels = new java.util.LinkedHashMap<>();
    for (String key : LATER_DEFAULT_KEYS) labels.put(key, label(key));
    return labels;
  }

  /** The default buttons' labels in the current language. */
  static java.util.Set<String> defaultShown() {
    java.util.Set<String> labels = new java.util.LinkedHashSet<>();
    for (String key : DEFAULT_SHOWN_KEYS) labels.add(label(key));
    return labels;
  }

  /** The toolbar label of the string {@code key} in the current language. */
  static String label(String key) {
    return TopBarCustomization.labelOf(new javax.swing.JLabel(text(key)));
  }

  private static java.nio.file.Path defaultCustomizationFile() {
    try {
      return featurecat.lizzie.Config.resolvedWorkDirPath().resolve(TopBarCustomization.FILE);
    } catch (RuntimeException e) {
      return null; // no work folder: the choice is not persisted
    }
  }

  private void applyCustomization() {
    if (customization != null && contentPanel != null) customization.apply(contentPanel);
  }

  /**
   * The height of the toolbar in a window {@code width} wide: every row it wraps into, or one row
   * while {@code wrap} is off (what does not fit is then left out; the ⚙ button always shows).
   */
  int heightFor(int width, boolean wrap) {
    setSize(wrap ? width : Short.MAX_VALUE, Short.MAX_VALUE);
    invalidate();
    doLayout();
    int height = getPreferredSize().height;
    return height > 0 ? height : featurecat.lizzie.Config.menuHeight;
  }

  /** Shows the toolbar item holding {@code target}, even if the user's choice had hidden it. */
  public void reveal(java.awt.Component target) {
    if (customization == null || contentPanel == null || target == null) return;
    customization.reveal(contentPanel, target);
    contentPanel.revalidate();
  }

  /** Opens the checklist of toolbar items. */
  void customize() {
    java.util.Map<String, String> t = new java.util.HashMap<>();
    for (String k : new String[] {"title", "hint", "showAll", "hideAll"}) {
      t.put(k, text("TopBar." + k));
    }
    if (customization.showDialog(this, contentPanel, t)) {
      applyCustomization();
      contentPanel.revalidate();
      revalidate();
      repaint();
      java.awt.Window w = SwingUtilities.getWindowAncestor(this);
      if (w instanceof LizzieFrame frame) {
        LizzieFrame.menu.parameterToggles.follow(this);
        frame.reSetLoc();
      }
    }
  }

  TopBarCustomization customization() {
    return customization;
  }

  JPanel content() {
    return contentPanel;
  }

  /** Strings in the language LizzieYzy is set to (not the computer's), like the toolbar items. */
  private static String text(String key) {
    try {
      return strings().getString(key);
    } catch (java.util.MissingResourceException e) {
      return key;
    }
  }

  static java.util.ResourceBundle strings() {
    java.util.ResourceBundle bundle = featurecat.lizzie.Lizzie.resourceBundle;
    return bundle != null ? bundle : java.util.ResourceBundle.getBundle("l10n.DisplayStrings");
  }

  public void addSeparator(Dimension dimension) {
    int width = dimension != null ? Math.max(4, dimension.width) : 10;
    int height = dimension != null ? Math.max(16, dimension.height) : 24;
    contentPanel.add(new ToolbarSeparator(width, height));
  }

  public void addSeparator() {
    addSeparator(new Dimension(10, 24));
  }

  @Override
  public void removeAll() {
    if (contentPanel == null) {
      super.removeAll();
      return;
    }
    contentPanel.removeAll();
    leftGroup.reset();
    centerGroup.reset();
    rightGroup.reset();
    revalidate();
    repaint();
  }

  @Override
  public Component add(Component comp) {
    if (comp == null) {
      return null;
    }
    if (contentPanel == null || comp == contentPanel) {
      return super.add(comp);
    }
    prepareHeaderComponent(comp);
    Component added = contentPanel.add(comp);
    contentPanel.revalidate();
    contentPanel.repaint();
    return added;
  }

  @Override
  protected void paintComponent(Graphics g) {
    super.paintComponent(g);
    Graphics2D g2 = (Graphics2D) g.create();
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    AppleStyleSupport.paintToolbarSurface(g2, this, true);
    g2.dispose();
  }

  private void ensureGroupAttached(GroupPanel group) {
    if (!group.isAttached()) {
      group.setAttached(true);
      contentPanel.add(group);
      contentPanel.revalidate();
      contentPanel.repaint();
    }
  }

  private void prepareHeaderComponent(Component comp) {
    // Styling is handled centrally by AppleStyleSupport which detects TopHeaderPanel ancestry.
    // Only set non-opaque for panels here to prevent background bleed-through.
    if (comp instanceof JPanel) {
      ((JPanel) comp).setOpaque(false);
    }
    AccessibilitySupport.applyToTree(comp);
    fieldsReturnToBoard(comp);
  }

  /** Gives the keyboard back to the board, so the arrow keys step through the game again. */
  Runnable keysToBoard =
      () -> {
        if (SwingUtilities.getWindowAncestor(this) instanceof LizzieFrame frame
            && frame.mainPanel != null) frame.mainPanel.requestFocus();
      };

  /** A number typed into a field takes effect as it is typed; Enter or Escape leaves the field. */
  private final KeyAdapter leaveField =
      new KeyAdapter() {
        @Override
        public void keyReleased(KeyEvent e) {
          int key = e.getKeyCode();
          if (key == KeyEvent.VK_ENTER || key == KeyEvent.VK_ESCAPE) keysToBoard.run();
        }
      };

  private void fieldsReturnToBoard(Component comp) {
    if (comp instanceof JTextField field) {
      field.removeKeyListener(leaveField); // the toolbar is built anew with the same fields
      field.addKeyListener(leaveField);
    } else if (comp instanceof Container container) {
      for (Component child : container.getComponents()) fieldsReturnToBoard(child);
    }
  }

  private final class GroupPanel extends JPanel {
    private boolean attached;

    private GroupPanel() {
      super(new FlowLayout(FlowLayout.LEFT, 2, 0));
      setOpaque(false);
    }

    @Override
    public Component add(Component comp) {
      ensureGroupAttached(this);
      prepareHeaderComponent(comp);
      return super.add(comp);
    }

    private boolean isAttached() {
      return attached;
    }

    private void setAttached(boolean attached) {
      this.attached = attached;
    }

    private void reset() {
      attached = false;
      super.removeAll();
    }
  }

  private static final class ToolbarSeparator extends JComponent {
    private final int separatorWidth;
    private final int separatorHeight;

    private ToolbarSeparator(int separatorWidth, int separatorHeight) {
      this.separatorWidth = separatorWidth;
      this.separatorHeight = separatorHeight;
      setOpaque(false);
    }

    @Override
    public Dimension getPreferredSize() {
      return new Dimension(separatorWidth, separatorHeight);
    }

    @Override
    protected void paintComponent(Graphics g) {
      Graphics2D g2 = (Graphics2D) g.create();
      g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      int x = getWidth() / 2;
      int top = Math.max(2, getHeight() / 5);
      int bottom = Math.min(getHeight() - 2, getHeight() - top);
      g2.setColor(AppleStyleSupport.workspaceBorder());
      g2.drawLine(x, top, x, bottom);
      g2.dispose();
    }
  }

  private static final class WrapLayout extends FlowLayout {
    private final Runnable beforeLayout;

    private WrapLayout(int align, int hgap, int vgap, Runnable beforeLayout) {
      super(align, hgap, vgap);
      this.beforeLayout = beforeLayout;
    }

    @Override
    public void layoutContainer(Container target) {
      beforeLayout.run();
      super.layoutContainer(target);
    }

    @Override
    public Dimension preferredLayoutSize(Container target) {
      return layoutSize(target, true);
    }

    @Override
    public Dimension minimumLayoutSize(Container target) {
      Dimension minimum = layoutSize(target, false);
      minimum.width -= getHgap() + 1;
      return minimum;
    }

    private Dimension layoutSize(Container target, boolean preferred) {
      beforeLayout.run();
      synchronized (target.getTreeLock()) {
        int targetWidth = target.getSize().width;
        if (targetWidth <= 0) {
          Container parent = target.getParent();
          while (parent != null && targetWidth <= 0) {
            targetWidth = parent.getSize().width;
            parent = parent.getParent();
          }
        }
        if (targetWidth <= 0) {
          targetWidth = Integer.MAX_VALUE;
        }

        Insets insets = target.getInsets();
        int horizontalInsetsAndGap = insets.left + insets.right + (getHgap() * 2);
        int maxWidth = Math.max(0, targetWidth - horizontalInsetsAndGap);

        Dimension dimension = new Dimension(0, 0);
        int rowWidth = 0;
        int rowHeight = 0;

        int members = target.getComponentCount();
        for (int i = 0; i < members; i++) {
          Component component = target.getComponent(i);
          if (!component.isVisible()) {
            continue;
          }

          Dimension componentSize =
              preferred ? component.getPreferredSize() : component.getMinimumSize();

          if (rowWidth > 0 && rowWidth + getHgap() + componentSize.width > maxWidth) {
            addRow(dimension, rowWidth, rowHeight);
            rowWidth = 0;
            rowHeight = 0;
          }

          if (rowWidth > 0) {
            rowWidth += getHgap();
          }
          rowWidth += componentSize.width;
          rowHeight = Math.max(rowHeight, componentSize.height);
        }

        addRow(dimension, rowWidth, rowHeight);

        dimension.width += horizontalInsetsAndGap;
        dimension.height += insets.top + insets.bottom + (getVgap() * 2);

        Container scrollPane = SwingUtilities.getAncestorOfClass(JScrollPane.class, target);
        if (scrollPane != null && target.isValid()) {
          dimension.width -= getHgap() + 1;
        }

        return dimension;
      }
    }

    private void addRow(Dimension dimension, int rowWidth, int rowHeight) {
      dimension.width = Math.max(dimension.width, rowWidth);
      if (dimension.height > 0) {
        dimension.height += getVgap();
      }
      dimension.height += rowHeight;
    }
  }
}
