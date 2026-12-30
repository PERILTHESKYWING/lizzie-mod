package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.phone.Turns;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PhoneTurnTest {
  @TempDir Path folder;

  private final List<String> done = new CopyOnWriteArrayList<>();
  private Turns lizzie;
  private Turns helper;
  private PhoneTurn turn;

  @BeforeEach
  void processes() {
    lizzie = new Turns(folder);
    helper = new Turns(folder);
  }

  @AfterEach
  void end() throws Exception {
    if (turn != null) turn.close();
    lizzie.close();
    helper.close();
  }

  private void open(long patience) {
    turn =
        new PhoneTurn(
            lizzie,
            new PhoneTurn.Program() {
              @Override
              public void start() {
                done.add("start");
              }

              @Override
              public void atSignIn(boolean wanted) {
                done.add(wanted ? "with Windows" : "not with Windows");
              }
            },
            Runnable::run,
            patience,
            0);
  }

  /** Until the turn's thread has done everything so far. */
  private void settle() throws InterruptedException {
    CountDownLatch now = new CountDownLatch(1);
    turn.take(now::countDown);
    assertTrue(now.await(20, TimeUnit.SECONDS));
  }

  @Test
  void theWindowAnswersOnceTheHelperGaveWay() throws Exception {
    assertTrue(helper.takePhone());
    open(20_000);
    CountDownLatch taken = new CountDownLatch(1);
    turn.take(taken::countDown);
    while (!helper.isWindowOpen()) Thread.sleep(1);
    assertFalse(taken.await(20, TimeUnit.MILLISECONDS), "the helper still has it");
    helper.leavePhone();
    assertTrue(taken.await(20, TimeUnit.SECONDS));
    assertFalse(helper.takePhone());
  }

  @Test
  void aWindowDoesNotWaitForeverForAnother() throws Exception {
    assertTrue(helper.takePhone());
    open(0);
    settle();
    assertFalse(lizzie.takePhone());
  }

  @Test
  void theHelperIsStartedWhenItIsMissingAndWindowsKnowsIt() throws Exception {
    open(20_000);
    turn.keep(true);
    while (!done.contains("start")) Thread.sleep(1);
    assertEquals(List.of("with Windows", "start"), done);
    assertTrue(helper.beHelper());
    turn.keep(true);
    while (done.size() < 3) Thread.sleep(1);
    settle();
    assertEquals(List.of("with Windows", "start", "with Windows"), done, "one is enough");
  }

  @Test
  void withoutTheUsersWishItGoes() throws Exception {
    open(20_000);
    settle();
    turn.keep(false);
    settle();
    assertEquals(List.of("not with Windows"), done);
    assertTrue(helper.isHelperUnwanted());
    turn.keep(true);
    while (!done.contains("start")) Thread.sleep(1);
    assertFalse(helper.isHelperUnwanted());
  }
}
