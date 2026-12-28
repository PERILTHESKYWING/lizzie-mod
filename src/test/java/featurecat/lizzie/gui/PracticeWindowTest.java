package featurecat.lizzie.gui;

import static featurecat.lizzie.gui.StudyEdt.get;
import static featurecat.lizzie.gui.StudyEdt.run;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PracticeWindowTest {
  @Test
  void theFirstTimeItOpensLargeInTheMiddleAndLaterWhereItWas(@TempDir Path folder)
      throws Exception {
    assumeFalse(GraphicsEnvironment.isHeadless());
    FakePracticeDesk desk =
        new FakePracticeDesk(
            folder,
            () -> {
              throw new IOException("no engine here");
            });
    PracticeWindow window = get(() -> StudyHome.practiceWindow(desk));
    try {
      run(() -> window.show(null));
      Rectangle screen = window.frame().getGraphicsConfiguration().getBounds();
      Rectangle at = get(() -> window.frame().getBounds());
      assertTrue(at.height >= Math.min(900, screen.height * 8 / 10), at.toString());
      assertTrue(Math.abs(at.getCenterX() - screen.getCenterX()) <= 40, at.toString());
      Rectangle moved = new Rectangle(20, 30, 900, 600);
      run(
          () -> {
            window.frame().setBounds(moved);
            window.frame().setVisible(false);
            window.show(null);
          });
      assertEquals(moved.getSize(), get(() -> window.frame().getSize()));
    } finally {
      run(() -> window.frame().dispose());
      desk.close();
    }
  }
}
