package page.swing;

import java.util.ArrayList;
import java.util.List;
import org.teavm.jso.dom.events.Event;
import page.awt.event.ActionEvent;
import page.awt.event.ActionListener;

public abstract class AbstractButton extends JComponent {
  private final ButtonModel model = new ButtonModel();
  private final List<ActionListener> actions = new ArrayList<>();
  private String text;

  protected AbstractButton(String text) {
    setText(text);
    element().setAttribute("type", "button");
    element().addEventListener("pointerenter", e -> feel(true, model.down));
    element().addEventListener("pointerdown", e -> feel(true, true));
    element().addEventListener("pointerup", e -> feel(model.over, false));
    element().addEventListener("pointerleave", e -> feel(false, false));
    element().addEventListener("pointercancel", e -> feel(false, false));
    element().addEventListener("click", this::clicked);
  }

  @Override
  protected String tag() {
    return "button";
  }

  private void feel(boolean over, boolean down) {
    if (model.over == over && model.down == down) return;
    model.over = over;
    model.down = down;
    repaint();
  }

  private void clicked(Event event) {
    event.stopPropagation();
    if (isEnabled()) doClick();
  }

  public void doClick() {
    ActionEvent event = new ActionEvent(this);
    for (ActionListener action : List.copyOf(actions)) action.actionPerformed(event);
  }

  public void addActionListener(ActionListener action) {
    actions.add(action);
  }

  public ButtonModel getModel() {
    return model;
  }

  public String getText() {
    return text;
  }

  public void setText(String text) {
    this.text = text == null ? "" : text;
    if (!this.text.isEmpty()) element().setAttribute("aria-label", this.text);
    revalidate();
    repaint();
  }

  @Override
  public void setEnabled(boolean enabled) {
    super.setEnabled(enabled);
    if (enabled) element().removeAttribute("disabled");
    else element().setAttribute("disabled", "");
  }

  public void setFocusable(boolean value) {}

  public void setContentAreaFilled(boolean value) {}

  public void setBorderPainted(boolean value) {}

  public void setFocusPainted(boolean value) {}

  public void setRolloverEnabled(boolean value) {}
}
