package featurecat.lizzie.mygames;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.explorer.SgfReader;
import featurecat.lizzie.study.StudyAnswer;
import java.util.ArrayList;
import java.util.List;

/**
 * A game with what KataGo said about its positions, read back from the record that {@link
 * GameAnalysis} wrote. A position is only read when it is asked for.
 */
public final class AnalysedGame {
  private final PlayedGame game;
  private final List<String> texts;

  private AnalysedGame(PlayedGame game, List<String> texts) {
    this.game = game;
    this.texts = texts;
  }

  /** The game in {@code sgf}, or null when it cannot be read as one. */
  public static AnalysedGame read(String id, String sgf) {
    List<SgfReader.Node> roots;
    try {
      roots = SgfReader.parse(sgf);
    } catch (IllegalArgumentException e) {
      return null;
    }
    if (roots.isEmpty()) return null;
    PlayedGame game = PlayedGame.read(id, GameMetadata.of(roots.get(0), "fox"), sgf);
    if (game == null) return null;
    List<String> texts = new ArrayList<>();
    texts.add("");
    for (SgfReader.Node node = roots.get(0); node != null && texts.size() <= game.length() + 1; ) {
      String text = node.has("LZ") ? node.first("LZ") : "";
      if (node.has("B") || node.has("W")) texts.add(text);
      else if (!text.isEmpty()) texts.set(texts.size() - 1, text);
      node = node.children().isEmpty() ? null : node.children().get(0);
    }
    return new AnalysedGame(game, texts);
  }

  public PlayedGame game() {
    return game;
  }

  /**
   * What KataGo said about the position after {@code moves} moves, from the side to move; null when
   * nobody asked.
   */
  public StudyAnswer at(int moves) {
    if (moves < 0 || moves >= texts.size() || texts.get(moves).isEmpty()) return null;
    String text = texts.get(moves);
    int line = text.indexOf('\n');
    String[] head = text.substring(0, Math.max(0, line)).trim().split(" ");
    if (head.length < 4) return null;
    try {
      double winrate = 1 - Double.parseDouble(head[1]) / 100;
      double lead = Double.parseDouble(head[3]);
      List<StudyAnswer.Move> tried = new ArrayList<>();
      for (String each : text.substring(line + 1).split(" info ")) tried.add(move(each));
      return new StudyAnswer(
          Integer.parseInt(head[2]),
          winrate,
          lead,
          tried,
          new double[0],
          new double[0],
          new double[0]);
    } catch (NumberFormatException e) {
      return null; // analysed by somebody else, in another form
    }
  }

  private static StudyAnswer.Move move(String text) {
    String name = "";
    int visits = 0;
    double winrate = Double.NaN;
    double lead = Double.NaN;
    double prior = 0;
    List<String> line = new ArrayList<>();
    String[] words = text.trim().split("\\s+");
    for (int i = 0; i + 1 < words.length; i += 2) {
      if (words[i].equals("pv")) {
        line.addAll(List.of(words).subList(i + 1, words.length));
        break;
      }
      String value = words[i + 1];
      switch (words[i]) {
        case "move" -> name = value;
        case "visits" -> visits = Integer.parseInt(value);
        case "winrate" -> winrate = Integer.parseInt(value) / 10000.0;
        case "scoreMean" -> lead = Double.parseDouble(value);
        case "prior" -> prior = Integer.parseInt(value) / 10000.0;
        default -> {}
      }
    }
    if (name.isEmpty() || Double.isNaN(lead)) throw new NumberFormatException(text);
    return new StudyAnswer.Move(name, visits, winrate, lead, prior, line);
  }
}
