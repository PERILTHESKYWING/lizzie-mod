package featurecat.lizzie.gui;

import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.study.HumanLens;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyMove;
import featurecat.lizzie.study.StudyQuery;
import java.awt.Rectangle;
import java.util.List;
import java.util.function.DoubleConsumer;

/** What the study tools need from the main window: its game and board, and the study engine. */
interface StudyDesk {
  /** The game on the board. */
  GrillMeHost game();

  StudyEngine engine();

  HumanLens lens();

  StudySettings settings();

  /** The position of {@code node} as a question for the engine, with the game's rules and komi. */
  StudyQuery query(BoardHistoryNode node);

  /** The main board's bounds in the window's layered pane, or null when unknown. */
  Rectangle boardArea();

  /** Hides every move the engine suggests while {@code hidden}, whatever the settings say. */
  void hideSuggestions(boolean hidden);

  /** Another mode, such as an AI Coach game or a Grill Me round, has the board for now. */
  boolean boardTaken();

  /** Closes the Opening Explorer when it has the column beside the board. */
  default void clearSide() {}

  /** Opens the progress window. */
  default void showProgress() {}

  /** Something was trained: the day counts for the player's streak. */
  default void trained() {}

  /** Starts Grill Me on these mistakes; false when it cannot start. */
  boolean grill(List<StudyMove> mistakes);

  /**
   * Downloads KataGo's human network in the background.
   *
   * @param progress hears the share that is there, from 0 to 1, on the event thread
   * @param done hears null when it is installed, else what went wrong, on the event thread
   */
  void downloadHumanNetwork(DoubleConsumer progress, java.util.function.Consumer<String> done);
}
