package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.phone.Turns;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PhoneHelperTest {
  @TempDir Path folder;

  private final List<String> done = new CopyOnWriteArrayList<>();
  private final AtomicLong clock = new AtomicLong(1_000_000);
  private Turns lizzie;
  private Turns own;

  private volatile boolean wanted = true;
  private volatile boolean old;
  private volatile boolean newer;
  private volatile int phones;
  private volatile boolean busy;
  private volatile long asked;

  private final PhoneHelper.Around around =
      new PhoneHelper.Around() {
        @Override
        public boolean isWanted() {
          return wanted;
        }

        @Override
        public PhoneHelper.Work begin() {
          done.add("begin");
          return new PhoneHelper.Work() {
            @Override
            public int phones() {
              return phones;
            }

            @Override
            public boolean isBusy() {
              return busy;
            }

            @Override
            public long asked() {
              return asked;
            }

            @Override
            public void close() {
              done.add("close");
            }

            @Override
            public void settle() {
              done.add("settle");
            }
          };
        }

        @Override
        public boolean isOld() {
          return old;
        }

        @Override
        public boolean update() {
          done.add("update");
          return newer;
        }

        @Override
        public void stayAwake() {
          done.add("awake");
        }
      };

  @BeforeEach
  void processes() {
    lizzie = new Turns(folder);
    own = new Turns(folder);
  }

  @AfterEach
  void end() throws Exception {
    own.close();
    lizzie.close();
  }

  private CompletableFuture<PhoneHelper.End> helper() {
    PhoneHelper helper = new PhoneHelper(own, around, clock::get, 1);
    return CompletableFuture.supplyAsync(
        () -> {
          try {
            return helper.live();
          } catch (Exception e) {
            throw new IllegalStateException(e);
          }
        });
  }

  private static PhoneHelper.End end(CompletableFuture<PhoneHelper.End> helper) throws Exception {
    return helper.get(20, TimeUnit.SECONDS);
  }

  private void until(String what) throws InterruptedException {
    long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
    while (!done.contains(what)) {
      assertTrue(System.nanoTime() < end, () -> what + " never came: " + done);
      Thread.sleep(1);
    }
  }

  private long times(String what) {
    return done.stream().filter(what::equals).count();
  }

  @Test
  void itAnswersWhileNoWindowIsOpenAndGivesWayToOne() throws Exception {
    CompletableFuture<PhoneHelper.End> helper = helper();
    until("begin");
    assertFalse(lizzie.takePhone());
    lizzie.openWindow();
    assertEquals(PhoneHelper.End.WINDOW, end(helper));
    assertEquals(List.of("begin", "close", "settle"), done);
    assertTrue(lizzie.takePhone());
    assertTrue(lizzie.isHelperThere(), "nobody starts another one before it has started its own");
  }

  @Test
  void whileAWindowIsOpenItWaits() throws Exception {
    lizzie.openWindow();
    lizzie.takePhone();
    CompletableFuture<PhoneHelper.End> helper = helper();
    while (!lizzie.isHelperThere()) Thread.sleep(1);
    Thread.sleep(20);
    assertEquals(List.of(), done);
    lizzie.close();
    until("begin");
    lizzie.endHelper();
    assertEquals(PhoneHelper.End.UNWANTED, end(helper));
  }

  @Test
  void whenLizzieBecameAnotherVersionMeanwhileThatOneHelpsFromNowOn() throws Exception {
    old = true;
    lizzie.openWindow();
    CompletableFuture<PhoneHelper.End> helper = helper();
    while (!lizzie.isHelperThere()) Thread.sleep(1);
    Thread.sleep(20);
    lizzie.close();
    assertEquals(PhoneHelper.End.OLD, end(helper));
    assertEquals(List.of(), done);
  }

  @Test
  void aHelperThatJustStartedIsNotReplacedAgainAndAgain() throws Exception {
    old = true;
    CompletableFuture<PhoneHelper.End> helper = helper();
    until("begin");
    lizzie.endHelper();
    assertEquals(PhoneHelper.End.UNWANTED, end(helper));
  }

  @Test
  void itGoesWhenTheUserDoesNotWantItOrAnotherIsThere() throws Exception {
    wanted = false;
    assertEquals(PhoneHelper.End.UNWANTED, end(helper()));
    own.close();
    assertTrue(lizzie.beHelper());
    CompletableFuture<PhoneHelper.End> second = helper();
    while (!second.isDone()) {
      clock.addAndGet(1000);
      Thread.sleep(1);
    }
    assertEquals(PhoneHelper.End.ANOTHER, end(second));
    assertEquals(List.of(), done);
  }

  @Test
  void aNewVersionWaitsUntilThePhoneIsQuiet() throws Exception {
    newer = true;
    phones = 1;
    asked = clock.get() + PhoneHelper.FIRST_UPDATE_MILLIS;
    CompletableFuture<PhoneHelper.End> helper = helper();
    until("update"); // at once, as a phone came
    until("awake");
    Thread.sleep(20);
    assertFalse(helper.isDone());
    busy = true;
    clock.set(asked + PhoneHelper.QUIET_MILLIS + 1);
    Thread.sleep(20);
    assertFalse(helper.isDone(), "the engine still thinks for the phone");
    busy = false;
    assertEquals(PhoneHelper.End.UPDATED, end(helper));
    assertEquals(1, times("update"));
  }

  @Test
  void withoutAPhoneItLooksForANewVersionOnceAnHour() throws Exception {
    CompletableFuture<PhoneHelper.End> helper = helper();
    until("begin");
    Thread.sleep(20);
    assertEquals(0, times("update"), "not right after Windows started");
    clock.addAndGet(PhoneHelper.FIRST_UPDATE_MILLIS);
    until("update");
    clock.addAndGet(PhoneHelper.UPDATE_MILLIS - 1000);
    Thread.sleep(20);
    assertEquals(1, times("update"));
    newer = true;
    busy = true; // with old games, which can go on later
    clock.addAndGet(1000);
    assertEquals(PhoneHelper.End.UPDATED, end(helper));
    assertEquals(0, times("awake"), "nobody asked, so this computer may fall asleep");
  }

  @Test
  void onlyItsOwnArgumentMakesAHelper() {
    assertFalse(PhoneHelper.isAsked(new String[0]));
    assertFalse(PhoneHelper.isAsked(new String[] {"game.sgf"}));
    assertTrue(PhoneHelper.isAsked(new String[] {PhoneHelper.ARGUMENT, "C:\\user data"}));
  }
}
