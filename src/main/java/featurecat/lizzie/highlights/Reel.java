package featurecat.lizzie.highlights;

import featurecat.lizzie.explorer.GoPosition;
import java.util.ArrayList;
import java.util.List;

/**
 * The film of a game's highlights: a title, each moment played out close up with a stop at the move
 * it is about, and the end of the game. A picture stays until the next one.
 */
public record Reel(List<Frame> frames) {
  public enum Part {
    TITLE,
    MOMENT,
    END
  }

  /** What a picture stops for. */
  public enum Mark {
    NONE,
    /** The move the moment is about. */
    MOVE,
    /** The move that was better. */
    BETTER
  }

  /** The points of the board a picture shows: a square of {@code size} points from x, y. */
  public record View(int x, int y, int size) {}

  /**
   * One picture.
   *
   * @param scene the board to show
   * @param moment what the caption says, or null before the move it is about
   * @param mark what the last move on the board is
   * @param millis how long it stays
   */
  public record Frame(Part part, Scene scene, View view, Moment moment, Mark mark, int millis) {}

  static final int TITLE_MILLIS = 1800;
  static final int MOVE_MILLIS = 450;
  static final int STOP_MILLIS = 2000;
  static final int BETTER_MILLIS = 1800;
  static final int LAST_MILLIS = 900;
  static final int END_MILLIS = 3000;

  /** The closest the camera goes. */
  private static final int CLOSE = 11;

  public Reel {
    frames = List.copyOf(frames);
  }

  public static Reel of(List<Scene> scenes, List<Moment> moments) {
    List<Frame> frames = new ArrayList<>();
    Scene end = scenes.get(scenes.size() - 1);
    View whole = whole(end.board());
    frames.add(new Frame(Part.TITLE, scenes.get(0), whole, null, Mark.NONE, TITLE_MILLIS));
    for (Moment moment : moments) {
      View view = view(scenes, moment);
      for (int i = moment.from(); i <= moment.to(); i++) {
        int millis = i == moment.at() ? STOP_MILLIS : i == moment.to() ? LAST_MILLIS : MOVE_MILLIS;
        Moment told = i >= moment.at() ? moment : null;
        Mark mark = i == moment.at() ? Mark.MOVE : Mark.NONE;
        frames.add(new Frame(Part.MOMENT, scenes.get(i), view, told, mark, millis));
        if (mark == Mark.MOVE && hasBetter(scenes, moment)) {
          Scene better = scenes.get(i - 1).withBest(scenes.get(i));
          frames.add(new Frame(Part.MOMENT, better, view, told, Mark.BETTER, BETTER_MILLIS));
        }
      }
    }
    frames.add(new Frame(Part.END, end, whole, null, Mark.NONE, END_MILLIS));
    return new Reel(frames);
  }

  /** Whether the move of the moment was a mistake and the better one is known. */
  private static boolean hasBetter(List<Scene> scenes, Moment moment) {
    if (moment.kind() == Moment.Kind.CAPTURE || moment.at() < 1) return false;
    int best = scenes.get(moment.at() - 1).best();
    return best >= 0 && best != scenes.get(moment.at()).point();
  }

  /** The moment that runs at the picture {@code at}, or null at the title and the end. */
  public Moment running(int at) {
    for (int i = at; i < frames.size() && frames.get(i).part() == Part.MOMENT; i++) {
      if (frames.get(i).moment() != null) return frames.get(i).moment();
    }
    return null;
  }

  public int millis() {
    return frames.stream().mapToInt(Frame::millis).sum();
  }

  private static View whole(GoPosition board) {
    return new View(0, 0, Math.max(board.width(), board.height()));
  }

  /** The square around the moves of the moment, or the whole board when they are far apart. */
  static View view(List<Scene> scenes, Moment moment) {
    GoPosition board = scenes.get(moment.at()).board();
    int width = board.width();
    int height = board.height();
    int left = width;
    int right = -1;
    int top = height;
    int bottom = -1;
    List<Integer> points = new ArrayList<>();
    for (int i = Math.max(1, moment.from()); i <= moment.to(); i++) {
      points.add(scenes.get(i).point());
    }
    if (hasBetter(scenes, moment)) points.add(scenes.get(moment.at() - 1).best());
    for (int point : points) {
      if (point < 0) continue;
      left = Math.min(left, point % width);
      right = Math.max(right, point % width);
      top = Math.min(top, point / width);
      bottom = Math.max(bottom, point / width);
    }
    int size = Math.max(CLOSE, Math.max(right - left, bottom - top) + 5);
    if (right < 0 || width != height || size > width * 3 / 4) return whole(board);
    return new View(
        start((left + right) / 2, size, width), start((top + bottom) / 2, size, height), size);
  }

  private static int start(int middle, int size, int length) {
    return Math.max(0, Math.min(length - size, middle - size / 2));
  }
}
