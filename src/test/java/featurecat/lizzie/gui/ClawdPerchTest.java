package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.analysis.AutomaticQuickAnalysisTask.EndReason;
import featurecat.lizzie.gui.PerchMotion.Act;
import featurecat.lizzie.gui.PerchWatch.Event;
import featurecat.lizzie.gui.PerchWatch.Facts;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryList;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.rules.Stone;
import featurecat.lizzie.rules.Zobrist;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.ListResourceBundle;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import javax.swing.JButton;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JRootPane;
import javax.swing.SwingUtilities;
import javax.swing.event.MenuEvent;
import javax.swing.event.MenuListener;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ClawdPerchTest {
  private static final Facts FACTS = new Facts(false, 3, true, 40, 60, false, false, null);

  private final AtomicLong now = new AtomicLong(1_000_000);
  private ClawdPerch perch;

  @BeforeEach
  void setUp() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          perch = new ClawdPerch(() -> null, () -> null, now::get, new Random(7));
          perch.setBounds(0, 0, 400, ClawdPerch.MIN_HEIGHT);
          perch.setVisible(true);
        });
  }

  @AfterEach
  void tearDown() throws Exception {
    SwingUtilities.invokeAndWait(() -> perch.setShown(false));
  }

  @Test
  void aSecondBigReactionSoonAfterTheFirstIsNoReaction() throws Exception {
    onEdt(() -> perch.react(Event.BLUNDER, FACTS));
    assertEquals(Act.BLUNDER, perch.act());
    now.addAndGet(ClawdPerch.REACTION_GAP - 1);
    onEdt(() -> perch.react(Event.GREAT, FACTS));
    assertEquals(Act.BLUNDER, perch.act(), "the blunder plays on");
    now.addAndGet(1);
    onEdt(() -> perch.react(Event.GREAT, FACTS));
    assertEquals(Act.GREAT, perch.act());
  }

  @Test
  void anOrdinaryMoveOnlyInterruptsAPastime() throws Exception {
    onEdt(() -> perch.play(Act.TEA, null));
    onEdt(() -> perch.react(Event.MOVE, FACTS));
    assertEquals(Act.GLANCE, perch.act());
    onEdt(() -> perch.play(Act.CAPTURE, Boolean.TRUE));
    onEdt(() -> perch.react(Event.MOVE, FACTS));
    assertEquals(Act.CAPTURE, perch.act());
  }

  @Test
  void theSamePastimeNeverComesTwiceInARow() throws Exception {
    onEdt(() -> perch.play(Act.TEA, null));
    Set<Act> seen = EnumSet.noneOf(Act.class);
    Act[] last = {null};
    for (int i = 0; i < 300; i++) {
      onEdt(
          () -> {
            Act pick = perch.pickPastime();
            assertTrue(pick.pastime());
            if (pick != Act.STROLL) {
              assertNotEquals(last[0], pick);
            }
            last[0] = pick;
            seen.add(pick);
          });
    }
    assertTrue(seen.containsAll(EnumSet.of(Act.TEA, Act.SCROLL, Act.TAICHI, Act.CLOUD)), "" + seen);
  }

  @Test
  void theAppearanceSwitchWorksWhenTheMenusOpenFromTheWindowsMenuStrip() throws Exception {
    onEdt(
        () -> {
          JRootPane window = new JRootPane();
          window.putClientProperty(ClawdPerch.class, perch);
          JButton stripButton = new JButton("View");
          window.getContentPane().add(stripButton);
          // The menu bar is not in the window: the strip shows its menus under its own buttons.
          JMenuBar detached = new JMenuBar();
          JMenu view = new JMenu("View");
          detached.add(view);
          JMenu appearance = new JMenu("Appearance");
          view.add(appearance);
          view.getPopupMenu().setInvoker(stripButton);
          ClawdPerch.addMenuItem(appearance, BUNDLE, detached);
          for (MenuListener listener : appearance.getMenuListeners()) {
            listener.menuSelected(new MenuEvent(appearance));
          }
          JMenuItem item = appearance.getItem(appearance.getItemCount() - 1);
          assertTrue(item.isEnabled(), "the switch can be used");
          assertTrue(item.isSelected(), "Clawd shows");
          assertNull(ClawdPerch.of(detached));
          assertSame(perch, ClawdPerch.of(appearance));
        });
  }

  @Test
  void theSealIsOnlyStampedWhenQuickAnalysisFinishedTheGame() throws Exception {
    onEdt(() -> perch.analysed(EndReason.UNAVAILABLE));
    assertNull(perch.act(), "quick analysis stopped early");
    onEdt(() -> perch.analysed(EndReason.COMPLETED));
    assertEquals(Act.ANALYSED, perch.act());
  }

  @Test
  void steppingOntoTheLastMoveOfAFinishedRecordIsTheEndOfTheGame() throws Exception {
    BoardHistoryList game = finishedGame();
    BoardHistoryNode end = game.getMainEnd();
    game.setHead(end.previous().get());
    ClawdPerch watcher = watcher(game);
    onEdt(watcher::look);
    stepTo(watcher, game, end);
    assertEquals(Act.GAME_END, watcher.act());
    onEdt(() -> watcher.setShown(false));
  }

  @Test
  void movesPlayedOnPastTheEndOfAFinishedRecordAreNotItsEnd() throws Exception {
    BoardHistoryList game = finishedGame();
    BoardHistoryNode end = game.getMainEnd();
    game.setHead(end);
    ClawdPerch watcher = watcher(game);
    onEdt(watcher::look);
    onEdt(watcher::settled);
    BoardHistoryNode played = end.add(new BoardHistoryNode(position(true)));
    stepTo(watcher, game, played);
    assertNotEquals(Act.GAME_END, watcher.act());
    stepTo(watcher, game, end);
    stepTo(watcher, game, played);
    assertNotEquals(Act.GAME_END, watcher.act(), "stepping back onto it later neither");
    onEdt(() -> watcher.setShown(false));
  }

  private ClawdPerch watcher(BoardHistoryList game) throws Exception {
    ClawdPerch[] made = new ClawdPerch[1];
    onEdt(
        () -> {
          made[0] = new ClawdPerch(() -> game, () -> null, now::get, new Random(7));
          made[0].setBounds(0, 0, 400, ClawdPerch.MIN_HEIGHT);
          made[0].setVisible(true);
        });
    return made[0];
  }

  /** One step to {@code node}, then the stepping settles. */
  private void stepTo(ClawdPerch watcher, BoardHistoryList game, BoardHistoryNode node)
      throws Exception {
    now.addAndGet(ClawdPerch.REACTION_GAP);
    game.setHead(node);
    onEdt(watcher::look);
    onEdt(watcher::settled);
  }

  /** Three analysed moves and a result. */
  private static BoardHistoryList finishedGame() {
    BoardHistoryList game = new BoardHistoryList(position(true));
    BoardHistoryNode at = game.getStart();
    for (int i = 0; i < 3; i++) {
      at = at.add(new BoardHistoryNode(position(i % 2 == 1)));
    }
    game.getGameInfo().setResultNoUI("W+R");
    return game;
  }

  private static BoardData position(boolean blackToPlay) {
    Stone[] stones = new Stone[361];
    Arrays.fill(stones, Stone.EMPTY);
    return BoardData.move(
        stones,
        new int[] {3, 3},
        blackToPlay ? Stone.WHITE : Stone.BLACK,
        blackToPlay,
        new Zobrist(),
        1,
        new int[361],
        0,
        0,
        50,
        200);
  }

  private static final ListResourceBundle BUNDLE =
      new ListResourceBundle() {
        @Override
        protected Object[][] getContents() {
          return new Object[][] {{"Menu.perchClawd", "Clawd in the main window"}};
        }
      };

  private static void onEdt(Runnable action) throws Exception {
    SwingUtilities.invokeAndWait(action);
  }
}
