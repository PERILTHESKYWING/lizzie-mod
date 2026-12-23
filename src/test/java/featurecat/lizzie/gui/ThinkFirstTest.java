package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.study.GameMovesTest;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class ThinkFirstTest {
  private final BoardHistoryNode root = new BoardHistoryNode(BoardData.empty(19, 19));
  private final BoardHistoryNode first = root.add(GameMovesTest.move(15, 3, true, 1));
  private final List<Boolean> holds = new ArrayList<>();
  private BoardHistoryNode current = root;
  private boolean busy;
  private long now = 1000;
  private final ThinkFirst think =
      new ThinkFirst(
          new StudySettings(() -> null), () -> current, () -> busy, holds::add, () -> now);

  @AfterEach
  void stop() {
    think.reveal();
  }

  @Test
  void offItLeavesTheBoardAlone() {
    think.look();
    current = first;
    think.look();
    assertEquals(List.of(), holds);
  }

  @Test
  void everyNewPositionHidesTheMovesForSomeSeconds() {
    think.setOn(true);
    assertEquals(List.of(true), holds);
    think.look();
    now += 4000;
    current = first;
    think.look();
    now += 4000;
    think.tick();
    assertTrue(think.isHolding(), "the time began anew with the new position");
    now += 1000;
    think.tick();
    assertFalse(think.isHolding());
    assertEquals(List.of(true, false), holds);
    think.look();
    assertEquals(List.of(true, false), holds, "the same position stays open");
  }

  @Test
  void turningItOffShowsTheMovesAtOnce() {
    think.setOn(true);
    think.setOn(false);
    assertEquals(List.of(true, false), holds);
  }

  @Test
  void aSingleLookEndsWhenThePlayerMovesOn() {
    think.think();
    think.look();
    assertTrue(think.isHolding());
    current = first;
    think.look();
    assertFalse(think.isHolding());
  }

  @Test
  void anotherModeOnTheBoardIsNotDisturbed() {
    think.setOn(true);
    busy = true;
    current = first;
    think.look();
    assertFalse(think.isHolding());
  }
}
