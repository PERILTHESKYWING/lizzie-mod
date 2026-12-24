package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.OpeningDatabase;
import featurecat.lizzie.mygames.MyGames;
import featurecat.lizzie.practice.GameShelf;
import featurecat.lizzie.practice.PuzzleFinder;
import featurecat.lizzie.practice.PuzzlePool;
import featurecat.lizzie.study.AnswerLog;
import featurecat.lizzie.study.HumanLens;
import featurecat.lizzie.study.StudyEngine;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

/** A practice desk with the app's own games, answers in a folder of the test, and its engine. */
final class FakePracticeDesk implements PracticeDesk {
  final StudySettings settings = new StudySettings(() -> null);
  final StudyEngine engine;
  final HumanLens lens;
  final AnswerLog answers;
  final PuzzlePool puzzles;
  final MyGames myGames;
  int opened;
  final GameShelf games =
      new GameShelf(
          new GameShelf.Library() {
            @Override
            public void games(Consumer<List<OpeningDatabase.GameRef>> result) {
              result.accept(List.of());
            }

            @Override
            public String record(int id) {
              return null;
            }
          },
          new Random(5));

  FakePracticeDesk(Path folder, StudyEngine.Starter starter) {
    engine = new StudyEngine(starter);
    lens = new HumanLens(engine, null);
    myGames = new MyGames(folder.resolve("fox"), new NoFox(), engine);
    answers = new AnswerLog(folder.resolve("answers.jsonl"));
    puzzles =
        new PuzzlePool(folder.resolve("puzzles.jsonl"), new PuzzleFinder(games, engine, lens));
  }

  @Override
  public StudyEngine engine() {
    return engine;
  }

  @Override
  public HumanLens lens() {
    return lens;
  }

  @Override
  public StudySettings settings() {
    return settings;
  }

  @Override
  public AnswerLog answers() {
    return answers;
  }

  @Override
  public GameShelf games() {
    return games;
  }

  @Override
  public PuzzlePool puzzles() {
    return puzzles;
  }

  @Override
  public MyGames myGames() {
    return myGames;
  }

  @Override
  public void openMyGames() {
    opened++;
  }

  @Override
  public BufferedImage wood() {
    return null;
  }

  @Override
  public BufferedImage stone(boolean black, int size) {
    return null;
  }

  @Override
  public void downloadHumanNetwork(
      java.util.function.DoubleConsumer progress, Consumer<String> done) {
    done.accept("not here");
  }

  @Override
  public void close() {
    games.close();
    engine.close();
    myGames.close();
    answers.close();
  }
}
