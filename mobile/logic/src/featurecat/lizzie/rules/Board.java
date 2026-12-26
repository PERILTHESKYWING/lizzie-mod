package featurecat.lizzie.rules;

import featurecat.lizzie.study.StudyQuery;
import java.util.Optional;

/** The phone's stand-in for the desktop's board: its size, and the names of its points. */
public final class Board {
  private static final int[] NOWHERE = {-1, -1};

  public static int boardWidth = 19;
  public static int boardHeight = 19;

  private Board() {}

  public static String convertCoordinatesToName(int x, int y) {
    return StudyQuery.name(y * boardWidth + x, boardWidth, boardHeight);
  }

  public static Optional<int[]> asCoordinates(String name) {
    int point = StudyQuery.point(name == null ? null : name.trim(), boardWidth, boardHeight);
    return point < 0
        ? Optional.empty()
        : Optional.of(new int[] {point % boardWidth, point / boardWidth});
  }

  public static boolean isValid(int x, int y) {
    return x >= 0 && x < boardWidth && y >= 0 && y < boardHeight;
  }

  public static int[] convertNameToCoordinates(String name) {
    return convertNameToCoordinates(name, boardHeight);
  }

  public static int[] convertNameToCoordinates(String name, int height) {
    int point = StudyQuery.point(name == null ? null : name.trim(), boardWidth, height);
    return point < 0 ? NOWHERE.clone() : new int[] {point % boardWidth, point / boardWidth};
  }
}
