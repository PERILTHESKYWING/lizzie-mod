package featurecat.lizzie.gui;

import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.rules.Stone;
import featurecat.lizzie.tsumego.TsumegoPosition;
import featurecat.lizzie.tsumego.TsumegoProblems;
import featurecat.lizzie.tsumego.TsumegoReport;
import featurecat.lizzie.tsumego.TsumegoSolution;
import featurecat.lizzie.tsumego.TsumegoSolver;
import featurecat.lizzie.util.Utils;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Window;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.text.MessageFormat;
import java.util.ResourceBundle;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.swing.BorderFactory;
import javax.swing.JDialog;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Solves the life-and-death problem on the board with the exact ko-aware solver, in the background,
 * and shows the result. The main line can be added to the game as a new branch. The dialog is
 * modal: the board cannot change under a running solve, and only one table is held at a time.
 */
public final class TsumegoSolveDialog extends JDialog {
  private static final Logger LOG = LoggerFactory.getLogger(TsumegoSolveDialog.class);

  /** How long one solve may run before it reports what it has. */
  static final long TIME_LIMIT_NANOS = 30_000_000_000L;

  /** Transposition table of 2 << 20 entries, about 50 MB. */
  private static final int TABLE_LOG2 = 20;

  /** Stack for the solver thread: the proof search recurses once per move of a line. */
  private static final long SOLVER_STACK_BYTES = 64L << 20;

  private final Board board;
  private final ResourceBundle bundle;
  private final AtomicBoolean stopped = new AtomicBoolean();
  private final JTextArea text = new JTextArea(10, 46);
  private final JFontLabel headline = new JFontLabel(" ");
  private final JFontButton showLine;
  private final JFontButton stop;
  private final JScrollPane scroll;
  private final Timer ticker;
  private final long started = System.nanoTime();
  private final BoardHistoryNode start;
  private TsumegoSolution solution;
  private boolean finished;

  private TsumegoSolveDialog(
      Window owner,
      Board board,
      ResourceBundle bundle,
      TsumegoPosition position,
      byte toMove,
      String header) {
    super(owner, bundle.getString("TsumegoSolve.title"), ModalityType.APPLICATION_MODAL);
    this.board = board;
    this.bundle = bundle;
    this.start = board.getHistory().getCurrentHistoryNode();
    setDefaultCloseOperation(DISPOSE_ON_CLOSE);
    text.setEditable(false);
    text.setFocusable(false);
    text.setLineWrap(true);
    text.setWrapStyleWord(true);
    text.setOpaque(false);
    text.setBorder(BorderFactory.createEmptyBorder(4, 12, 8, 12));
    JFontLabel title = new JFontLabel(header);
    title.setBorder(BorderFactory.createEmptyBorder(10, 12, 2, 12));
    headline.setFont(headline.getFont().deriveFont(Font.BOLD, headline.getFont().getSize2D() + 6));
    headline.setBorder(BorderFactory.createEmptyBorder(4, 12, 4, 12));
    JPanel top = new JPanel(new BorderLayout());
    top.add(title, BorderLayout.NORTH);
    top.add(headline, BorderLayout.SOUTH);
    showLine = new JFontButton(bundle.getString("TsumegoSolve.showLine"));
    showLine.setEnabled(false);
    stop = new JFontButton(bundle.getString("TsumegoSolve.cancel"));
    JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
    buttons.add(showLine);
    buttons.add(stop);
    scroll = new JScrollPane(text);
    scroll.setBorder(BorderFactory.createEmptyBorder());
    scroll.setOpaque(false);
    scroll.getViewport().setOpaque(false);
    getContentPane().add(top, BorderLayout.NORTH);
    getContentPane().add(scroll, BorderLayout.CENTER);
    getContentPane().add(buttons, BorderLayout.SOUTH);
    ticker = new Timer(250, e -> showProgress());
    stop.addActionListener(
        e -> {
          if (finished) {
            dispose();
          } else {
            stopped.set(true);
            stop.setEnabled(false);
            stop.setText(bundle.getString("TsumegoSolve.stopping"));
          }
        });
    addWindowListener(
        new WindowAdapter() {
          @Override
          public void windowClosing(WindowEvent e) {
            stopped.set(true);
          }

          @Override
          public void windowClosed(WindowEvent e) {
            stopped.set(true);
            ticker.stop();
          }
        });
    showLine.addActionListener(
        e -> {
          showMainLine(toMove);
          dispose();
        });
    ticker.start();
    pack();
    setLocationRelativeTo(owner);
    solveInBackground(position, toMove);
  }

  /**
   * Opens the solver for the board's current position.
   *
   * @param blackToPlay null to keep the side to move of the board
   * @param attacker {@link TsumegoPosition#BLACK}, {@link TsumegoPosition#WHITE}, or {@link
   *     TsumegoPosition#EMPTY} to detect it
   * @return false, after telling the user, when the board holds no problem to solve
   */
  public static boolean open(
      Window owner, Board board, ResourceBundle bundle, Boolean blackToPlay, byte attacker) {
    TsumegoPosition position =
        TsumegoProblems.fromColumns(
            Board.boardWidth, Board.boardHeight, columns(board.getStones()), attacker);
    String refusal = refusal(bundle, position);
    if (refusal != null) {
      Utils.showMsg(refusal);
      return false;
    }
    boolean black = blackToPlay != null ? blackToPlay : board.getHistory().isBlacksTurn();
    byte toMove = black ? TsumegoPosition.BLACK : TsumegoPosition.WHITE;
    String header =
        MessageFormat.format(
            bundle.getString("TsumegoSolve.toPlay"),
            colourName(bundle, toMove),
            colourName(bundle, position.attacker()));
    new TsumegoSolveDialog(owner, board, bundle, position, toMove, header).setVisible(true);
    return true;
  }

  /** Why {@code position} cannot be solved, or null when it is worth trying. */
  static String refusal(ResourceBundle bundle, TsumegoPosition position) {
    if (position == null) {
      return bundle.getString("TsumegoSolve.noStones");
    }
    int empty = TsumegoProblems.emptyPoints(position);
    return empty <= TsumegoProblems.MAX_EMPTY
        ? null
        : MessageFormat.format(bundle.getString("TsumegoSolve.tooOpen"), empty);
  }

  static byte[] columns(Stone[] stones) {
    byte[] out = new byte[stones.length];
    for (int i = 0; i < stones.length; i++) {
      Stone s = stones[i];
      out[i] =
          s == Stone.BLACK
              ? TsumegoPosition.BLACK
              : s == Stone.WHITE ? TsumegoPosition.WHITE : TsumegoPosition.EMPTY;
    }
    return out;
  }

  private static String colourName(ResourceBundle bundle, byte colour) {
    return bundle.getString(
        colour == TsumegoPosition.BLACK ? "TsumegoSolve.black" : "TsumegoSolve.white");
  }

  private void solveInBackground(TsumegoPosition position, byte toMove) {
    Runnable solve =
        () -> {
          TsumegoSolution result = null;
          boolean failed = false;
          try {
            TsumegoSolver solver = new TsumegoSolver(Long.MAX_VALUE, TABLE_LOG2);
            solver.setCancelled(
                () -> stopped.get() || System.nanoTime() - started > TIME_LIMIT_NANOS);
            result = solver.solve(position, toMove);
          } catch (RuntimeException | StackOverflowError | OutOfMemoryError e) {
            LOG.warn("Tsumego solver failed", e);
            failed = true;
          }
          TsumegoSolution done = result;
          boolean error = failed;
          SwingUtilities.invokeLater(() -> finish(done, error, position, toMove));
        };
    Thread worker = new Thread(null, solve, "tsumego-solver", SOLVER_STACK_BYTES);
    worker.setDaemon(true);
    worker.start();
  }

  private void showProgress() {
    if (!finished) {
      long seconds = (System.nanoTime() - started) / 1_000_000_000L;
      text.setText(MessageFormat.format(bundle.getString("TsumegoSolve.solving"), seconds));
    }
  }

  private void finish(
      TsumegoSolution result, boolean failed, TsumegoPosition position, byte toMove) {
    ticker.stop();
    finished = true;
    if (!isDisplayable()) {
      return;
    }
    stop.setEnabled(true);
    stop.setText(bundle.getString("TsumegoSolve.close"));
    if (result == null) {
      text.setText(bundle.getString(failed ? "TsumegoSolve.failed" : "TsumegoSolve.unproven"));
      fitText();
      return;
    }
    solution = result;
    TsumegoReport report = new TsumegoReport(bundle::getString);
    boolean attackerToMove = toMove == position.attacker();
    headline.setText(report.headline(result, attackerToMove, colourName(bundle, toMove)));
    StringBuilder b = new StringBuilder();
    double seconds = (System.nanoTime() - started) / 1e9;
    for (String line : report.details(result, position.height(), seconds, stopped.get())) {
      b.append(b.length() == 0 ? "" : "\n").append(line);
    }
    text.setText(b.toString());
    text.setCaretPosition(0);
    showLine.setEnabled(!result.mainLine().isEmpty());
    fitText();
  }

  /** Grows the dialog so the whole result shows without scrolling, up to most of the screen. */
  private void fitText() {
    int width = scroll.getViewport().getWidth();
    if (width <= 0) {
      return;
    }
    text.setSize(width, Short.MAX_VALUE);
    int extra = text.getPreferredSize().height - scroll.getViewport().getHeight();
    int max = (int) (getGraphicsConfiguration().getBounds().height * 0.8);
    if (extra > 0) {
      setSize(getWidth(), Math.min(getHeight() + extra, max));
      validate();
    }
  }

  /**
   * Adds the main line to the game as a new branch from the solved position, then steps back to
   * where it started. A ko retake that follows a ko threat elsewhere is shown as two passes (the
   * threat and its answer) before the retake.
   */
  private void showMainLine(byte toMove) {
    TsumegoSolution s = solution;
    if (s == null || s.mainLine().isEmpty()) {
      return;
    }
    board.moveToAnyPosition(start);
    Stone colour = toMove == TsumegoPosition.BLACK ? Stone.BLACK : Stone.WHITE;
    boolean first = true;
    for (int[] move : s.mainLine()) {
      if (move == null) {
        board.pass(colour, first);
      } else {
        if (move.length > 2 && move[2] == 1) {
          board.pass(colour, first);
          board.pass(colour.opposite(), false);
          first = false;
        }
        board.place(move[0], move[1], colour, first);
      }
      first = false;
      colour = colour.opposite();
    }
    board.moveToAnyPosition(start);
  }
}
