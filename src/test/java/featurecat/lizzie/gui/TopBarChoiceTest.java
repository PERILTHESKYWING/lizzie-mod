package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import javax.swing.JButton;
import javax.swing.JPanel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The user's toolbar choice survives the toolbar being rebuilt with fewer items. */
class TopBarChoiceTest {
  @TempDir Path tmp;

  @Test
  void ticksOfItemsNotBuiltRightNowStayInTheChecklist() {
    Path file = tmp.resolve("top-toolbar.json");
    TopBarCustomization choice = new TopBarCustomization(file, Set.of("Fox Kifu"));
    choice.setShown(Set.of("Fox Kifu", "Eraser"));
    // the markup tools are folded away: the toolbar has no Eraser button right now
    JPanel content = new JPanel();
    content.add(new JButton("Fox Kifu"));
    content.add(new JButton("Tencent"));

    List<String> labels = choice.choosableLabels(content);
    assertTrue(labels.contains("Eraser"), "a ticked item that is not built is still listed");

    // pressing OK keeps every listed box as it was ticked
    Set<String> ticked = new LinkedHashSet<>();
    for (String label : labels) if (!choice.isHidden(label)) ticked.add(label);
    choice.setShown(ticked);
    TopBarCustomization reloaded = new TopBarCustomization(file, Set.of("Fox Kifu"));
    assertFalse(reloaded.isHidden("Eraser"), "unfolding the markup tools shows the Eraser again");
    assertTrue(reloaded.isHidden("Tencent"));
  }
}
