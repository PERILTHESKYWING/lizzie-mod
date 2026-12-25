package page.swing.event;

public interface DocumentListener {
  void insertUpdate(DocumentEvent event);

  void removeUpdate(DocumentEvent event);

  void changedUpdate(DocumentEvent event);
}
