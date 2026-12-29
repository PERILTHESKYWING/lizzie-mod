package featurecat.lizzie.boss;

import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.practice.Classics;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyRank;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Looks for starts in the games that come with the app. A program, not a test: {@code ChallengeFarm
 * FILE FROM TO RANK...} appends what it finds in the games FROM to TO, for each rank such as "3d".
 */
final class ChallengeFarm {
  public static void main(String[] args) throws Exception {
    Path file = Path.of(args[0]);
    List<PlayedGame> games =
        Classics.games().subList(Integer.parseInt(args[1]), Integer.parseInt(args[2]));
    RealKataGo kataGo = new RealKataGo();
    StudyEngine engine = new StudyEngine(() -> kataGo);
    ExecutorService hands = Executors.newFixedThreadPool(3);
    for (PlayedGame game : games) {
      hands.submit(
          () -> {
            for (int i = 3; i < args.length; i++) {
              StringBuffer log = new StringBuffer();
              long begun = System.currentTimeMillis();
              try {
                ChallengeFinder finder = new ChallengeFinder(engine);
                finder.notes = note -> log.append("  ").append(note).append('\n');
                int level = StudyRank.parse(args[i], StudyRank.DEFAULT).index();
                for (Challenge start :
                    finder.search(game, level, false, new StudyEngine.Job()).get()) {
                  synchronized (file) {
                    Files.writeString(
                        file,
                        start.json() + "\n",
                        StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE,
                        StandardOpenOption.APPEND);
                  }
                }
              } catch (Exception e) {
                log.append(e).append('\n');
              }
              long seconds = (System.currentTimeMillis() - begun) / 1000;
              System.out.println(game.id() + " " + args[i] + " in " + seconds + " s\n" + log);
            }
          });
    }
    hands.shutdown();
    hands.awaitTermination(3, TimeUnit.DAYS);
    System.exit(0);
  }
}
