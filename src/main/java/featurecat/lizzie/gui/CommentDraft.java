package featurecat.lizzie.gui;

import featurecat.lizzie.rules.BoardHistoryNode;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.BadLocationException;
import javax.swing.text.Document;
import javax.swing.text.JTextComponent;

/**
 * The comment being written. It belongs to the position it was opened at, wherever the board goes
 * meanwhile, and is kept there as it is typed, so a save in between has it.
 */
final class CommentDraft {
  private final JTextComponent editor;
  private BoardHistoryNode node;

  CommentDraft(JTextComponent editor) {
    this.editor = editor;
    editor
        .getDocument()
        .addDocumentListener(
            new DocumentListener() {
              @Override
              public void insertUpdate(DocumentEvent e) {
                keep();
              }

              @Override
              public void removeUpdate(DocumentEvent e) {
                keep();
              }

              @Override
              public void changedUpdate(DocumentEvent e) {}
            });
  }

  /** Shows the comment of this position, on a new line after what is there. */
  void open(BoardHistoryNode position) {
    node = null;
    String text = position.getData().comment;
    editor.setText(text.isEmpty() ? text : text + '\n');
    node = position;
  }

  void close() {
    keep();
    node = null;
  }

  private void keep() {
    if (node == null) return;
    // The editor's own getText() writes line ends as Windows does.
    Document document = editor.getDocument();
    try {
      String text = document.getText(0, document.getLength());
      node.getData().comment = text.endsWith("\n") ? text.substring(0, text.length() - 1) : text;
    } catch (BadLocationException wholeDocument) {
      throw new IllegalStateException(wholeDocument);
    }
  }
}
