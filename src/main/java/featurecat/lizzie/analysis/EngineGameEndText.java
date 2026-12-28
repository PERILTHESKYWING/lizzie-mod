package featurecat.lizzie.analysis;

import featurecat.lizzie.enginegame.BatchSummary;
import java.io.File;
import java.io.IOException;
import java.util.ResourceBundle;

/** What the player is told when engine games are over: the score and where the games are. */
final class EngineGameEndText {
  private EngineGameEndText() {}

  static String batch(ResourceBundle texts, String first, String second, BatchSummary summary) {
    StringBuilder text =
        new StringBuilder(texts.getString("EngineGameInfo.batchGameEndAndScore").trim())
            .append(' ')
            .append(first)
            .append("   ")
            .append(summary == null ? 0 : summary.firstWins())
            .append(':')
            .append(summary == null ? 0 : summary.secondWins())
            .append("   ")
            .append(second);
    if (summary != null && summary.doublePassGames() > 0) {
      text.append(' ')
          .append(texts.getString("EngineGameInfo.doublePassGame"))
          .append(summary.doublePassGames());
    }
    if (summary != null && summary.maxMoveGames() > 0) {
      text.append(' ')
          .append(texts.getString("EngineGameInfo.outOfMoveGame"))
          .append(summary.maxMoveGames());
    }
    return text.append(',').append(savedIn(texts)).toString();
  }

  /** Names the folder; user.dir is the work directory also when the program folder is read-only. */
  static String savedIn(ResourceBundle texts) {
    File folder = new File(System.getProperty("user.dir", ""), "EngineGames");
    String path;
    try {
      path = folder.getCanonicalPath();
    } catch (IOException unresolved) {
      path = folder.getAbsolutePath();
    }
    return texts.getString("EngineGameInfo.engineGameEndHintKifuPos") + path;
  }
}
