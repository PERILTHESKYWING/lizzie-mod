package featurecat.lizzie.gui;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.font.FontRenderContext;
import javax.swing.JButton;

/**
 * A button of the study tools: solid wood for the one main action, a plain surface for the others,
 * one of several choices, or only its words. It never takes the keyboard focus, so the board keeps
 * its shortcuts.
 */
final class StudyButton extends JButton {
  enum Kind {
    MAIN,
    PLAIN,
    CHOICE,
    WORDS
  }

  private final Kind kind;
  private boolean chosen;
  private Color face = StudyUi.RAISED;
  private Color lit = StudyUi.LINE;
  private boolean own;
  private Color ink;
  private Color inkLit;

  StudyButton(String label, Kind kind, Runnable action) {
    super(label);
    this.kind = kind;
    setFocusable(false);
    setContentAreaFilled(false);
    setBorderPainted(false);
    setFocusPainted(false);
    setOpaque(false);
    setRolloverEnabled(true);
    setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    addActionListener(event -> action.run());
  }

  static StudyButton main(String label, Runnable action) {
    return new StudyButton(label, Kind.MAIN, action);
  }

  static StudyButton plain(String label, Runnable action) {
    return new StudyButton(label, Kind.PLAIN, action);
  }

  static StudyButton choice(String label, Runnable action) {
    return new StudyButton(label, Kind.CHOICE, action);
  }

  static StudyButton words(String label, Runnable action) {
    return new StudyButton(label, Kind.WORDS, action);
  }

  /** Marks the picked one of a row of choices. */
  StudyButton chosen(boolean value) {
    chosen = value;
    repaint();
    return this;
  }

  /** Other surfaces than the panel's, at rest and under the mouse. */
  StudyButton surface(Color rest, Color hover) {
    face = rest;
    lit = hover;
    own = true;
    return this;
  }

  /** Other colours for the words, for a light page. */
  StudyButton inks(Color rest, Color hover) {
    ink = rest;
    inkLit = hover;
    return this;
  }

  boolean isChosen() {
    return chosen;
  }

  private int textSize() {
    return kind == Kind.WORDS ? StudyUi.BODY : 19;
  }

  @Override
  public Dimension getPreferredSize() {
    String label = getText();
    // as smooth() draws it: whole-pixel letters are narrower, and the label would be cut
    double width =
        StudyUi.font(label, kind != Kind.WORDS, textSize())
            .getStringBounds(label, new FontRenderContext(null, true, true))
            .getWidth();
    int side = kind == Kind.WORDS ? 2 : 18;
    return new Dimension((int) Math.ceil(width) + 2 * side, kind == Kind.WORDS ? 30 : 44);
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      StudyUi.smooth(g);
      boolean hover = isEnabled() && getModel().isRollover();
      boolean pressed = isEnabled() && getModel().isArmed() && getModel().isPressed();
      Color text = StudyUi.TEXT;
      if (kind != Kind.WORDS) {
        Color fill =
            kind == Kind.MAIN && !own
                ? hover ? StudyUi.mix(StudyUi.WOOD, Color.WHITE, 0.15) : StudyUi.WOOD
                : hover ? lit : face;
        if (pressed) fill = StudyUi.mix(fill, Color.BLACK, 0.15);
        g.setColor(isEnabled() ? fill : own ? StudyUi.alpha(face, 0.4) : StudyUi.RAISED);
        if (kind != Kind.CHOICE || chosen || hover) {
          g.fillRoundRect(0, 0, getWidth(), getHeight(), StudyUi.ARC, StudyUi.ARC);
        }
        if (kind == Kind.MAIN) text = StudyUi.ON_WOOD;
        if (kind == Kind.CHOICE && !chosen && !hover) text = StudyUi.MUTED;
      } else {
        text = hover ? StudyUi.TEXT : chosen ? StudyUi.WOOD : StudyUi.MUTED;
      }
      if (ink != null) text = hover ? inkLit : ink;
      if (!isEnabled()) text = own && ink != null ? ink : StudyUi.alpha(StudyUi.MUTED, 0.6);
      String label = getText();
      g.setFont(StudyUi.font(label, kind != Kind.WORDS, textSize()));
      FontMetrics metrics = g.getFontMetrics();
      boolean words = kind == Kind.WORDS; // in line with the text above them
      String shown = StudyUi.fit(metrics, label, getWidth() - (words ? 0 : 7));
      g.setColor(text);
      g.drawString(
          shown,
          words ? 0 : (getWidth() - metrics.stringWidth(shown)) / 2f,
          StudyUi.baseline(metrics, getHeight() / 2f));
    } finally {
      g.dispose();
    }
  }
}
