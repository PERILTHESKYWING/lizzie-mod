package featurecat.lizzie.gui;

import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.study.AnswerLog;
import featurecat.lizzie.training.GrillGrade;
import java.time.Instant;

/** A Grill Me answer as the study drills keep theirs, so all of them count in one place. */
final class GrillRecord {
  static final String KIND = "grill";

  private GrillRecord() {}

  static AnswerLog.Answer of(String key, BoardHistoryNode position, GrillGrade grade, long millis) {
    return new AnswerLog.Answer(
        Instant.now(),
        KIND,
        key,
        grade.move(),
        grade.bestMove() == null ? "" : grade.bestMove(),
        grade.verdict().solved(),
        position.getData().moveNumber,
        grade.hasScore() ? grade.scoreLoss() : 0,
        "katago",
        grade.visits(),
        "",
        millis);
  }
}
