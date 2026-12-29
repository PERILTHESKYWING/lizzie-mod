package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.ghost.Ghost;
import featurecat.lizzie.ghost.PlayerHabits;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.study.GameMovesTest;
import featurecat.lizzie.study.StudyRank;
import java.awt.event.KeyEvent;
import java.io.IOException;
import javax.swing.JLayeredPane;
import javax.swing.JPanel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class StudyHomeTest {
  private final FakeStudyDesk desk =
      new FakeStudyDesk(
          () -> {
            throw new IOException("no engine");
          });
  private final StudyHome home = new StudyHome(desk);
  private final BoardHistoryNode root = new BoardHistoryNode(BoardData.empty(19, 19));
  private final BoardHistoryNode first = root.add(GameMovesTest.move(15, 3, true, 1));

  {
    desk.game.root = root;
    desk.game.current = root;
    GameMovesTest.analyse(
        first,
        500,
        60,
        3,
        GameMovesTest.candidate("D4", 0, 300, 60, 3),
        GameMovesTest.candidate("Q4", 1, 100, 40, -4.2));
  }

  @AfterEach
  void stop() {
    home.thinkFirst().reveal();
    home.caption().leave();
  }

  private static KeyEvent key(int code, int modifiers) {
    return new KeyEvent(
        new JPanel(), KeyEvent.KEY_PRESSED, 0, modifiers, code, KeyEvent.CHAR_UNDEFINED);
  }

  @Test
  void altDownGoesToTheNextCriticalPositionAndHidesTheMoves() {
    assertTrue(home.keyPressed(key(KeyEvent.VK_DOWN, KeyEvent.ALT_DOWN_MASK)));
    assertSame(first, desk.game.current);
    assertSame(first, desk.game.redrawn, "the window shows the position");
    assertTrue(desk.suggestionsHidden);
    assertTrue(home.caption().isVisible());
    assertTrue(home.caption().text().contains("7"), home.caption().text());
    home.thinkFirst().reveal();
    assertFalse(desk.suggestionsHidden);
  }

  @Test
  void theEndIsSaidAndTheBoardStays() {
    desk.game.current = first;
    home.critical(true);
    assertSame(first, desk.game.current);
    assertFalse(desk.suggestionsHidden);
    assertEquals(StudyTexts.get("Study.critical.none"), home.caption().text());
  }

  @Test
  void aGameWithoutAnalysisIsNotCalledFreeOfCriticalMoments() {
    BoardHistoryNode start = new BoardHistoryNode(BoardData.empty(19, 19));
    BoardHistoryNode last = start.add(GameMovesTest.move(15, 3, true, 1));
    desk.game.root = start;
    desk.game.current = start;
    home.critical(true);
    assertEquals(StudyTexts.get("Study.noAnalysis"), home.caption().text());
    desk.game.current = last;
    home.critical(true);
    assertEquals(StudyTexts.get("Study.critical.none"), home.caption().text(), "nothing follows");
  }

  @Test
  void otherKeysAndModesAreLeftAlone() {
    assertFalse(home.keyPressed(key(KeyEvent.VK_DOWN, 0)));
    assertFalse(home.keyPressed(key(KeyEvent.VK_LEFT, KeyEvent.ALT_DOWN_MASK)));
    desk.taken = true;
    home.critical(true);
    assertSame(root, desk.game.current);
  }

  @Test
  void theCaptionNeverTakesTheMouse() {
    home.say("Hello");
    assertFalse(home.caption().contains(5, 5));
    assertTrue(home.caption().getX() > 0 && home.caption().getY() > 600);
  }

  @Test
  void aCardGoesToTheCornerWhenThePanelBesideTheBoardLeaves() {
    Ghost ghost = new Ghost("", StudyRank.dan(3), false, new PlayerHabits());
    JLayeredPane window = new JLayeredPane();
    window.setSize(1600, 1000);
    home.addTo(window);
    desk.setWindow(0, 60, 1240, 900); // the AI Coach still has the column
    desk.ghostGame = new GhostHome.Game(ghost, true, false);
    home.look();
    desk.ghostGame = null;
    home.look();
    StudyCard card = home.ghosts().card();
    assertTrue(card.isVisible());
    assertEquals(1240 - 18, card.getX() + card.getWidth());

    desk.setWindow(0, 60, 1600, 900);
    assertEquals(1600 - 18, card.getX() + card.getWidth());
    assertEquals(960 - 18, card.getY() + card.getHeight());

    desk.setWindow(0, 60, 1260, 900); // a tool opens: the card makes way for it
    assertEquals(1260 - 18, card.getX() + card.getWidth());
    card.leave();
  }
}
