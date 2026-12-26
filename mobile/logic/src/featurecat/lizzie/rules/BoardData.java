package featurecat.lizzie.rules;

import featurecat.lizzie.analysis.MoveData;
import featurecat.lizzie.phoneapp.JsNode;
import featurecat.lizzie.study.StudyQuery;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.teavm.jso.typedarrays.Uint8Array;

/**
 * The phone's stand-in for what the desktop knows of a position, read from the page's node: win
 * rates and scores are those of the side to move.
 */
public final class BoardData {
  public final int moveNumber;
  public final boolean blackToPlay;
  public final Optional<int[]> lastMove;
  public final Stone lastMoveColor;

  /** Column by column, as the desktop keeps them. */
  public final Stone[] stones;

  /** Stones Black and White took. */
  public final int blackCaptures;

  public final int whiteCaptures;

  public final boolean isKataData;
  public final double winrate;
  public final double scoreMean;
  public final boolean scoreMeanIsBlackPerspective = false;
  public final List<MoveData> bestMoves = new ArrayList<>();
  public final List<MoveData> bestMovesOutOfRange = null;
  public final int analysisHeaderSlots = 0;
  public final String engineName = null;
  public final List<Double> estimateArray = null;

  private final int playouts;
  private final boolean move;
  private final boolean pass;

  BoardData(JsNode node) {
    int size = node.getBoard().getSize();
    moveNumber = node.getNumber();
    blackToPlay = node.getToMove() == 1;
    JsNode.JsMove played = node.getMove();
    move = played != null && played.getPoint() >= 0;
    pass = played != null && !move;
    lastMove =
        move
            ? Optional.of(new int[] {played.getPoint() % size, played.getPoint() / size})
            : Optional.empty();
    lastMoveColor =
        played == null ? Stone.EMPTY : played.getColour() == 1 ? Stone.BLACK : Stone.WHITE;
    stones = new Stone[size * size];
    blackCaptures = node.getBoard().getTaken().get(1).intValue();
    whiteCaptures = node.getBoard().getTaken().get(2).intValue();
    Uint8Array cells = node.getBoard().getStones();
    for (int i = 0; i < stones.length; i++) {
      int stone = cells.get(i);
      stones[i % size * size + i / size] =
          stone == 0 ? Stone.EMPTY : stone == 1 ? Stone.BLACK : Stone.WHITE;
    }
    JsNode.JsAnalysis known = node.getAnalysis();
    isKataData = known != null;
    playouts = known == null ? 0 : known.getVisits();
    for (int i = 0; known != null && i < known.getMoves().getLength(); i++) {
      bestMoves.add(candidate(known.getMoves().get(i), i, size));
    }
    if (!bestMoves.isEmpty()) {
      /* the position is worth what its best move is, as on the desktop */
      winrate = bestMoves.get(0).winrate;
      scoreMean = bestMoves.get(0).scoreMean;
    } else {
      winrate = known == null ? 50 : blackToPlay ? known.getWinrate() : 100 - known.getWinrate();
      scoreMean = known == null ? 0 : blackToPlay ? known.getScore() : -known.getScore();
    }
  }

  private static MoveData candidate(JsNode.JsCandidate move, int order, int size) {
    MoveData data = new MoveData();
    data.coordinate = StudyQuery.name(move.getPoint(), size, size);
    data.playouts = move.getVisits();
    data.winrate = move.getWinrate();
    data.scoreMean = move.getScore();
    data.policy = move.getPrior() * 100;
    data.order = order;
    data.isKataData = true;
    data.variation = new ArrayList<>();
    for (int i = 0; move.getPv() != null && i < move.getPv().getLength(); i++) {
      data.variation.add(StudyQuery.name(move.getPv().get(i).intValue(), size, size));
    }
    return data;
  }

  public int getPlayouts() {
    return playouts;
  }

  public boolean isPassNode() {
    return pass;
  }

  public boolean isMoveNode() {
    return move;
  }

  public boolean isHistoryActionNode() {
    return move || pass;
  }
}
