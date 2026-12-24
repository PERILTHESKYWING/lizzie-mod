package featurecat.lizzie.gui;

import java.util.function.Consumer;
import java.util.function.DoubleConsumer;

/** Brings KataGo's human network to this computer. */
interface HumanNetworkSource {
  /**
   * Downloads KataGo's human network in the background.
   *
   * @param progress hears the share that is there, from 0 to 1, on the event thread
   * @param done hears null when it is installed, else what went wrong, on the event thread
   */
  void downloadHumanNetwork(DoubleConsumer progress, Consumer<String> done);
}
