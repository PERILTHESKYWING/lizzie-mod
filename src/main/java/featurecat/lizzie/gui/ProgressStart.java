package featurecat.lizzie.gui;

import java.awt.Component;
import java.awt.Cursor;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JComponent;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListCellRenderer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

/**
 * "Who are you?": one field, and under it the names in the library that fit what is written. A name
 * that is not there can be fetched from Fox.
 */
final class ProgressStart extends JPanel {
  private static final int COLUMN = 480;
  private static final int FIELD = 162;
  private static final int FIELD_HEIGHT = 54;
  private static final int ROW = 54;
  private static final int MOST = 200;

  /** A line of the list: somebody in the library, or the name as written to look for on Fox. */
  record Line(ProgressFeed.Name name, String fox) {}

  private final ProgressTexts texts;
  private final Consumer<String> pick;
  private final Consumer<String> fetch;
  private final DefaultListModel<Line> model = new DefaultListModel<>();
  private final JList<Line> list = new JList<>(model);
  private final JTextField field;
  private final JScrollPane scroll;
  private final ProgressMist hills = new ProgressMist("valley", 0.5, 0.6);
  private List<ProgressFeed.Name> names = List.of();
  private String said = "";

  ProgressStart(ProgressTexts texts, Consumer<String> pick, Consumer<String> fetch) {
    super(null);
    this.texts = texts;
    this.pick = pick;
    this.fetch = fetch;
    setBackground(ProgressStyle.GROUND);
    field = field();
    add(field);
    list.setOpaque(false);
    list.setCellRenderer(new Lines());
    list.setFixedCellHeight(ROW);
    list.setFocusable(false);
    list.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    MouseAdapter mice =
        new MouseAdapter() {
          @Override
          public void mouseMoved(MouseEvent e) {
            int at = list.locationToIndex(e.getPoint());
            if (at >= 0 && at != list.getSelectedIndex()) list.setSelectedIndex(at);
          }

          @Override
          public void mousePressed(MouseEvent e) {
            choose();
          }
        };
    list.addMouseListener(mice);
    list.addMouseMotionListener(mice);
    scroll = new ProgressScroll(list);
    scroll.getVerticalScrollBar().setUnitIncrement(ROW);
    add(scroll);
    fill();
  }

  private JTextField field() {
    JTextField f =
        new JTextField() {
          @Override
          protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            StudyUi.smooth(g);
            g.setColor(ProgressStyle.CARD);
            g.fillRoundRect(
                0, 0, getWidth(), getHeight(), 2 * ProgressStyle.ARC, 2 * ProgressStyle.ARC);
            if (getText().isEmpty()) {
              ProgressStyle.text(
                  g,
                  texts.get("who.search"),
                  false,
                  20,
                  ProgressStyle.MUTED,
                  getInsets().left,
                  getHeight() / 2.0 + 7);
            }
            g.dispose();
            super.paintComponent(graphics);
          }
        };
    f.setOpaque(false);
    f.setForeground(ProgressStyle.TEXT);
    f.setCaretColor(ProgressStyle.JADE);
    f.setFont(StudyUi.font("", false, 20));
    f.putClientProperty(
        RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    f.setBorder(BorderFactory.createEmptyBorder(14, 18, 14, 18));
    f.getAccessibleContext().setAccessibleName(texts.get("who.search"));
    f.getDocument()
        .addDocumentListener(
            new DocumentListener() {
              @Override
              public void insertUpdate(DocumentEvent e) {
                fill();
              }

              @Override
              public void removeUpdate(DocumentEvent e) {
                fill();
              }

              @Override
              public void changedUpdate(DocumentEvent e) {}
            });
    f.addKeyListener(
        new KeyAdapter() {
          @Override
          public void keyPressed(KeyEvent e) {
            int by =
                switch (e.getKeyCode()) {
                  case KeyEvent.VK_DOWN -> 1;
                  case KeyEvent.VK_UP -> -1;
                  default -> 0;
                };
            if (by != 0 && !model.isEmpty()) {
              int at = Math.max(0, Math.min(model.size() - 1, list.getSelectedIndex() + by));
              list.setSelectedIndex(at);
              list.ensureIndexIsVisible(at);
              e.consume();
            } else if (e.getKeyCode() == KeyEvent.VK_ENTER) {
              choose();
              e.consume();
            }
          }
        });
    return f;
  }

  /** The keys go to the field. */
  void focus() {
    field.requestFocusInWindow();
  }

  void names(List<ProgressFeed.Name> all) {
    names = all;
    fill();
  }

  /** What is going on, or why it did not work, in place of the title's second line; "" for none. */
  void say(String text) {
    said = text;
    repaint();
  }

  /** The names that fit: those that begin with what is written before those that contain it. */
  static List<Line> lines(List<ProgressFeed.Name> names, String written) {
    String asked = written.trim();
    String key = plain(asked);
    List<Line> lines = new ArrayList<>();
    List<Line> later = new ArrayList<>();
    boolean exact = false;
    for (ProgressFeed.Name n : names) {
      String name = plain(n.name());
      if (name.startsWith(key)) lines.add(new Line(n, null));
      else if (name.contains(key)) later.add(new Line(n, null));
      exact |= name.equals(key);
    }
    lines.addAll(later);
    List<Line> most = new ArrayList<>(lines.subList(0, Math.min(MOST, lines.size())));
    if (!asked.isEmpty() && !exact) most.add(new Line(null, asked));
    return most;
  }

  private static String plain(String s) {
    return Normalizer.normalize(s, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
  }

  private void fill() {
    String written = field == null ? "" : field.getText();
    if (field != null) field.setFont(StudyUi.font(written, false, 20));
    model.clear();
    model.addAll(lines(names, written));
    if (scroll != null) revalidate();
    repaint();
    if (!model.isEmpty()) {
      list.setSelectedIndex(0);
      list.ensureIndexIsVisible(0);
    }
  }

  private void choose() {
    Line line = list.getSelectedValue();
    if (line == null) return;
    if (line.fox() != null) fetch.accept(line.fox());
    else pick.accept(line.name().name());
  }

  // ---- for tests

  JTextField search() {
    return field;
  }

  JList<Line> shown() {
    return list;
  }

  @Override
  public void doLayout() {
    int w = Math.min(COLUMN, getWidth() - 2 * ProgressStyle.PAD);
    field.setBounds(ProgressStyle.PAD, FIELD, w, FIELD_HEIGHT);
    int top = FIELD + FIELD_HEIGHT + 14;
    int room = Math.max(ROW, getHeight() - top - ProgressStyle.PAD);
    // the card is no longer than its names
    int tall = Math.min(room, model.size() * ROW + 16);
    scroll.setBounds(ProgressStyle.PAD, top + 8, w, Math.max(0, tall - 16));
  }

  /** The hills, and the question before them. */
  @Override
  protected void paintComponent(Graphics graphics) {
    super.paintComponent(graphics);
    Graphics2D g = (Graphics2D) graphics.create();
    StudyUi.smooth(g);
    hills.paint(g, getWidth(), getHeight(), 1);
    int pad = ProgressStyle.PAD;
    ProgressStyle.text(
        g, texts.get("who.title"), true, ProgressStyle.BIG + 4, ProgressStyle.TEXT, pad, 82);
    double room = getWidth() - 2.0 * pad;
    ProgressStyle.fitted(g, said, false, 22, ProgressStyle.TEXT, pad, 126, room);
    if (!model.isEmpty()) {
      java.awt.Rectangle names = scroll.getBounds();
      ProgressStyle.card(
          g, names.x, names.y - 8, names.width, names.height + 16, ProgressStyle.CARD);
    }
    g.dispose();
  }

  private final class Lines extends JComponent implements ListCellRenderer<Line> {
    private Line line;
    private boolean chosen;

    @Override
    public Component getListCellRendererComponent(
        JList<? extends Line> l, Line value, int index, boolean selected, boolean focus) {
      line = value;
      chosen = selected;
      return this;
    }

    @Override
    protected void paintComponent(Graphics graphics) {
      Graphics2D g = (Graphics2D) graphics.create();
      StudyUi.smooth(g);
      int w = getWidth();
      int h = getHeight();
      if (chosen) {
        g.setColor(ProgressStyle.RAISED);
        g.fillRoundRect(6, 2, w - 12, h - 4, 2 * ProgressStyle.ARC, 2 * ProgressStyle.ARC);
      }
      double base = h / 2.0 + 7;
      if (line.fox() != null) {
        ProgressStyle.fitted(
            g, texts.format("who.fetch", line.fox()), true, 20, ProgressStyle.UP, 18, base, w - 36);
      } else {
        String count = texts.games(line.name().games());
        double room = ProgressStyle.width(g, count, false, ProgressStyle.BODY);
        ProgressStyle.fitted(
            g, line.name().name(), true, 20, ProgressStyle.TEXT, 58, base, w - 96 - room);
        ProgressArt.face(g, line.name().name(), 32, h / 2.0, 16, false);
        ProgressStyle.right(g, count, false, ProgressStyle.BODY, ProgressStyle.MUTED, w - 18, base);
      }
      g.dispose();
    }
  }
}
