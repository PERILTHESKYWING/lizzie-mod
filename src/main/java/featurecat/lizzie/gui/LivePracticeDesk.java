package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import featurecat.lizzie.explorer.OpeningDatabase;
import featurecat.lizzie.explorer.OpeningExplorerService;
import featurecat.lizzie.explorer.OpeningFilter;
import featurecat.lizzie.mygames.MyGames;
import featurecat.lizzie.practice.GameShelf;
import featurecat.lizzie.practice.PuzzleFinder;
import featurecat.lizzie.practice.PuzzlePool;
import featurecat.lizzie.study.AnswerLog;
import featurecat.lizzie.study.HumanLens;
import featurecat.lizzie.study.StudyEngine;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.List;
import java.util.Random;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.Supplier;

/** {@link PracticeDesk} for the app: the study engine, the Opening Explorer's kifus, the theme. */
final class LivePracticeDesk implements PracticeDesk {
  private final StudyDesk desk;
  private final Supplier<Config> config;
  private final BiFunction<Boolean, Integer, BufferedImage> stones;
  private final GameShelf games;
  private final Runnable trained;
  private AnswerLog answers;
  private PuzzlePool puzzles;

  /**
   * @param stones the theme's stone of a colour at a size
   * @param trained told of every answer
   */
  LivePracticeDesk(
      StudyDesk desk,
      Supplier<Config> config,
      Supplier<OpeningExplorerService> library,
      BiFunction<Boolean, Integer, BufferedImage> stones,
      Runnable trained) {
    this.desk = desk;
    this.trained = trained;
    this.config = config;
    this.stones = stones;
    this.games = new GameShelf(library(library), new Random());
  }

  static GameShelf.Library library(Supplier<OpeningExplorerService> service) {
    return new GameShelf.Library() {
      @Override
      public void games(Consumer<List<OpeningDatabase.GameRef>> result) {
        OpeningExplorerService open = service.get();
        if (open == null) result.accept(List.of());
        else open.games(OpeningFilter.ALL, result);
      }

      @Override
      public String record(int id) throws IOException {
        OpeningExplorerService open = service.get();
        return open == null ? null : open.recordNow(id);
      }
    };
  }

  @Override
  public StudyEngine engine() {
    return desk.engine();
  }

  @Override
  public HumanLens lens() {
    return desk.lens();
  }

  @Override
  public StudySettings settings() {
    return desk.settings();
  }

  @Override
  public synchronized AnswerLog answers() {
    if (answers == null) {
      answers = new AnswerLog(LiveStudyDesk.folder().resolve(LiveProgress.ANSWERS), trained);
    }
    return answers;
  }

  @Override
  public GameShelf games() {
    return games;
  }

  @Override
  public PuzzlePool puzzles() {
    if (puzzles == null) {
      puzzles =
          new PuzzlePool(
              LiveStudyDesk.folder().resolve("puzzles.jsonl"),
              new PuzzleFinder(games, engine(), lens()));
    }
    return puzzles;
  }

  @Override
  public MyGames myGames() {
    return desk.myGames();
  }

  @Override
  public void openMyGames() {
    desk.openMyGames();
  }

  @Override
  public BufferedImage wood() {
    Config current = config.get();
    return current == null || current.theme == null ? null : current.theme.board();
  }

  @Override
  public BufferedImage stone(boolean black, int size) {
    return stones.apply(black, size);
  }

  @Override
  public BossSound sound() {
    return new BossChimes(() -> config.get() != null && config.get().playSound);
  }

  @Override
  public void downloadHumanNetwork(DoubleConsumer progress, Consumer<String> done) {
    desk.downloadHumanNetwork(progress, done);
  }

  /** Writes out the last answers. */
  @Override
  public void close() {
    games.close();
    if (answers != null) answers.close();
  }
}
