package featurecat.lizzie.gui;

import featurecat.lizzie.training.Lesson;
import featurecat.lizzie.training.MoveFeedback;
import featurecat.lizzie.training.MoveVerdict;
import java.util.List;
import java.util.Optional;
import org.json.JSONArray;
import org.json.JSONObject;

/** A coaching game in JSON: its rated moves for the saved game, and what its panel shows. */
final class CoachRecord {
  private CoachRecord() {}

  static JSONArray write(List<MoveFeedback> moves) {
    JSONArray all = new JSONArray();
    for (MoveFeedback m : moves) {
      JSONObject one =
          new JSONObject()
              .put("number", m.moveNumber())
              .put("move", m.move())
              .put("verdict", m.verdict().name())
              .put("before", m.winBefore())
              .put("after", m.winAfter())
              .put("lost", m.pointsLost())
              .put("best", m.bestMove());
      if (m.playedBest()) one.put("same", true);
      if (Double.isFinite(m.humanShare())) one.put("share", m.humanShare());
      if (Double.isFinite(m.bestShare())) one.put("bestShare", m.bestShare());
      if (m.lesson() != null) {
        one.put("found", m.lesson().found()).put("stake", m.lesson().stake());
      }
      all.put(one);
    }
    return all;
  }

  static void read(JSONArray moves, JudgedMoves into) {
    for (int i = 0; moves != null && i < moves.length(); i++) {
      JSONObject m = moves.getJSONObject(i);
      into.judged(
          null,
          Optional.of(
              new MoveFeedback(
                  m.getInt("number"),
                  m.getString("move"),
                  MoveVerdict.valueOf(m.getString("verdict")),
                  m.getDouble("before"),
                  m.getDouble("after"),
                  m.getDouble("lost"),
                  m.optDouble("share", Double.NaN),
                  m.optBoolean("same"),
                  m.getString("best"),
                  m.optDouble("bestShare", Double.NaN),
                  m.has("found") ? new Lesson(m.getDouble("found"), m.getDouble("stake")) : null)),
          true);
    }
  }

  static JSONObject state(CoachPanelState s) {
    JSONObject all =
        new JSONObject().put("status", s.status()).put("tone", s.tone().name().toLowerCase());
    CoachPanelState.MoveCard card = s.moveCard();
    if (card != null) {
      all.put(
          "move",
          new JSONObject()
              .put("move", card.move())
              .putOpt("change", card.change())
              .putOpt("verdict", name(card.verdict()))
              .putOpt("label", card.verdictLabel())
              .putOpt("why", card.explanation())
              .put("judging", card.judging()));
    }
    CoachPanelState.Prompt prompt = s.prompt();
    if (prompt != null) {
      all.put(
          "prompt",
          new JSONObject()
              .put("tag", prompt.tag())
              .putOpt("verdict", name(prompt.verdict()))
              .put("title", prompt.title())
              .putOpt("headline", prompt.headline())
              .putOpt("detail", prompt.detail())
              .putOpt("body", prompt.body())
              .put("choices", choices(prompt.choices())));
    }
    if (s.history() != null) {
      JSONArray tallies = new JSONArray();
      for (CoachPanelState.Tally t : s.history().tallies()) {
        tallies.put(
            new JSONObject()
                .put("verdict", name(t.verdict()))
                .put("label", t.label())
                .put("count", t.count()));
      }
      JSONArray rows = new JSONArray();
      for (CoachPanelState.Row r : s.history().recent()) {
        rows.put(
            new JSONObject()
                .put("number", r.moveNumber())
                .put("move", r.move())
                .put("verdict", name(r.verdict()))
                .put("label", r.label())
                .put("change", r.change()));
      }
      all.put("tallies", tallies).put("rows", rows);
    }
    if (s.summary() != null) {
      all.put(
          "summary",
          new JSONObject()
              .put("headline", s.summary().headline())
              .put("won", s.summary().won())
              .put("stats", s.summary().stats()));
    }
    return all;
  }

  private static JSONArray choices(List<CoachPanelState.Choice> choices) {
    JSONArray all = new JSONArray();
    for (CoachPanelState.Choice c : choices) {
      all.put(new JSONObject().put("action", c.action().name()).put("label", c.label()));
    }
    return all;
  }

  private static String name(MoveVerdict verdict) {
    return verdict == null ? null : verdict.name().toLowerCase();
  }
}
