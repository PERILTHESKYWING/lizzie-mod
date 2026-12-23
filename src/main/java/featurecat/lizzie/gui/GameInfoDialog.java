/*
 * Created by JFormDesigner on Wed Apr 04 22:17:33 CEST 2018
 */

package featurecat.lizzie.gui;

import featurecat.lizzie.Lizzie;
import featurecat.lizzie.analysis.GameInfo;
import featurecat.lizzie.rules.BoardHistoryList;
import featurecat.lizzie.rules.RootGameDetails;
import featurecat.lizzie.rules.SgfText;
import java.awt.*;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.text.DecimalFormat;
import java.util.Map;
import java.util.ResourceBundle;
import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.*;

/**
 * @author unknown
 */
public class GameInfoDialog extends JDialog {
  // create formatters
  public static final DecimalFormat FORMAT_HANDICAP = new DecimalFormat("0");
  private final ResourceBundle resourceBundle = Lizzie.resourceBundle;
  private static final Color TARGET_GOLD = new Color(185, 156, 93);
  private Border komiOriginalBorder;
  private Timer komiHighlightTimer;
  private Timer komiNavigationTimer;
  private boolean komiNavigationPending;
  private boolean komiInitialFocus;

  static {
    FORMAT_HANDICAP.setMaximumIntegerDigits(1);
  }

  private JPanel dialogPane = new JPanel();
  private JPanel contentPanel = new JPanel();
  private JPanel buttonBar = new JPanel();
  private JFontButton okButton = new JFontButton();

  private JFontTextField textFieldBlack;
  private JFontTextField textFieldWhite;
  private JFontTextField textFieldKomi;
  private JFontTextField textFieldHandicap;

  private static final int NAME_COLUMNS = 16;
  private static final int RANK_COLUMNS = 5;
  private final JFontTextField blackRank = new JFontTextField();
  private final JFontTextField whiteRank = new JFontTextField();
  private final JFontTextField event = new JFontTextField();
  private final JFontTextField date = new JFontTextField();
  private final JFontTextField result = new JFontTextField();

  private GameInfo gameInfo;

  public GameInfoDialog() {
    super(Lizzie.frame);
    initComponents();
    setFocusTraversalPolicy(
        new LayoutFocusTraversalPolicy() {
          @Override
          public Component getDefaultComponent(Container focusCycleRoot) {
            return komiInitialFocus ? textFieldKomi : super.getDefaultComponent(focusCycleRoot);
          }
        });
    addWindowFocusListener(
        new WindowAdapter() {
          @Override
          public void windowGainedFocus(WindowEvent event) {
            SwingUtilities.invokeLater(GameInfoDialog.this::applyKomiNavigation);
          }
        });
    textFieldKomi.addFocusListener(
        new FocusAdapter() {
          @Override
          public void focusGained(FocusEvent event) {
            finishKomiNavigation();
          }
        });
  }

  private void initComponents() {
    setMinimumSize(new Dimension(100, 100));
    setResizable(false);
    setTitle(resourceBundle.getString("GameInfoDialog.title")); // "棋局信息");
    setModal(true);
    setAlwaysOnTop(Lizzie.frame.isAlwaysOnTop());
    Container contentPane = getContentPane();
    contentPane.setLayout(new BorderLayout());
    try {
      this.setIconImage(ImageIO.read(MoreEngines.class.getResourceAsStream("/assets/logo.png")));
    } catch (IOException e) {
      e.printStackTrace();
    }
    initDialogPane(contentPane);

    pack();
    setLocationRelativeTo(getOwner());
  }

  private void initDialogPane(Container contentPane) {
    dialogPane.setBorder(new EmptyBorder(12, 12, 12, 12));
    dialogPane.setLayout(new BorderLayout());

    initContentPanel();
    initButtonBar();

    contentPane.add(dialogPane, BorderLayout.CENTER);
  }

  private void initContentPanel() {
    contentPanel.setLayout(new GridBagLayout());

    textFieldWhite = new JFontTextField();
    textFieldBlack = new JFontTextField();
    textFieldKomi = new JFontTextField();
    textFieldKomi.setDocument(new KomiDocument(true));
    textFieldHandicap = new JFontTextField();
    textFieldHandicap.setDocument(new IntDocument());
    textFieldHandicap.setEditable(false);

    blackRank.setColumns(RANK_COLUMNS);
    whiteRank.setColumns(RANK_COLUMNS);
    textFieldBlack.setColumns(NAME_COLUMNS);
    textFieldWhite.setColumns(NAME_COLUMNS);

    addRow(0, "GameInfoDialog.black", textFieldBlack, blackRank);
    addRow(1, "GameInfoDialog.white", textFieldWhite, whiteRank);
    addRow(2, "GameInfoDialog.event", event, null);
    addRow(3, "GameInfoDialog.date", date, null);
    addRow(4, "GameInfoDialog.result", result, null);
    addRow(5, "GameInfoDialog.komi", textFieldKomi, null);
    addRow(6, "GameInfoDialog.handicap", textFieldHandicap, null);

    dialogPane.add(contentPanel, BorderLayout.CENTER);
    AccessibilitySupport.applyToTree(this);
    AccessibilitySupport.installEscapeToClose(getRootPane(), this);
  }

  /** One labelled field; {@code rank} stands behind it, or the field takes the whole row. */
  private void addRow(int row, String labelKey, JFontTextField field, JFontTextField rank) {
    JFontLabel label = new JFontLabel(resourceBundle.getString(labelKey));
    GridBagConstraints at = new GridBagConstraints();
    at.gridy = row;
    at.anchor = GridBagConstraints.WEST;
    at.fill = GridBagConstraints.HORIZONTAL;
    at.insets = new Insets(0, 0, 6, 10);
    contentPanel.add(label, at);
    at.weightx = 1;
    at.gridwidth = rank == null ? GridBagConstraints.REMAINDER : 1;
    at.insets = new Insets(0, 0, 6, rank == null ? 0 : 10);
    contentPanel.add(field, at);
    AccessibilitySupport.labelFor(label, field, label.getText());
    if (rank != null) {
      JFontLabel rankLabel = new JFontLabel(resourceBundle.getString("GameInfoDialog.rank"));
      at.weightx = 0;
      at.insets = new Insets(0, 0, 6, 6);
      contentPanel.add(rankLabel, at);
      at.insets = new Insets(0, 0, 6, 0);
      contentPanel.add(rank, at);
      AccessibilitySupport.labelFor(rankLabel, rank, label.getText() + " " + rankLabel.getText());
    }
  }

  private void initButtonBar() {
    buttonBar.setBorder(new EmptyBorder(12, 0, 0, 0));
    buttonBar.setLayout(new GridBagLayout());
    ((GridBagLayout) buttonBar.getLayout()).columnWidths = new int[] {0, 80};
    ((GridBagLayout) buttonBar.getLayout()).columnWeights = new double[] {1.0, 0.0};

    // ---- okButton ----
    okButton.setText(resourceBundle.getString("GameInfoDialog.okButton")); // "确定");
    okButton.addActionListener(e -> apply());

    buttonBar.add(
        okButton,
        new GridBagConstraints(
            1,
            0,
            1,
            1,
            0.0,
            0.0,
            GridBagConstraints.CENTER,
            GridBagConstraints.BOTH,
            new Insets(0, 0, 0, 0),
            0,
            0));

    dialogPane.add(buttonBar, BorderLayout.SOUTH);
    getRootPane().setDefaultButton(okButton);
  }

  public void setGameInfo(GameInfo gameInfo) {
    this.gameInfo = gameInfo;

    textFieldBlack.setText(gameInfo.getPlayerBlack());
    textFieldWhite.setText(gameInfo.getPlayerWhite());
    textFieldHandicap.setText(FORMAT_HANDICAP.format(gameInfo.getHandicap()));
    textFieldKomi.setText(String.valueOf(gameInfo.getKomi()));
    date.setText(SgfText.unescape(gameInfo.getDate()));
    result.setText(gameInfo.getResult());
    RootGameDetails details = RootGameDetails.of(rootProperties());
    blackRank.setText(details.blackRank());
    whiteRank.setText(details.whiteRank());
    event.setText(details.event());
  }

  void locateKomi() {
    komiInitialFocus = true;
    komiNavigationPending = true;
    SwingUtilities.invokeLater(this::applyKomiNavigation);
  }

  private void applyKomiNavigation() {
    if (!komiNavigationPending || !isShowing()) return;
    if (komiNavigationTimer == null) {
      int[] attempts = {0};
      komiNavigationTimer =
          new Timer(
              50,
              event -> {
                if (++attempts[0] > 40 || !komiNavigationPending || !isShowing()) {
                  stopKomiNavigationTimer();
                  return;
                }
                applyKomiNavigation();
              });
      komiNavigationTimer.start();
    }
    if (!isFocused()) return;
    textFieldKomi.requestFocusInWindow();
    if (textFieldKomi.isFocusOwner()) finishKomiNavigation();
  }

  private void stopKomiNavigationTimer() {
    if (komiNavigationTimer != null) komiNavigationTimer.stop();
    komiNavigationTimer = null;
  }

  private void finishKomiNavigation() {
    if (!komiNavigationPending || !isShowing() || !textFieldKomi.isFocusOwner()) return;
    komiNavigationPending = false;
    stopKomiNavigationTimer();
    clearKomiHighlight();
    komiOriginalBorder = textFieldKomi.getBorder();
    textFieldKomi.setBorder(
        BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(TARGET_GOLD, 2), komiOriginalBorder));
    komiHighlightTimer = new Timer(2400, event -> clearKomiHighlight());
    komiHighlightTimer.setRepeats(false);
    komiHighlightTimer.start();
    textFieldKomi.selectAll();
  }

  private void clearKomiHighlight() {
    if (komiHighlightTimer != null) komiHighlightTimer.stop();
    komiHighlightTimer = null;
    if (komiOriginalBorder != null && textFieldKomi != null) {
      textFieldKomi.setBorder(komiOriginalBorder);
      textFieldKomi.repaint();
    }
    komiOriginalBorder = null;
  }

  @Override
  public void dispose() {
    komiNavigationPending = false;
    komiInitialFocus = false;
    stopKomiNavigationTimer();
    clearKomiHighlight();
    super.dispose();
  }

  @Override
  public void setVisible(boolean visible) {
    if (!visible) {
      komiNavigationPending = false;
      komiInitialFocus = false;
      stopKomiNavigationTimer();
      clearKomiHighlight();
    }
    super.setVisible(visible);
  }

  /** The root node's SGF properties of the game on the board. */
  private static Map<String, String> rootProperties() {
    return Lizzie.board.getHistory().getStart().getData().getProperties();
  }

  /** The komi typed in, or the one the game has when the field holds no number. */
  static double komiOr(String text, double current) {
    try {
      return Double.parseDouble(text.trim());
    } catch (NumberFormatException e) {
      return current;
    }
  }

  void setKomiTextForTest(String komi) {
    textFieldKomi.setText(komi);
  }

  public void apply() {
    if (featurecat.lizzie.fox.FoxLiveSession.rejectOrdinaryMutation()) return;
    if (gameInfo != Lizzie.board.getHistory().getGameInfo()) {
      setVisible(false);
      return;
    }
    // validate data
    String playerBlack = textFieldBlack.getText();
    String playerWhite = textFieldWhite.getText();
    Lizzie.frame.setPlayers(playerWhite, playerBlack);
    // apply new values
    gameInfo.setPlayerBlack(playerBlack);
    gameInfo.setPlayerWhite(playerWhite);
    new RootGameDetails(blackRank.getText(), whiteRank.getText(), event.getText())
        .writeTo(rootProperties());
    gameInfo.setDate(date.getText().isBlank() ? null : SgfText.escape(date.getText().strip()));
    if (!result.getText().strip().equals(gameInfo.getResult())) {
      gameInfo.setResult(result.getText().strip());
    }
    double requestedKomi = komiOr(textFieldKomi.getText(), gameInfo.getKomi());
    boolean komiChanged = Math.abs(requestedKomi - gameInfo.getKomi()) > 1e-6;
    BoardHistoryList history = Lizzie.board.getHistory();
    if (!Menu.submitEngineGameKomi(requestedKomi) && komiChanged) {
      // The game keeps the komi even when the engine cannot take it now; results of the old
      // komi are stale either way.
      gameInfo.setKomi(requestedKomi);
      Lizzie.board.clearBestMovesAfter(history.getStart());
      Menu.applyOrdinaryKomi(requestedKomi, true);
    }
    history.setGameInfo(gameInfo);
    // close window
    setVisible(false);
  }
}
