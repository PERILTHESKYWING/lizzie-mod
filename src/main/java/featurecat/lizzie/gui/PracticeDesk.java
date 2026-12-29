package featurecat.lizzie.gui;

import featurecat.lizzie.mygames.MyGames;
import featurecat.lizzie.practice.GameShelf;
import featurecat.lizzie.practice.PuzzlePool;
import featurecat.lizzie.study.AnswerLog;
import featurecat.lizzie.study.HumanLens;
import featurecat.lizzie.study.StudyEngine;
import java.awt.image.BufferedImage;

/** What the drills of the practice window need from the app. */
interface PracticeDesk extends HumanNetworkSource, AutoCloseable {
  StudyEngine engine();

  HumanLens lens();

  StudySettings settings();

  /** Every answer given so far. */
  AnswerLog answers();

  /** The games the positions come from. */
  GameShelf games();

  /** Puzzles found in them, waiting to be solved. */
  PuzzlePool puzzles();

  /** The player's own games, whose mistakes come back. */
  MyGames myGames();

  /** Shows the list of the player's own games in the main window. */
  void openMyGames();

  /** The theme's picture of the board, or null for a plain one. */
  BufferedImage wood();

  /** The theme's picture of a stone at a size in pixels, or null for a plain one. */
  BufferedImage stone(boolean black, int size);

  /** What the boss fights sound like. */
  default BossSound sound() {
    return BossSound.NONE;
  }

  @Override
  void close();
}
