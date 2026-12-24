package featurecat.lizzie.util;

import featurecat.lizzie.util.KataGoAutoSetupHelper.SetupSnapshot;
import java.nio.file.Path;

/** Which network a benchmark of a saved engine measures. */
final class BenchmarkModel {
  private BenchmarkModel() {}

  /**
   * The network of the engine's own command, unless the snapshot was switched to another one: a
   * downloaded network is measured before the engine uses it.
   */
  static String of(SetupSnapshot snapshot, String commandModel) {
    Path active = snapshot.activeWeightPath;
    if (active == null
        || snapshot.discovery == null
        || active.equals(snapshot.discovery.activeWeightPath)) {
      return commandModel;
    }
    return active.toString();
  }
}
