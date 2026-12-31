package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.music.Music;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.study.GameMovesTest;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class StudyMusicTest {
  private final FakeStudyDesk desk =
      new FakeStudyDesk(
          () -> {
            throw new IOException("no engine");
          });
  private final List<Double> moods = new ArrayList<>();
  private final Music music =
      new Music(() -> false) {
        @Override
        public void setTension(double value) {
          moods.add(value);
        }
      };
  private final BoardHistoryNode root = new BoardHistoryNode(BoardData.empty(19, 19));
  private boolean thinking;
  private final StudyMusic switched = new StudyMusic(desk, () -> thinking, music);

  @Test
  void itIsOffUntilSwitchedOnAndThenFollowsTheBoard() {
    desk.game.current = root;
    switched.look();
    assertFalse(music.isOn());
    assertTrue(moods.isEmpty());
    switched.setOn(true);
    assertTrue(switched.isOn());
    assertTrue(music.isOn());
    assertEquals(1, moods.size());
    switched.look();
    assertEquals(1, moods.size(), "nothing changed");
    BoardHistoryNode next = root.add(GameMovesTest.move(3, 3, true, 100));
    GameMovesTest.analyse(next, 500, 50, 0, GameMovesTest.candidate("Q16", 0, 300, 50, 0));
    desk.game.current = next;
    thinking = true;
    switched.look();
    assertEquals(1, moods.size(), "it does not give a hidden answer away");
    thinking = false;
    switched.look();
    assertEquals(2, moods.size());
    assertTrue(moods.get(1) > moods.get(0));
    switched.setOn(false);
    assertFalse(music.isOn());
  }

  @Test
  void switchingAllSoundsOffEndsTheMusicTooAndItStaysOff() {
    desk.game.current = root;
    switched.setOn(true);
    desk.sound = false;
    switched.look();
    assertFalse(music.isOn(), "it does not go on without the other sounds");
    assertFalse(switched.isOn(), "and is not ticked");

    Music afterTheRestart = new Music(() -> false);
    StudyMusic again = new StudyMusic(desk, () -> false, afterTheRestart);
    again.look();
    assertFalse(afterTheRestart.isOn());

    desk.sound = true;
    switched.look();
    assertTrue(music.isOn(), "it comes back with the sounds");
    switched.setOn(false);
  }

  @Test
  void whoeverSwitchesTheMusicOnHearsIt() {
    desk.game.current = root;
    desk.sound = false;
    switched.setOn(true);
    assertTrue(desk.sound);
    assertTrue(music.isOn());
    switched.setOn(false);
    assertTrue(desk.sound, "the stones keep their sound");
  }

  @Test
  void itAlsoEndsWhenItsSwitchWasTurnedElsewhere() {
    desk.game.current = root;
    switched.setOn(true);
    desk.settings().put(StudyMusic.KEY, false);
    switched.look();
    assertFalse(music.isOn());
  }
}
