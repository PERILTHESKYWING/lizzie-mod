package featurecat.lizzie.gui;

import featurecat.lizzie.rules.BoardHistoryNode;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** The phone has no music. */
final class StudyMusic {
  StudyMusic(
      StudySettings settings, Supplier<BoardHistoryNode> current, BooleanSupplier thinking) {}

  void look() {}

  void close() {}

  boolean isOn() {
    return false;
  }

  void setOn(boolean on) {}
}
