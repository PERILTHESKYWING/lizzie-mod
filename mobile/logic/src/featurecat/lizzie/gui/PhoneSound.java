package featurecat.lizzie.gui;

import featurecat.lizzie.music.Phrases;
import org.teavm.jso.JSFunctor;
import org.teavm.jso.JSObject;
import org.teavm.jso.typedarrays.Float32Array;

/** {@link BossSound} on the phone: the page plays the app's stones, and strings made here. */
final class PhoneSound implements BossSound {
  /** Makes the samples of a phrase, {@link Phrases#RATE} a second; null for no sound. */
  @JSFunctor
  public interface Maker extends JSObject {
    Float32Array make();
  }

  private final PhoneDesk.Page page;

  PhoneSound(PhoneDesk.Page page) {
    this.page = page;
  }

  @Override
  public void play(String name) {
    if (BossSound.isStone(name)) page.sound(name.equals("stone") ? name : "take", null);
    else page.sound(name, () -> samples(name));
  }

  private static Float32Array samples(String name) {
    float[] samples = Phrases.of(name, Phrases.RATE);
    return samples == null ? null : Float32Array.copyFromJavaArray(samples);
  }
}
