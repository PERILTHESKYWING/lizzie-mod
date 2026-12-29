package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.boss.BoardFight;
import featurecat.lizzie.boss.Boss;
import featurecat.lizzie.boss.BossBook;
import featurecat.lizzie.boss.Challenge;
import featurecat.lizzie.boss.Climb;
import featurecat.lizzie.boss.Fight;
import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyQuery;
import java.awt.Component;
import java.awt.Container;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import javax.swing.SwingUtilities;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BossRoomTest {
  private static final int LEVEL = 20;

  @TempDir Path folder;

  /** How the game stands for Black, who the player is: the answer to every question. */
  private volatile double lead = -4;

  private FakePracticeDesk desk;
  private BossBook book;
  private BossRoom room;

  @BeforeEach
  void open() throws Exception {
    desk = new FakePracticeDesk(folder, Answers::new);
    StringBuilder starts = new StringBuilder();
    for (Boss boss : List.of(Boss.TORTOISE, Boss.MONKEY)) {
      starts.append(start(boss, "g1").json()).append('\n');
    }
    Files.writeString(folder.resolve("challenges.jsonl"), starts);
    book = new BossBook(folder.resolve("fights.json"));
    onEvents(
        () -> {
          room = new BossRoom(desk, book, new BossArena(desk, book, folder), BossSound.NONE);
          room.setSize(1280, 800);
          room.mountain();
          lay(room);
        });
  }

  @AfterEach
  void close() throws Exception {
    onEvents(() -> room.rest());
    // The last answer may still be on its way to the folder that JUnit deletes next.
    desk.close();
  }

  private static Challenge start(Boss boss, String id) {
    GameMetadata info =
        new GameMetadata("A", "B", "", "", "", "", "", "", "", 19, 19, "Chinese", 7.5, 0, "");
    int[] moves = {60, 72, 288, 300, 100, 101};
    boolean[] black = {true, false, true, false, true, false};
    PlayedGame game = new PlayedGame(id, info, new GoPosition(19, 19), moves, black);
    return new Challenge(boss, game, true, true, Set.of(), 7.5, false, LEVEL, 50, false);
  }

  @Test
  void aFightThatIsLeftWaitsAndGoesOnWhereItStood() throws Exception {
    onEvents(() -> room.fight(Boss.TORTOISE));
    assertTrue(room.screen().isPlaying(), "the first meeting is a film");
    onEvents(() -> room.escape());
    assertTrue(room.isFighting());
    BoardFight fight = (BoardFight) room.stage().fight();
    until(() -> fight.state() == Fight.State.YOURS && !Double.isNaN(fight.bar()));
    onEvents(() -> assertTrue(fight.play(180)));
    until(() -> fight.turns().size() == 1 && fight.state() == Fight.State.YOURS);
    GoPosition left = fight.position();
    onEvents(() -> room.escape());
    assertFalse(room.isFighting());
    assertNotNull(book.waiting(Boss.TORTOISE));

    onEvents(() -> room.fight(Boss.TORTOISE));
    BoardFight again = (BoardFight) room.stage().fight();
    assertFalse(room.screen().isPlaying(), "it goes on at once");
    assertEquals(fight.movesLeft(), again.movesLeft());
    assertTrue(again.position().isBlackToMove(), "the boss does not answer a second time");
    for (int p = 0; p < 361; p++) assertEquals(left.get(p), again.position().get(p));
  }

  @Test
  void aLostFightIsWrittenDownAndAnotherOneIsOffered() throws Exception {
    onEvents(() -> room.fight(Boss.MONKEY));
    onEvents(() -> room.escape());
    onEvents(() -> room.stage().fight().giveUp());
    until(() -> desk.answers.of(Fight.KIND).size() == 1);
    Climb climb = Climb.of(desk.answers.of(Fight.KIND), LEVEL);
    assertEquals(1, climb.record(Boss.MONKEY).lost());
    assertTrue(room.isFighting(), "the result is read on the stage");
    onEvents(() -> room.escape());
    assertFalse(room.isFighting());
    assertEquals(null, book.waiting(Boss.MONKEY));
  }

  @Test
  void theStoryIsLeftWithOneClickOnItsWordAndElseGoesShotByShot() throws Exception {
    for (int[] size : new int[][] {{1280, 800}, {393, 760}}) {
      onEvents(
          () -> {
            room.setSize(size[0], size[1]);
            lay(room);
            room.screen().play(BossTales.prologue(), () -> {});
            click(size[0] / 2, size[1] / 2);
            assertTrue(room.screen().isPlaying(), "the next shot");
            click(size[0] - 40, size[1] - 20);
            assertFalse(room.screen().isPlaying(), "the word at its foot ends it");
          });
    }
  }

  private void click(int x, int y) {
    press(room.screen(), x, y);
  }

  @Test
  void theClosedSummitShowsWhoHasToBeBeatenAndLeadsToThem() throws Exception {
    onEvents(
        () -> {
          draw();
          java.awt.Point summit = room.map().spot(Boss.IMMORTAL);
          press(room.map(), summit.x, summit.y);
          lay(room);
          draw();
          assertFalse(room.poster().isReady(), "there is nothing to begin");
          // The first of the seven, at the left of the card.
          press(room.poster(), 28 + 20, 92 + 26 + 42 + 30);
          assertEquals(Boss.FOX, room.poster().boss());
        });
  }

  private static void press(Component on, int x, int y) {
    on.dispatchEvent(
        new MouseEvent(on, MouseEvent.MOUSE_PRESSED, 0, 0, x, y, 1, false, MouseEvent.BUTTON1));
  }

  @Test
  void everythingFitsOnAPhoneAndOnASmallWindow() throws Exception {
    for (int[] size : new int[][] {{1280, 800}, {980, 660}, {393, 760}, {375, 553}}) {
      onEvents(
          () -> {
            room.setSize(size[0], size[1]);
            lay(room);
            draw();
            room.fight(Boss.TORTOISE);
            room.escape();
            lay(room);
            draw();
            for (Component part : room.stage().getComponents()) {
              assertTrue(
                  room.stage().getBounds().contains(part.getBounds()),
                  part.getClass().getSimpleName() + " leaves the room at " + size[0]);
            }
            room.escape();
          });
    }
  }

  private void draw() {
    BufferedImage picture =
        new BufferedImage(room.getWidth(), room.getHeight(), BufferedImage.TYPE_INT_RGB);
    room.printAll(picture.createGraphics());
  }

  private static void lay(Container of) {
    of.doLayout();
    for (Component part : of.getComponents()) if (part instanceof Container inner) lay(inner);
  }

  private static void onEvents(Runnable work) throws Exception {
    SwingUtilities.invokeAndWait(work);
  }

  /** Lets the stage's beats happen at once until something is so. */
  private void until(BooleanSupplier so) throws Exception {
    boolean[] is = {false};
    for (int i = 0; i < 2000 && !is[0]; i++) {
      onEvents(
          () -> {
            room.stage().hurry();
            is[0] = so.getAsBoolean();
          });
      if (!is[0]) Thread.sleep(2);
    }
    assertTrue(is[0], "it never happened");
  }

  /** An engine that finds the first five empty points, the first one best. */
  private final class Answers implements StudyEngine.Link {
    @Override
    public JSONObject request(JSONObject json, Duration timeout) {
      StudyQuery query = StudyQuery.of(json);
      GoPosition position = query.position();
      double ahead = query.blackToMove() ? lead : -lead;
      JSONArray owned = new JSONArray();
      JSONArray human = new JSONArray();
      JSONArray moves = new JSONArray();
      for (int p = 0; p < 361; p++) {
        owned.put(0);
        boolean empty = position.get(p) == GoPosition.EMPTY;
        human.put(empty ? 1.0 / 361 : -1);
        if (!empty || moves.length() == 5) continue;
        String name = StudyQuery.name(p, 19, 19);
        double less = ahead - moves.length();
        moves.put(
            new JSONObject()
                .put("move", name)
                .put("visits", 20)
                .put("scoreLead", less)
                .put("winrate", 1 / (1 + Math.exp(-less / 5)))
                .put("pv", new JSONArray().put(name)));
      }
      human.put(0.0);
      return new JSONObject()
          .put(
              "rootInfo",
              new JSONObject()
                  .put("visits", json.getInt("maxVisits"))
                  .put("winrate", 1 / (1 + Math.exp(-ahead / 5)))
                  .put("scoreLead", ahead))
          .put("moveInfos", moves)
          .put("ownership", owned)
          .put("humanPolicy", human);
    }

    @Override
    public void close() {}
  }
}
