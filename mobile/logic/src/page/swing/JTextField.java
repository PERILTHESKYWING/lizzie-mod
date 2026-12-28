package page.swing;

import java.util.ArrayList;
import java.util.List;
import org.teavm.jso.dom.events.KeyboardEvent;
import org.teavm.jso.dom.html.HTMLDocument;
import org.teavm.jso.dom.html.HTMLInputElement;
import page.awt.Color;
import page.awt.Dimension;
import page.awt.Font;
import page.awt.Graphics;
import page.awt.Insets;
import page.awt.event.ActionEvent;
import page.awt.event.ActionListener;
import page.swing.event.DocumentEvent;
import page.swing.event.DocumentListener;
import page.swing.text.Document;

/** A line to write in: the page's own field, over what the desktop's class paints. */
public class JTextField extends JComponent {
  /** The code of a key the input method takes, such as Enter on letters that are to become 李. */
  private static final int TAKEN = 229;

  private final HTMLInputElement input;
  private final List<ActionListener> actions = new ArrayList<>();
  private final List<DocumentListener> listeners = new ArrayList<>();
  private final Document document = listeners::add;

  public JTextField() {
    this("");
  }

  public JTextField(String text) {
    input = HTMLDocument.current().createElement("input").cast();
    input.setValue(text == null ? "" : text);
    input.setAttribute("autocomplete", "off");
    input.setAttribute("autocapitalize", "off");
    input.setAttribute("autocorrect", "off");
    input.setAttribute("spellcheck", "false");
    input.setAttribute("enterkeyhint", "go");
    input.getStyle().setProperty("position", "absolute");
    input.getStyle().setProperty("inset", "0");
    input.getStyle().setProperty("box-sizing", "border-box");
    input.getStyle().setProperty("width", "100%");
    input.getStyle().setProperty("height", "100%");
    input.getStyle().setProperty("margin", "0");
    input.getStyle().setProperty("border", "0");
    input.getStyle().setProperty("outline", "0");
    input.getStyle().setProperty("background", "none");
    element().appendChild(input);
    input.addEventListener("input", e -> changed());
    input.addEventListener("focus", e -> repaint());
    input.addEventListener("blur", e -> repaint());
    input.addEventListener(
        "keydown",
        e -> {
          KeyboardEvent key = e.cast();
          if (!"Enter".equals(key.getKey())) return;
          if (key.isComposing() || key.getKeyCode() == TAKEN) return;
          input.blur();
          ActionEvent event = new ActionEvent(this);
          for (ActionListener action : List.copyOf(actions)) action.actionPerformed(event);
        });
  }

  private void changed() {
    DocumentEvent event = new DocumentEvent() {};
    for (DocumentListener listener : List.copyOf(listeners)) listener.insertUpdate(event);
  }

  public String getText() {
    return input == null ? "" : input.getValue();
  }

  public void setText(String text) {
    input.setValue(text);
    changed();
  }

  public void selectAll() {
    input.select();
  }

  public Document getDocument() {
    return document;
  }

  public void addActionListener(ActionListener action) {
    actions.add(action);
  }

  public void setCaretColor(Color color) {
    input.getStyle().setProperty("caret-color", color.css());
  }

  public void setSelectionColor(Color color) {}

  public void setSelectedTextColor(Color color) {}

  @Override
  public boolean requestFocusInWindow() {
    input.focus();
    return true;
  }

  @Override
  public boolean isFocusOwner() {
    return HTMLDocument.current().getActiveElement() == input;
  }

  @Override
  public void setEnabled(boolean enabled) {
    super.setEnabled(enabled);
    input.setDisabled(!enabled);
  }

  @Override
  public Dimension getPreferredSize() {
    return hasPreferredSize() ? super.getPreferredSize() : new Dimension(160, 30);
  }

  @Override
  protected void paintComponent(Graphics g) {
    double scale = element().getClientWidth() / (double) Math.max(1, getWidth());
    Insets border = getInsets();
    Font font = getFont();
    input.getStyle().setProperty("font", font.css(scale));
    input.getStyle().setProperty("color", getForeground().css());
    input
        .getStyle()
        .setProperty("padding", "0 " + border.right * scale + "px 0 " + border.left * scale + "px");
  }
}
