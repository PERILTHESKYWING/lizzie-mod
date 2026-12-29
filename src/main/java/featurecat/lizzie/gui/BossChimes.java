package featurecat.lizzie.gui;

import featurecat.lizzie.music.Phrases;
import featurecat.lizzie.util.MadeSound;
import featurecat.lizzie.util.StoneSound;
import java.util.function.BooleanSupplier;

/** {@link BossSound} on the PC: the stones of the main board and plucked strings. */
final class BossChimes implements BossSound {
  private final BooleanSupplier on;

  /**
   * @param on whether the user wants to hear stones
   */
  BossChimes(BooleanSupplier on) {
    this.on = on;
  }

  @Override
  public void play(String name) {
    if (!on.getAsBoolean()) return;
    switch (name) {
      case "stone" -> StoneSound.play();
      case "take" -> StoneSound.play(1);
      case "takes" -> StoneSound.play(3);
      default -> MadeSound.play(name, rate -> Phrases.of(name, rate));
    }
  }
}
