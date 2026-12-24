package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import featurecat.lizzie.Lizzie;
import featurecat.lizzie.gui.LizzieFrame.HtmlKit;
import java.awt.Color;
import java.awt.Desktop;
import java.awt.Font;
import javax.swing.JEditorPane;
import javax.swing.JTextPane;
import javax.swing.event.HyperlinkEvent;
import javax.swing.event.HyperlinkListener;
import javax.swing.text.html.HTMLDocument;
import javax.swing.text.html.StyleSheet;

/** A line of a dialog with links in it, on the dialog's own background. */
final class LinkLabel extends JTextPane {
  LinkLabel(String text, Color foreground) {
    super();

    HTMLDocument htmlDoc;
    HtmlKit htmlKit;
    StyleSheet htmlStyle;

    htmlKit = new HtmlKit();
    htmlDoc = (HTMLDocument) htmlKit.createDefaultDocument();
    htmlStyle = htmlKit.getStyleSheet();
    String style =
        "body {color:#"
            + String.format(
                "%02x%02x%02x", foreground.getRed(), foreground.getGreen(), foreground.getBlue())
            + "; font-family:"
            + Lizzie.config.fontName
            + ", Consolas, Menlo, Monaco, 'Ubuntu Mono', monospace;"
            + ("font-size:" + Config.frameFontSize)
            + "}";
    htmlStyle.addRule(style);
    setFont(new Font(Config.sysDefaultFontName, Font.PLAIN, Config.frameFontSize));
    setForeground(foreground);
    setEditorKit(htmlKit);
    setDocument(htmlDoc);
    boolean lightText = foreground.getRed() + foreground.getGreen() + foreground.getBlue() > 384;
    setText(text.replace("color=\"blue\"", lightText ? "color=\"#8ab4f8\"" : "color=\"blue\""));
    setEditable(false);
    setOpaque(false);
    setBackground(new Color(0, 0, 0, 0));
    putClientProperty(JEditorPane.HONOR_DISPLAY_PROPERTIES, Boolean.TRUE);
    addHyperlinkListener(
        new HyperlinkListener() {
          public void hyperlinkUpdate(HyperlinkEvent e) {
            if (HyperlinkEvent.EventType.ACTIVATED.equals(e.getEventType())) {
              if (Desktop.isDesktopSupported()) {
                try {
                  Desktop.getDesktop().browse(e.getURL().toURI());
                } catch (Exception ex) {
                }
              }
            }
          }
        });
  }
}
