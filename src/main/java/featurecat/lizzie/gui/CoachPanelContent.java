package featurecat.lizzie.gui;

import java.awt.Dimension;
import java.awt.Insets;
import java.awt.Rectangle;
import javax.swing.JPanel;
import javax.swing.Scrollable;

/**
 * Keeps decisions and actions separate, scrolling only when the coach cannot fit vertically. Clawd
 * peeks over the buttons when there is room to spare above them.
 */
final class CoachPanelContent extends JPanel implements Scrollable {
  private static final int GAP = 12;
  private final CoachSummaryView summary;
  private final CoachMoveCard moveCard;
  private final CoachHistoryView history;
  private final JPanel actions;
  private final CoachClawd clawd;

  CoachPanelContent(
      CoachSummaryView summary,
      CoachMoveCard moveCard,
      CoachHistoryView history,
      JPanel actions,
      CoachClawd clawd) {
    super(null);
    this.summary = summary;
    this.moveCard = moveCard;
    this.history = history;
    this.actions = actions;
    this.clawd = clawd;
    setOpaque(false);
    add(clawd);
    add(summary);
    add(moveCard);
    add(history);
    add(actions);
  }

  @Override
  public Dimension getPreferredSize() {
    int width = getWidth() > 0 ? getWidth() : CoachPanel.WIDTH;
    Insets insets = getInsets();
    int inner = Math.max(0, width - insets.left - insets.right);
    int cardHeight = moveCard.heightFor(inner);
    int height = insets.top + summary.heightFor(inner);
    if (cardHeight > 0) height += GAP + cardHeight;
    return new Dimension(
        width, height + 2 * GAP + actions.getPreferredSize().height + insets.bottom);
  }

  @Override
  public void doLayout() {
    Insets insets = getInsets();
    int x = insets.left;
    int width = Math.max(0, getWidth() - insets.left - insets.right);
    int y = insets.top;
    summary.setBounds(x, y, width, summary.heightFor(width));
    y += summary.getHeight();
    int cardHeight = moveCard.heightFor(width);
    moveCard.setBounds(x, y + GAP, width, cardHeight);
    if (cardHeight > 0) y += GAP + cardHeight;
    int actionsHeight = actions.getPreferredSize().height;
    int actionsTop = Math.max(y + 2 * GAP, getHeight() - insets.bottom - actionsHeight);
    actions.setBounds(x, actionsTop, width, actionsHeight);
    int historyTop = y + GAP;
    int historyBottom = actionsTop - GAP;
    // Clawd only takes room the history can spare (never its last row); with no buttons it stands
    // on the panel's bottom padding.
    int room = historyBottom - historyTop;
    int minimum = history.minimumHeight(room);
    boolean clawdFits = clawd.wanted() && room - (CoachClawd.HEIGHT - GAP) >= minimum;
    clawd.setVisible(clawdFits);
    if (clawdFits) {
      int floor = actionsHeight > 0 ? actionsTop : getHeight() - insets.bottom;
      clawd.setBounds(
          x + width - CoachClawd.ART_RIGHT - CoachClawd.ART_INSET,
          floor - CoachClawd.HEIGHT,
          CoachClawd.WIDTH,
          CoachClawd.HEIGHT);
      historyBottom = Math.min(historyBottom, clawd.getY());
    }
    history.setBounds(x, historyTop, width, Math.max(0, historyBottom - historyTop));
  }

  @Override
  public Dimension getPreferredScrollableViewportSize() {
    return getPreferredSize();
  }

  @Override
  public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) {
    return 24;
  }

  @Override
  public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
    return Math.max(24, visible.height - 48);
  }

  @Override
  public boolean getScrollableTracksViewportWidth() {
    return true;
  }

  @Override
  public boolean getScrollableTracksViewportHeight() {
    return getParent() != null && getParent().getHeight() >= getPreferredSize().height;
  }
}
