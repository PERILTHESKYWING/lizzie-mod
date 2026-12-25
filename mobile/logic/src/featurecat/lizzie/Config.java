package featurecat.lizzie;

import java.io.IOException;
import org.json.JSONException;
import org.json.JSONObject;
import org.teavm.jso.browser.Storage;

/** The phone's stand-in for the desktop's config: what the training tools keep in it. */
public final class Config {
  private static final String KEY = "lizzie-study";

  public final JSONObject uiConfig;

  // How the desktop colours moves; the phone has no such settings, see MoveRankDefinition.
  public featurecat.lizzie.analysis.MoveRankEvaluationMode moveRankEvaluationMode;
  public boolean useWinLossInMoveRank;
  public boolean useScoreLossInMoveRank;
  public double winLossThreshold1;
  public double winLossThreshold2;
  public double winLossThreshold3;
  public double winLossThreshold4;
  public double winLossThreshold5;
  public double scoreLossThreshold1;
  public double scoreLossThreshold2;
  public double scoreLossThreshold3;
  public double scoreLossThreshold4;
  public double scoreLossThreshold5;

  public Config() {
    uiConfig = read();
  }

  private static JSONObject read() {
    try {
      String kept = Storage.getLocalStorage().getItem(KEY);
      return kept == null ? new JSONObject() : new JSONObject(kept);
    } catch (JSONException e) {
      return new JSONObject();
    }
  }

  public void save() throws IOException {
    Storage.getLocalStorage().setItem(KEY, uiConfig.toString());
  }

  /** Models of the player's own would be here; a phone has none. */
  public java.io.File getWorkDirectory() {
    return new java.io.File("/lizzie");
  }

  public static java.nio.file.Path resolveWritableFallbackDir() throws IOException {
    return java.nio.file.Path.of("/lizzie");
  }
}
