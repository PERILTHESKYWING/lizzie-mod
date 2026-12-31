package featurecat.lizzie.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import javax.swing.JComponent;

/** A few buttons beside each other of which one is always picked: a setting of a study tool. */
final class StudyChoice {
  private final List<StudyButton> buttons = new ArrayList<>();
  private final IntConsumer picked;
  private final StudyRow row;
  private int chosen;

  /**
   * @param picked hears the place of a button that was not the picked one
   */
  StudyChoice(IntConsumer picked, String... labels) {
    this.picked = picked;
    for (int i = 0; i < labels.length; i++) {
      int place = i;
      buttons.add(StudyButton.choice(labels[i], () -> pick(place)));
    }
    row = StudyRow.equal(4, buttons.toArray(new JComponent[0]));
    show(0);
  }

  JComponent view() {
    return row;
  }

  /** Marks one as picked without telling anyone. */
  void show(int place) {
    chosen = place;
    for (int i = 0; i < buttons.size(); i++) buttons.get(i).chosen(i == place);
  }

  void pick(int place) {
    if (place == chosen) return;
    show(place);
    picked.accept(place);
  }

  int chosen() {
    return chosen;
  }
}
