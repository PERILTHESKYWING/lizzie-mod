package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.gui.PerchMotion.Act;
import featurecat.lizzie.gui.PerchWatch.Event;
import featurecat.lizzie.gui.PerchWatch.Facts;
import java.util.EnumSet;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import javax.swing.SwingUtilities;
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

  private static void onEdt(Runnable action) throws Exception {
    SwingUtilities.invokeAndWait(action);
  }
}
