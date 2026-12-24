package featurecat.lizzie.gui;

import featurecat.lizzie.practice.GameShelf;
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

  /** The theme's picture of the board, or null for a plain one. */
  BufferedImage wood();

  /** The theme's picture of a stone at a size in pixels, or null for a plain one. */
  BufferedImage stone(boolean black, int size);

  @Override
  void close();
}
