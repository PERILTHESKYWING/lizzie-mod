package featurecat.lizzie.rules;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * The game as it was before each edit (deleted moves and branches, moved or inserted stones), so
 * Undo delete can step back one edit at a time and Redo delete forward again. Each step is the
 * whole game as SGF text plus the path to the position shown.
 */
public final class EditUndoHistory {
  /** A saved game, the position shown in it and whether the players had exchanged colours. */
  public record State(String sgf, List<Integer> position, boolean exchanged) {
    public State {
      position = List.copyOf(position);
    }

    public State(String sgf, List<Integer> position) {
      this(sgf, position, false);
    }
  }

  static final int MAX_STEPS = 100;

  /** Analysed games carry their analysis in the SGF; older steps go first past this many chars. */
  static final long MAX_CHARS = 48L * 1024 * 1024;

  private final Deque<State> undo = new ArrayDeque<>();
  private final Deque<State> redo = new ArrayDeque<>();
  private boolean exchanged;

  boolean exchanged() {
    return exchanged;
  }

  /** The players changed colours, which no other edit does: undoing it has to change them back. */
  void exchangeColors() {
    exchanged = !exchanged;
  }

  /** Remembers the game before an edit. A new edit drops the steps that could be redone. */
  public void beforeEdit(State before) {
    undo.push(before);
    redo.clear();
    trim();
  }

  public boolean canUndo() {
    return !undo.isEmpty();
  }

  public boolean canRedo() {
    return !redo.isEmpty();
  }

  /** The game before the last edit, keeping {@code current} for Redo; empty when none is left. */
  public Optional<State> undo(Supplier<State> current) {
    if (undo.isEmpty()) return Optional.empty();
    redo.push(current.get());
    trim();
    return Optional.of(undo.pop());
  }

  /** The game after the last undone edit, keeping {@code current} for Undo; empty when none. */
  public Optional<State> redo(Supplier<State> current) {
    if (redo.isEmpty()) return Optional.empty();
    undo.push(current.get());
    trim();
    return Optional.of(redo.pop());
  }

  public void clear() {
    undo.clear();
    redo.clear();
  }

  public EditUndoHistory copy() {
    EditUndoHistory copy = new EditUndoHistory();
    copy.undo.addAll(undo);
    copy.redo.addAll(redo);
    copy.exchanged = exchanged;
    return copy;
  }

  int undoSteps() {
    return undo.size();
  }

  int redoSteps() {
    return redo.size();
  }

  /** Drops the oldest steps past the step and size limits, keeping the newest of each side. */
  private void trim() {
    while (undo.size() + redo.size() > MAX_STEPS || chars() > MAX_CHARS) {
      Deque<State> longer = undo.size() >= redo.size() ? undo : redo;
      if (longer.size() <= 1) return;
      longer.removeLast();
    }
  }

  private long chars() {
    long total = 0;
    for (State state : undo) total += state.sgf().length();
    for (State state : redo) total += state.sgf().length();
    return total;
  }
}
