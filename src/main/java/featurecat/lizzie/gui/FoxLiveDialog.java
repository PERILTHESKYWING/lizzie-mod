package featurecat.lizzie.gui;

import featurecat.lizzie.Lizzie;
import featurecat.lizzie.analysis.GetFoxRequest;
import featurecat.lizzie.fox.FoxLiveWatcher;
import featurecat.lizzie.fox.FoxShareLink;
import featurecat.lizzie.fox.FoxWatchedGame;
import java.awt.BorderLayout;
import java.awt.Cursor;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Frame;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.MissingResourceException;
import java.util.ResourceBundle;
import java.util.function.UnaryOperator;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Follows Fox games live from their share links, in the same look as the Yike Live Center. Fox only
 * lists live games to signed-in players, so a game is chosen in the Fox app (Share, copy link) and
 * pasted here; it is then watched without signing in, like Fox's own share page.
 */
public class FoxLiveDialog extends JFrame {
  private static final long serialVersionUID = 1L;
  private static final Logger LOGGER = LoggerFactory.getLogger(FoxLiveDialog.class);

  private final ResourceBundle bundle = Lizzie.resourceBundle;
  private final JTextField linkField =
      new LiveUi.HintField(text("FoxLiveDialog.link", "Paste a Fox share link"));
  private final JButton followButton = new JButton(text("FoxLiveDialog.follow", "Follow"));
  private final JButton stopButton = new JButton(text("FoxLiveDialog.stop", "Stop"));
  private final JLabel statusLabel = new JLabel(" ");
  private final DefaultListModel<LiveMatch> listModel = new DefaultListModel<>();
  private final JList<LiveMatch> list = new JList<>(listModel);
  private final JLabel emptyLabel = new JLabel("", SwingConstants.CENTER);

  /** The links of the cards, in list order. */
  private final List<FoxShareLink> links = new ArrayList<>();

  private final LizzieFrame frame;
  private final FoxLiveApply board;
  private FoxLiveWatcher watcher;
  private FoxShareLink following;

  /** Whether the game that is followed is still being played. */
  private boolean live;

  public FoxLiveDialog(
      LizzieFrame frame,
      java.util.function.Supplier<featurecat.lizzie.rules.BoardHistoryList> history) {
    this.frame = frame;
    this.board = new FoxLiveApply(frame, history);
    setTitle(text("FoxLiveDialog.title", "Fox Live"));
    setAlwaysOnTop(frame.isAlwaysOnTop());
    setDefaultCloseOperation(HIDE_ON_CLOSE);
    JPanel root = new JPanel(new BorderLayout());
    root.setBackground(LiveMatchRenderer.SURFACE);
    root.add(header(), BorderLayout.NORTH);
    root.add(center(), BorderLayout.CENTER);
    root.add(footer(), BorderLayout.SOUTH);
    setContentPane(root);
    AccessibilitySupport.named(
        linkField,
        text("FoxLiveDialog.link", "Paste a Fox share link"),
        text("FoxLiveDialog.hint", ""));
    AccessibilitySupport.applyToTree(getContentPane());
    AccessibilitySupport.installEscapeToClose(getRootPane(), this);
    setSize(700, 520);
    setLocationRelativeTo(frame);
  }

  private JPanel header() {
    JPanel header = new JPanel();
    header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
    header.setBackground(ExplorerTheme.HEADER);
    header.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
    JLabel title = new JLabel(text("FoxLiveDialog.title", "Fox Live"));
    ExplorerTheme.label(title, false, title.getFont().getSize2D() + 3f, Font.BOLD);
    title.setAlignmentX(LEFT_ALIGNMENT);
    header.add(title);
    header.add(Box.createVerticalStrut(4));
    JLabel hint =
        new JLabel(
            "<html>"
                + text(
                    "FoxLiveDialog.hint",
                    "In the Fox app, open the game, tap Share and copy the link, then paste it"
                        + " here. Games are watched without signing in.")
                + "</html>");
    ExplorerTheme.label(hint, true, hint.getFont().getSize2D(), Font.PLAIN);
    hint.setAlignmentX(LEFT_ALIGNMENT);
    header.add(hint);
    header.add(Box.createVerticalStrut(10));
    JPanel row = new JPanel(new BorderLayout(8, 0));
    row.setOpaque(false);
    row.setAlignmentX(LEFT_ALIGNMENT);
    row.add(linkField, BorderLayout.CENTER);
    LiveUi.primary(followButton);
    followButton.addActionListener(e -> follow(linkField.getText()));
    linkField.addActionListener(e -> follow(linkField.getText()));
    row.add(followButton, BorderLayout.EAST);
    header.add(row);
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
            int i = list.getSelectedIndex();
            if (e.getClickCount() == 2 && i >= 0 && i < links.size()) start(links.get(i));
          }
        });
    JScrollPane scroll = new JScrollPane(list);
    scroll.setBorder(BorderFactory.createEmptyBorder());
    scroll.getViewport().setBackground(LiveMatchRenderer.SURFACE);
    scroll.getVerticalScrollBar().setUI(new SlimScrollBarUI(LiveMatchRenderer.FINISHED));
    JPanel center = new JPanel(new BorderLayout());
    center.setBackground(LiveMatchRenderer.SURFACE);
    ExplorerTheme.label(emptyLabel, true, emptyLabel.getFont().getSize2D(), Font.PLAIN);
    emptyLabel.setText(text("FoxLiveDialog.empty", "Games you follow appear here."));
    center.add(emptyLabel, BorderLayout.NORTH);
    emptyLabel.setBorder(BorderFactory.createEmptyBorder(18, 0, 0, 0));
    center.add(scroll, BorderLayout.CENTER);
    return center;
  }

  private JPanel footer() {
    JPanel footer = new JPanel(new BorderLayout(10, 0));
    footer.setBackground(ExplorerTheme.HEADER);
    footer.setBorder(BorderFactory.createEmptyBorder(9, 14, 9, 14));
    ExplorerTheme.label(statusLabel, true, statusLabel.getFont().getSize2D(), Font.PLAIN);
    footer.add(statusLabel, BorderLayout.CENTER);
    JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
    buttons.setOpaque(false);
    ExplorerTheme.flat(stopButton);
    stopButton.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    stopButton.setEnabled(false);
    stopButton.addActionListener(e -> stopFollowing());
    buttons.add(stopButton);
    footer.add(buttons, BorderLayout.EAST);
    return footer;
  }

  public void showAndActivate() {
    setExtendedState(getExtendedState() & ~Frame.ICONIFIED);
    setVisible(true);
    toFront();
    if (linkField.getText().isBlank()) {
      FoxShareLink copied = FoxShareLink.find(clipboardText());
      if (copied != null) linkField.setText(clipboardText().trim());
    }
    linkField.requestFocusInWindow();
  }

  private void follow(String text) {
    FoxShareLink link = FoxShareLink.find(text);
    if (link == null) {
      statusLabel.setText(
          text("FoxLiveDialog.badLink", "That doesn't look like a Fox share link."));
      return;
    }
    start(link);
  }

  private void start(FoxShareLink link) {
    stopWatcher();
    following = link;
    board.reset();
    if (LizzieFrame.onlineDialog != null) LizzieFrame.onlineDialog.stopSync(); // not both at once
    int index = links.indexOf(link);
    if (index < 0) {
      links.add(0, link);
      listModel.add(0, card(link, null, true));
      index = 0;
    }
    list.setSelectedIndex(index);
    emptyLabel.setVisible(false);
    stopButton.setEnabled(true);
    if (!link.live()) {
      loadRecord(link);
      return;
    }
    FoxLiveWatcher w =
        new FoxLiveWatcher(
            link,
            new FoxLiveWatcher.Listener() {
              @Override
              public void state(FoxLiveWatcher.State state) {
                SwingUtilities.invokeLater(() -> stateChanged(link, state));
              }

              @Override
              public void game(FoxWatchedGame game) {
                String sgf = game.toSgf();
                int moves = game.moveCount();
                int size = sgf.contains("SZ[9]") ? 9 : sgf.contains("SZ[13]") ? 13 : 19;
                LiveMatch match = card(link, game, !game.finished());
                SwingUtilities.invokeLater(
                    () -> {
                      if (following != link) return;
                      if (!board.apply(sgf, moves, size)) stopFollowing();
                      replaceCard(link, match);
                    });
              }
            });
    watcher = w;
    w.start();
  }

  private void stateChanged(FoxShareLink link, FoxLiveWatcher.State state) {
    if (following != link) return;
    if (board.showsOtherGame()) { // its record must not replace the game opened meanwhile
      stopFollowing();
      return;
    }
    live =
        state == FoxLiveWatcher.State.WATCHING
            || live && state == FoxLiveWatcher.State.RECONNECTING;
    switch (state) {
      case CONNECTING -> status("FoxLiveDialog.connecting", "Connecting to Fox...");
      case WATCHING ->
          status("FoxLiveDialog.watching", "Watching live. New moves appear on the board.");
      case RECONNECTING -> status("FoxLiveDialog.reconnecting", "Connection lost, reconnecting...");
      case FINISHED -> {
        status("FoxLiveDialog.finished", "The game has finished.");
        stopButton.setEnabled(false);
      }
      case NOT_FOUND -> {
        if (!link.chessId().isEmpty()) {
          loadRecord(link); // the room has closed: the finished record is still there
        } else {
          status("FoxLiveDialog.notFound", "This game's room has closed.");
          stopButton.setEnabled(false);
        }
      }
      case STOPPED -> {} // stopFollowing says so
    }
  }

  private void loadRecord(FoxShareLink link) {
    loadRecord(
        link,
        chessId -> {
          GetFoxRequest fox = new GetFoxRequest(null);
          try {
            return fox.gameSgf(chessId);
          } finally {
            fox.shutdown();
          }
        });
  }

  void loadRecord(FoxShareLink link, UnaryOperator<String> recordOf) {
    live = false; // also when a live game was followed until now
    status("FoxLiveDialog.loadingRecord", "Loading the game record...");
    Thread t =
        new Thread(
            () -> {
              String sgf = recordOrNull(link, recordOf);
              SwingUtilities.invokeLater(
                  () -> {
                    if (following != link) return;
                    stopButton.setEnabled(false);
                    if (sgf == null || sgf.isBlank()) {
                      status(
                          "FoxLiveDialog.recordFailed", "Couldn't load the game record from Fox.");
                      return;
                    }
                    frame.loadSgfString(sgf, 0, true, false, null);
                    status("FoxLiveDialog.recordLoaded", "Game record loaded.");
                  });
            },
            "fox-record");
    t.setDaemon(true);
    t.start();
  }

  private static String recordOrNull(FoxShareLink link, UnaryOperator<String> recordOf) {
    try {
      return recordOf.apply(link.chessId());
    } catch (RuntimeException e) {
      LOGGER.info("Fox game record {} could not be loaded", link.chessId(), e);
      return null;
    }
  }

  /** The board follows a game that is still being played. */
  boolean isLive() {
    return live && !board.showsOtherGame();
  }

  /** Stops following, for example because another live sync starts. */
  public void stopFollowing() {
    boolean active = following != null && stopButton.isEnabled();
    stopWatcher();
    following = null; // the watcher's own "stopped" comes later and is ignored
    live = false;
    stopButton.setEnabled(false);
    if (active) status("FoxLiveDialog.stopped", "Stopped following.");
  }

  private void stopWatcher() {
    if (watcher != null) {
      watcher.stop();
      watcher = null;
    }
  }

  private void replaceCard(FoxShareLink link, LiveMatch match) {
    int i = links.indexOf(link);
    if (i >= 0) listModel.set(i, match);
  }

  /** A card for the list: from the game when known, else from the link. */
  static LiveMatch card(FoxShareLink link, FoxWatchedGame game, boolean live) {
    String title = game != null && !game.title().isEmpty() ? game.title() : link.title();
    if (title.isEmpty()) title = "Fox";
    return new LiveMatch(
        live ? LiveMatch.Status.LIVE : LiveMatch.Status.FINISHED,
        title,
        game == null ? "" : game.black(),
        game == null ? "" : game.blackRank(),
        game == null ? "" : game.white(),
        game == null ? "" : game.whiteRank(),
        game == null ? 0 : game.moveCount(),
        -1,
        0,
        "",
        game == null || !game.finished()
            ? ""
            : game.winner() == 1 ? "B+" : game.winner() == 2 ? "W+" : "",
        false);
  }

  private void status(String key, String fallback) {
    statusLabel.setText(text(key, fallback));
  }

  private static String clipboardText() {
    try {
      Object data =
          Toolkit.getDefaultToolkit().getSystemClipboard().getData(DataFlavor.stringFlavor);
      return data instanceof String s ? s : "";
    } catch (Exception | Error e) {
      return "";
    }
  }

  private String text(String key, String fallback) {
    try {
      return bundle.getString(key);
    } catch (MissingResourceException | NullPointerException e) {
      return fallback;
    }
  }
}
