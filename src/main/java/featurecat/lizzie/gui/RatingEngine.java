package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import featurecat.lizzie.rating.GameEngine;
import featurecat.lizzie.tsumego.HuntEngineCommand;
import featurecat.lizzie.util.AnalysisEngineCommandHelper;
import featurecat.lizzie.util.Utils;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** The KataGo that grades games: the one set up for analysis. */
final class RatingEngine {
  /** Where the grades are kept, in the library's folder. */
  static final String FOLDER = "ratings";

  private RatingEngine() {}

  /**
   * Starts it in its analysis mode, one thread per position: every turn of every game is a search
   * of its own.
   */
  static GameEngine start(Config config) throws IOException {
    return GameEngine.start(
        HuntEngineCommand.oneThreadPerSearch(command(config), HuntEngineCommand.FILES));
  }

  /** The network's file name, as stored with each grade. */
  static String network(Config config) {
    try {
      List<String> parts = command(config);
      int at = parts.indexOf("-model");
      return at >= 0 && at + 1 < parts.size()
          ? Path.of(parts.get(at + 1)).getFileName().toString()
          : "";
    } catch (IOException | RuntimeException e) {
      return "";
    }
  }

  private static List<String> command(Config config) throws IOException {
    AnalysisEngineCommandHelper.Result r =
        AnalysisEngineCommandHelper.resolveHumanSlCommand(config);
    if (!r.isSuccess()) throw new IOException(r.getMessage());
    List<String> parts = new ArrayList<>(Utils.splitCommand(r.getCommand()));
    for (int i = 0; i < parts.size(); i++) {
      if ("gtp".equalsIgnoreCase(parts.get(i))) parts.set(i, "analysis");
    }
    return parts;
  }
}
