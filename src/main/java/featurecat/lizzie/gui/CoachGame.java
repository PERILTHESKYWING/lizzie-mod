package featurecat.lizzie.gui;

import featurecat.lizzie.opponent.OpponentStyle;
import featurecat.lizzie.training.GameResult;
import featurecat.lizzie.training.TrainingMode;

/** A coaching game as {@link CoachPanelState} reads it, on the event thread. */
interface CoachGame {
  /** The opponent's rank, such as "Fox 3D"; the nearest one for a ghost. */
  String opponentLabel();

  /** The character the opponent plays with. */
  OpponentStyle opponent();

  boolean humanPlaysBlack();

  TrainingMode mode();

  /** The ratings of the player's moves in 边下边提醒, or null in the other modes. */
  JudgedMoves judgedMoves();

  CoachAssist assist();

  boolean isHumanTurn();

  boolean isAiThinking();

  /** True while the AI holds its reply to a 恶手 for the player to decide. */
  boolean isAwaitingDecision();

  boolean hasAiFailure();

  boolean isCounting();

  boolean isGameOver();

  /** True once the player ended the coaching, until everything is put back. */
  boolean isStopRequested();

  boolean isExitRecoveryPending();

  /** Stones the player and the AI have captured so far, in that order. */
  int[] captures();

  long humanElapsedMillis();

  long aiElapsedMillis();

  double gameKomi();

  /** The player's win chance in percent through this game, oldest first. */
  double[] humanWinrates();

  /** The player's last move in this game: its move number and point, or null before any. */
  String lastHumanMoveText();

  /** The number of the player's last move in this game, or 0 before any. */
  int lastHumanMoveNumber();

  /** Moves played in this game, the AI's included. */
  int movesPlayed();

  int takeBackCount();

  /** How the game ended, or null while it is still on. */
  GameResult result();

  /** The result in words, such as 黑胜 3.5 目, or empty while the game is still on. */
  String resultText();
}
