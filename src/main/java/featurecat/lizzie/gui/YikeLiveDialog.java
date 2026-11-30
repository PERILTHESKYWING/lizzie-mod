package featurecat.lizzie.gui;

import featurecat.lizzie.Lizzie;
import featurecat.lizzie.gui.YikeApiClient.YikeLiveGame;
import featurecat.lizzie.gui.YikeApiClient.YikeLivePage;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Frame;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Window;
import java.awt.event.ActionEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.MissingResourceException;
import java.util.ResourceBundle;
import javax.imageio.ImageIO;
import javax.swing.AbstractButton;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

public class YikeLiveDialog extends JFrame {
  private static final long serialVersionUID = 4797528713876680614L;
  private static final int DEFAULT_WIDTH = 760;
  private static final int DEFAULT_HEIGHT = 620;

  /** Yike sends up to this many games per page; a full page means there may be more. */
  static final int PAGE_SIZE = 20;

  private final ResourceBundle resourceBundle = Lizzie.resourceBundle;
  private final YikeApiClient apiClient = new YikeApiClient();
  private final List<Category> categories = new ArrayList<>();
  private Category category;
  private final JTextField filterField =
      new PlaceholderField(text("YikeLiveDialog.search", "Search players or events"));
  private final JButton refreshButton = new JButton("\u21BB");
  private final JButton syncButton = new JButton(text("YikeLiveDialog.sync", "Sync"));
  private final JButton webButton = new JButton(text("YikeLiveDialog.openWeb", "Open web"));
  private final JLabel statusLabel = new JLabel(" ");
  private final DefaultListModel<LiveMatch> listModel = new DefaultListModel<>();
  private final JList<LiveMatch> list = new JList<>(listModel);
  private final JLabel messageLabel = new JLabel("", SwingConstants.CENTER);
  private final JButton retryButton = new JButton(text("YikeLiveDialog.refresh", "Refresh"));
  private final CardLayout centerCards = new CardLayout();
  private final JPanel center = new JPanel(centerCards);
  private final List<YikeLiveGame> games = new ArrayList<YikeLiveGame>();

  /** The games shown, in list order (the ones matching the search). */
  private final List<YikeLiveGame> visible = new ArrayList<YikeLiveGame>();

  private int page = 1;
  private long since = 0;
  private boolean hasMore;
  private SwingWorker<YikeLivePage, Void> worker;
  private String activeSyncUrl = "";

  public YikeLiveDialog(Window owner) {
    super();
    setTitle(text("YikeLiveDialog.title", "Yike Live Center"));
    setAlwaysOnTop(Lizzie.frame.isAlwaysOnTop());
    setDefaultCloseOperation(HIDE_ON_CLOSE);
    try {
      setIconImage(ImageIO.read(MoreEngines.class.getResourceAsStream("/assets/logo.png")));
    } catch (IOException e) {
      e.printStackTrace();
    }

    categories.add(new Category("1", text("YikeLiveDialog.category.recommend", "Recommend")));
    categories.add(new Category("0", text("YikeLiveDialog.category.local", "Local")));
    categories.add(new Category("4", text("YikeLiveDialog.category.personal", "Personal")));
    category = categories.get(0);

    JPanel root = new JPanel(new BorderLayout());
    root.setBackground(LiveMatchRenderer.SURFACE);
    root.add(header(), BorderLayout.NORTH);
    root.add(center(), BorderLayout.CENTER);
    root.add(footer(), BorderLayout.SOUTH);
    setContentPane(root);

    AccessibilitySupport.named(
        list,
        text("YikeLiveDialog.title", "Yike Live Center"),
        text("YikeLiveDialog.title", "Yike Live Center"));
    AccessibilitySupport.named(
        filterField,
        text("YikeLiveDialog.filter", "Filter"),
        text("YikeLiveDialog.search", "Search players or events"));
    AccessibilitySupport.applyToTree(getContentPane());
    AccessibilitySupport.installEscapeToClose(getRootPane(), this);

    setSize(DEFAULT_WIDTH, DEFAULT_HEIGHT);
    setLocationRelativeTo(owner);
    fitOnScreen();
  }

  private JPanel header() {
    JPanel header = new JPanel();
    header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
    header.setBackground(ExplorerTheme.HEADER);
    header.setBorder(BorderFactory.createEmptyBorder(12, 14, 10, 14));

    JPanel top = row();
    JLabel title = new JLabel(text("YikeLiveDialog.title", "Yike Live Center"));
    ExplorerTheme.label(title, false, title.getFont().getSize2D() + 3f, Font.BOLD);
    top.add(title, BorderLayout.WEST);
    styleIconButton(refreshButton, text("YikeLiveDialog.refresh", "Refresh"));
    refreshButton.addActionListener(e -> loadGames(true));
    top.add(refreshButton, BorderLayout.EAST);
    header.add(top);
    header.add(Box.createVerticalStrut(10));

    JPanel controls = row();
    JPanel segments = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
    segments.setOpaque(false);
    ButtonGroup group = new ButtonGroup();
    for (int i = 0; i < categories.size(); i++) {
      Category c = categories.get(i);
      JToggleButton b = new SegmentButton(c.label, i == 0, i == categories.size() - 1);
      b.setSelected(c == category);
      b.addActionListener(
          e -> {
            if (category != c) {
              category = c;
              loadGames(true);
            }
          });
      group.add(b);
      segments.add(b);
    }
    controls.add(segments, BorderLayout.WEST);
    filterField.setColumns(18);
    filterField
        .getDocument()
        .addDocumentListener(
            new DocumentListener() {
              @Override
              public void insertUpdate(DocumentEvent e) {
                updateFilter();
              }

              @Override
              public void removeUpdate(DocumentEvent e) {
                updateFilter();
              }

              @Override
              public void changedUpdate(DocumentEvent e) {
                updateFilter();
              }
            });
    controls.add(filterField, BorderLayout.EAST);
    header.add(controls);
    return header;
  }

  private JPanel center() {
    list.setCellRenderer(
        new LiveMatchRenderer(
            new String[] {
              text("YikeLiveDialog.status.live", "Live"),
              text("YikeLiveDialog.status.upcoming", "Upcoming"),
              text("YikeLiveDialog.status.finished", "Finished")
            },
            text("YikeLiveDialog.movesCount", "{0} moves"),
            text("YikeLiveDialog.viewsCount", "{0} views")));
    list.setFixedCellHeight(LiveMatchRenderer.ROW_HEIGHT);
    list.setBackground(LiveMatchRenderer.SURFACE);
    list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
    list.addMouseListener(
        new MouseAdapter() {
          @Override
          public void mouseClicked(MouseEvent e) {
            if (e.getClickCount() == 2) syncSelectedGame();
          }
        });
    list.addListSelectionListener(e -> syncButton.setEnabled(selectedGame() != null));
    list.getInputMap().put(KeyStroke.getKeyStroke("ENTER"), "syncSelectedYikeLiveGame");
    list.getActionMap()
        .put(
            "syncSelectedYikeLiveGame",
            new javax.swing.AbstractAction() {
              @Override
              public void actionPerformed(ActionEvent e) {
                syncSelectedGame();
              }
            });
    JScrollPane scroll = new JScrollPane(list);
    scroll.setBorder(BorderFactory.createEmptyBorder());
    scroll.getViewport().setBackground(LiveMatchRenderer.SURFACE);
    scroll.getVerticalScrollBar().setUnitIncrement(LiveMatchRenderer.ROW_HEIGHT / 2);
    scroll.getVerticalScrollBar().setUI(new SlimScrollBarUI(new Color(0x6B, 0x70, 0x78)));
    scroll.getVerticalScrollBar().setBackground(LiveMatchRenderer.SURFACE);
    scroll
        .getVerticalScrollBar()
        .addAdjustmentListener(
            e -> {
              javax.swing.JScrollBar bar = scroll.getVerticalScrollBar();
              boolean nearEnd =
                  bar.getValue() + bar.getVisibleAmount()
                      >= bar.getMaximum() - LiveMatchRenderer.ROW_HEIGHT;
              if (nearEnd && hasMore && !loading() && filterField.getText().isBlank()) {
                loadGames(false);
              }
            });
    center.add(scroll, "list");

    JPanel message = new JPanel(new java.awt.GridBagLayout());
    message.setBackground(LiveMatchRenderer.SURFACE);
    JPanel stack = new JPanel();
    stack.setOpaque(false);
    stack.setLayout(new BoxLayout(stack, BoxLayout.Y_AXIS));
    ExplorerTheme.label(messageLabel, true, messageLabel.getFont().getSize2D() + 1f, Font.PLAIN);
    messageLabel.setAlignmentX(CENTER_ALIGNMENT);
    retryButton.setAlignmentX(CENTER_ALIGNMENT);
    stylePrimary(retryButton);
    retryButton.addActionListener(e -> loadGames(true));
    stack.add(messageLabel);
    stack.add(Box.createVerticalStrut(12));
    stack.add(retryButton);
    message.add(stack);
    center.add(message, "message");
    return center;
  }

  private JPanel footer() {
    JPanel footer = row();
    footer.setOpaque(true);
    footer.setBackground(ExplorerTheme.HEADER);
    footer.setBorder(BorderFactory.createEmptyBorder(9, 14, 9, 14));
    ExplorerTheme.label(statusLabel, true, statusLabel.getFont().getSize2D(), Font.PLAIN);
    footer.add(statusLabel, BorderLayout.CENTER);
    JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
    buttons.setOpaque(false);
    ExplorerTheme.flat(webButton);
    webButton.addActionListener(e -> Lizzie.frame.openYikeLiveWeb());
    stylePrimary(syncButton);
    syncButton.setEnabled(false);
    syncButton.addActionListener(e -> syncSelectedGame());
    buttons.add(webButton);
    buttons.add(syncButton);
    footer.add(buttons, BorderLayout.EAST);
    return footer;
  }

  private static JPanel row() {
    JPanel p = new JPanel(new BorderLayout(10, 0));
    p.setOpaque(false);
    p.setAlignmentX(LEFT_ALIGNMENT);
    return p;
  }

  private static void styleIconButton(AbstractButton b, String tooltip) {
    ExplorerTheme.flat(b);
    b.setFont(b.getFont().deriveFont(Font.BOLD, b.getFont().getSize2D() + 4f));
    b.setToolTipText(tooltip);
    b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
  }

  private static void stylePrimary(JButton b) {
    b.setFocusable(false);
    b.setBackground(new Color(0x0F, 0x76, 0x6E));
    b.setForeground(Color.WHITE);
    b.setOpaque(true);
    b.setBorderPainted(false);
    b.setFont(b.getFont().deriveFont(Font.BOLD));
    b.setBorder(BorderFactory.createEmptyBorder(6, 16, 6, 16));
    b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
  }

  public void showAndActivate() {
    setExtendedState(restoredWindowState(getExtendedState()));
    setVisible(true);
    toFront();
    requestFocus();
  }

  static int restoredWindowState(int state) {
    return state & ~Frame.ICONIFIED;
  }

  public void refreshIfEmpty() {
    if (games.isEmpty()) loadGames(true);
  }

  public void updateSyncStatus(String url, String status) {
    if (!SwingUtilities.isEventDispatchThread()) {
      SwingUtilities.invokeLater(() -> updateSyncStatus(url, status));
      return;
    }
    if (!activeSyncUrl.isEmpty() && url != null && !activeSyncUrl.equals(url)) {
      return;
    }
    statusLabel.setText(status);
  }

  private boolean loading() {
    return worker != null && !worker.isDone();
  }

  private void loadGames(boolean reset) {
    if (loading()) {
      worker.cancel(true);
    }
    Category requested = category;
    int targetPage = reset ? 1 : page + 1;
    long targetSince = reset ? 0 : since;
    setLoading(true, text("YikeLiveDialog.loading", "Loading Yike live games..."));
    if (reset && games.isEmpty()) showMessage(text("YikeLiveDialog.loading", "Loading..."), false);

    worker =
        new SwingWorker<YikeLivePage, Void>() {
          @Override
          protected YikeLivePage doInBackground() throws Exception {
            return apiClient.fetchLiveList(requested.code, targetPage, targetSince);
          }

          @Override
          protected void done() {
            if (isCancelled() || requested != category) return;
            try {
              applyPage(get(), reset, targetPage);
            } catch (Exception e) {
              setLoading(
                  false, text("YikeLiveDialog.loadFailed", "Failed to load Yike live games"));
              if (games.isEmpty()) {
                showMessage(
                    text(
                        "YikeLiveDialog.offline",
                        "Couldn't reach Yike. Check your connection and try again."),
                    true);
              }
            }
          }
        };
    worker.execute();
  }

  /** Shows a page of games from Yike: the first page replaces the list, later ones extend it. */
  void applyPage(YikeLivePage result, boolean reset, int resultPage) {
    if (reset) games.clear();
    games.addAll(result.getGames());
    page = resultPage;
    since = result.getSince();
    hasMore = result.getGames().size() >= PAGE_SIZE;
    rebuildList(reset);
    setLoading(
        false,
        text("YikeLiveDialog.loaded", "Loaded")
            + " "
            + games.size()
            + " "
            + text("YikeLiveDialog.loadedSuffix", "games"));
  }

  private void setLoading(boolean loading, String status) {
    refreshButton.setEnabled(!loading);
    statusLabel.setText(status);
  }

  private void showMessage(String message, boolean retry) {
    messageLabel.setText(message);
    retryButton.setVisible(retry);
    centerCards.show(center, "message");
  }

  /** Shows the games that match the search, keeping the selection when possible. */
  private void rebuildList(boolean scrollToTop) {
    YikeLiveGame selected = selectedGame();
    String query = filterField.getText();
    visible.clear();
    listModel.clear();
    for (YikeLiveGame game : games) {
      LiveMatch match = LiveMatch.of(game);
      if (match.matches(query)) {
        visible.add(game);
        listModel.addElement(match);
      }
    }
    if (visible.isEmpty()) {
      showMessage(
          games.isEmpty()
              ? text("YikeLiveDialog.empty", "No games here right now.")
              : text("YikeLiveDialog.noMatch", "No games match your search."),
          games.isEmpty());
      return;
    }
    centerCards.show(center, "list");
    int index = selected == null ? -1 : visible.indexOf(selected);
    if (index >= 0) list.setSelectedIndex(index);
    if (scrollToTop) list.ensureIndexIsVisible(0);
    syncButton.setEnabled(selectedGame() != null);
  }

  private void syncSelectedGame() {
    YikeLiveGame game = selectedGame();
    if (game == null) {
      statusLabel.setText(text("YikeLiveDialog.noSelection", "Select a live game first."));
      return;
    }
    if (!canStartSync(game)) {
      activeSyncUrl = "";
      statusLabel.setText(
          text("YikeLiveDialog.syncNoSgf", "No SGF is available yet.") + " " + game.getGameName());
      return;
    }
    activeSyncUrl = game.toRoomUrl();
    statusLabel.setText(text("YikeLiveDialog.syncing", "Syncing") + ": " + game.getGameName());
    Lizzie.frame.syncOnline(activeSyncUrl);
  }

  static boolean canStartSync(YikeLiveGame game) {
    return game != null && !game.isPreviewWithoutMoves();
  }

  private YikeLiveGame selectedGame() {
    int row = list.getSelectedIndex();
    return row < 0 || row >= visible.size() ? null : visible.get(row);
  }

  private void updateFilter() {
    rebuildList(true);
  }

  private void fitOnScreen() {
    Rectangle bounds = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
    int width = Math.min(getWidth(), Math.max(1, bounds.width - 20));
    int height = Math.min(getHeight(), Math.max(1, bounds.height - 20));
    if (width != getWidth() || height != getHeight()) {
      setSize(width, height);
    }
    int x = Math.max(bounds.x, Math.min(getX(), bounds.x + bounds.width - getWidth()));
    int y = Math.max(bounds.y, Math.min(getY(), bounds.y + bounds.height - getHeight()));
    setLocation(x, y);
  }

  private String text(String key, String fallback) {
    try {
      return resourceBundle.getString(key);
    } catch (MissingResourceException e) {
      return fallback;
    }
  }

  private static class Category {
    private final String code;
    private final String label;

    private Category(String code, String label) {
      this.code = code;
      this.label = label;
    }

    @Override
    public String toString() {
      return label;
    }
  }

  /** One part of the category switch: the selected part is filled with the accent. */
  private static final class SegmentButton extends JToggleButton {
    private final boolean first;
    private final boolean last;

    SegmentButton(String text, boolean first, boolean last) {
      super(text);
      this.first = first;
      this.last = last;
      setFocusable(false);
      setContentAreaFilled(false);
      setBorderPainted(false);
      setOpaque(false);
      setForeground(ExplorerTheme.TEXT);
      setBorder(BorderFactory.createEmptyBorder(5, 14, 5, 14));
      setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    }

    @Override
    protected void paintComponent(Graphics g0) {
      Graphics2D g = (Graphics2D) g0.create();
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      int w = getWidth();
      int h = getHeight();
      int r = h;
      java.awt.geom.Area shape =
          new java.awt.geom.Area(new java.awt.geom.RoundRectangle2D.Double(0, 0, w, h - 1, r, r));
      if (!first) shape.add(new java.awt.geom.Area(new Rectangle(0, 0, w / 2, h - 1)));
      if (!last) shape.add(new java.awt.geom.Area(new Rectangle(w / 2, 0, w - w / 2, h - 1)));
      g.setColor(isSelected() ? new Color(0x0F, 0x76, 0x6E) : ExplorerTheme.TRACK);
      g.fill(shape);
      if (!last) {
        g.setColor(ExplorerTheme.HEADER);
        g.fillRect(w - 1, 4, 1, h - 9);
      }
      g.dispose();
      setForeground(isSelected() ? Color.WHITE : ExplorerTheme.TEXT);
      super.paintComponent(g0);
    }
  }

  /** A search field that shows a hint while it is empty. */
  private static final class PlaceholderField extends JTextField {
    private final String hint;

    PlaceholderField(String hint) {
      this.hint = hint;
      setBackground(ExplorerTheme.TRACK);
      setForeground(ExplorerTheme.TEXT);
      setCaretColor(ExplorerTheme.TEXT);
      setBorder(BorderFactory.createEmptyBorder(5, 10, 5, 10));
    }

    @Override
    protected void paintComponent(Graphics g0) {
      super.paintComponent(g0);
      if (!getText().isEmpty()) return;
      Graphics2D g = (Graphics2D) g0.create();
      g.setRenderingHint(
          RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      g.setColor(ExplorerTheme.MUTED);
      g.setFont(getFont());
      java.awt.Insets in = getInsets();
      g.drawString(hint, in.left, in.top + g.getFontMetrics().getAscent());
      g.dispose();
    }
  }
}
