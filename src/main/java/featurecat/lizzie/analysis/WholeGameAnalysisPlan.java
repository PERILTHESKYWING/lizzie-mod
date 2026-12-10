package featurecat.lizzie.analysis;

import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.rules.Stone;
import featurecat.lizzie.rules.Zobrist;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Immutable main-line work plan for the two-stage whole-game analysis workflow. */
public final class WholeGameAnalysisPlan {
  public static final int DEFAULT_BASELINE_VISITS = 32;
  public static final int MINIMUM_DEEP_VISITS = WholeGameAnalysisOptions.MINIMUM_VISITS;

  private final BoardHistoryNode root;
  private final List<BoardHistoryNode> positions;
  private final List<BoardHistoryNode> work;
  private final List<PositionFingerprint> positionFingerprints;
  private final int baselineVisits;
  private final int deepVisits;

  private WholeGameAnalysisPlan(
      BoardHistoryNode root,
      List<BoardHistoryNode> positions,
      List<BoardHistoryNode> work,
      int baselineVisits,
      int deepVisits) {
    this.root = root;
    this.positions = Collections.unmodifiableList(new ArrayList<BoardHistoryNode>(positions));
    this.work =
        work == positions
            ? this.positions
            : Collections.unmodifiableList(new ArrayList<BoardHistoryNode>(work));
    List<PositionFingerprint> fingerprints = new ArrayList<PositionFingerprint>(positions.size());
    for (BoardHistoryNode position : positions) {
      fingerprints.add(PositionFingerprint.capture(position.getData()));
    }
    this.positionFingerprints = Collections.unmodifiableList(fingerprints);
    this.baselineVisits = baselineVisits;
    this.deepVisits = deepVisits;
  }

  public static WholeGameAnalysisPlan create(
      BoardHistoryNode root, int baselineVisits, int requestedDeepVisits) {
    List<BoardHistoryNode> positions = mainLinePositions(root);
    return new WholeGameAnalysisPlan(
        root, positions, positions, Math.max(1, baselineVisits), clampDeep(requestedDeepVisits));
  }

  /**
   * A plan that analyses only {@code work} (main-line positions, as Continue analysis picks them)
   * but still stops when anything on the main line changes.
   */
  public static WholeGameAnalysisPlan forPositions(
      BoardHistoryNode root,
      List<BoardHistoryNode> work,
      int baselineVisits,
      int requestedDeepVisits) {
    List<BoardHistoryNode> positions = mainLinePositions(root);
    Set<BoardHistoryNode> wanted = new LinkedHashSet<BoardHistoryNode>(work);
    List<BoardHistoryNode> picked = new ArrayList<BoardHistoryNode>();
    for (BoardHistoryNode position : positions) {
      if (wanted.contains(position)) picked.add(position);
    }
    return new WholeGameAnalysisPlan(
        root, positions, picked, Math.max(1, baselineVisits), clampDeep(requestedDeepVisits));
  }

  private static int clampDeep(int requestedDeepVisits) {
    return Math.max(
        MINIMUM_DEEP_VISITS,
        Math.min(WholeGameAnalysisOptions.MAXIMUM_VISITS, requestedDeepVisits));
  }

  /** The root and every real move or pass of the main line, in order. */
  public static List<BoardHistoryNode> mainLinePositions(BoardHistoryNode root) {
    if (root == null) {
      throw new IllegalArgumentException("A game root is required");
    }
    List<BoardHistoryNode> positions = new ArrayList<BoardHistoryNode>();
    positions.add(root);
    BoardHistoryNode node = root;
    while (node.next().isPresent()) {
      node = node.next().get();
      if (isRealHistoryAction(node.getData())) {
        positions.add(node);
      }
    }
    return positions;
  }

  public static WholeGameAnalysisPlan create(
      BoardHistoryNode root, int baselineVisits, WholeGameAnalysisOptions options) {
    if (options == null) {
      throw new IllegalArgumentException("Whole-game analysis options are required");
    }
    return create(root, baselineVisits, options.requireValidVisits());
  }

  public static int countMainlineMoves(BoardHistoryNode root) {
    if (root == null) {
      return 0;
    }
    int moves = 0;
    BoardHistoryNode node = root;
    while (node.next().isPresent()) {
      node = node.next().get();
      if (isRealHistoryAction(node.getData())) {
        moves++;
      }
    }
    return moves;
  }

  public BoardHistoryNode root() {
    return root;
  }

  /** The positions this plan analyses: the whole main line, or the ones it was made for. */
  public List<BoardHistoryNode> positions() {
    return work;
  }

  public int positionCount() {
    return work.size();
  }

  public int moveCount() {
    return Math.max(0, positions.size() - 1);
  }

  public int baselineVisits() {
    return baselineVisits;
  }

  public int deepVisits() {
    return deepVisits;
  }

  public List<BoardHistoryNode> positionsBelow(int targetVisits) {
    return positionsMissingAnalysis(targetVisits, false);
  }

  static List<BoardHistoryNode> collectRequestNodes(
      List<BoardHistoryNode> requestedNodes, int targetVisits, boolean ownershipRequested) {
    int normalizedTargetVisits = Math.max(1, targetVisits);
    Set<BoardHistoryNode> uniqueNodes = new LinkedHashSet<BoardHistoryNode>();
    if (requestedNodes != null) {
      for (BoardHistoryNode node : requestedNodes) {
        if (node != null
            && node.getData() != null
            && !node.getData()
                .hasCompletePrimaryAnalysis(normalizedTargetVisits, ownershipRequested)) {
          uniqueNodes.add(node);
        }
      }
    }
    return new ArrayList<BoardHistoryNode>(uniqueNodes);
  }

  public List<BoardHistoryNode> positionsMissingAnalysis(
      int targetVisits, boolean ownershipRequested) {
    List<BoardHistoryNode> pending = new ArrayList<BoardHistoryNode>();
    for (BoardHistoryNode node : work) {
      BoardData data = node.getData();
      if (data == null || !data.hasCompletePrimaryAnalysis(targetVisits, ownershipRequested)) {
        pending.add(node);
      }
    }
    return pending;
  }

  public int completedAtLeast(int targetVisits) {
    return completedAtLeast(targetVisits, false);
  }

  public int completedAtLeast(int targetVisits, boolean ownershipRequested) {
    return positionCount() - positionsMissingAnalysis(targetVisits, ownershipRequested).size();
  }

  public boolean stillMatches(BoardHistoryNode currentRoot) {
    if (root != currentRoot
        || !positionFingerprints
            .get(0)
            .matches(currentRoot == null ? null : currentRoot.getData())) {
      return false;
    }
    int positionIndex = 1;
    BoardHistoryNode node = currentRoot;
    while (node.next().isPresent()) {
      node = node.next().get();
      if (!isRealHistoryAction(node.getData())) {
        continue;
      }
      if (positionIndex >= positions.size() || positions.get(positionIndex) != node) {
        return false;
      }
      if (!positionFingerprints.get(positionIndex).matches(node.getData())) {
        return false;
      }
      positionIndex++;
    }
    return positionIndex == positions.size();
  }

  private static boolean isRealHistoryAction(BoardData data) {
    return data != null && (data.isMoveNode() || (data.isPassNode() && !data.dummy));
  }

  static final class PositionFingerprint {
    private final Stone[] stones;
    private final Zobrist zobrist;
    private final boolean blackToPlay;
    private final boolean moveNode;
    private final boolean passNode;
    private final boolean snapshotNode;
    private final Stone lastMoveColor;
    private final int[] lastMove;

    private PositionFingerprint(BoardData data) {
      stones = data == null || data.stones == null ? null : data.stones.clone();
      zobrist = data == null || data.zobrist == null ? null : data.zobrist.clone();
      blackToPlay = data != null && data.blackToPlay;
      moveNode = data != null && data.isMoveNode();
      passNode = data != null && data.isPassNode();
      snapshotNode = data != null && data.isSnapshotNode();
      lastMoveColor = data == null ? null : data.lastMoveColor;
      lastMove =
          data == null || data.lastMove == null || data.lastMove.isEmpty()
              ? null
              : data.lastMove.get().clone();
    }

    static PositionFingerprint capture(BoardData data) {
      return new PositionFingerprint(data);
    }

    boolean matches(BoardData data) {
      if (data == null) {
        return false;
      }
      return Arrays.equals(stones, data.stones)
          && (zobrist == null ? data.zobrist == null : zobrist.equals(data.zobrist))
          && blackToPlay == data.blackToPlay
          && moveNode == data.isMoveNode()
          && passNode == data.isPassNode()
          && snapshotNode == data.isSnapshotNode()
          && lastMoveColor == data.lastMoveColor
          && Arrays.equals(
              lastMove,
              data.lastMove == null || data.lastMove.isEmpty() ? null : data.lastMove.get());
    }
  }
}
