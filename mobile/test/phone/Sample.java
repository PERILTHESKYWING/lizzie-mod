package featurecat.lizzie.progress;

import featurecat.lizzie.rating.PlayerDirectory;
import featurecat.lizzie.rating.PlayerRatings;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Writes what a computer packs for the phone's Progress, from a year of made-up games; see open.mjs. */
public final class Sample {
  private Sample() {}

  public static void main(String[] args) throws Exception {
    LocalDate today = LocalDate.now();
    Path folder = Files.createTempDirectory("progress");
    Games.since(folder, "lin", today.minusDays(100));
    Random random = new Random(5);
    List<PlayerRatings.Game> games = new ArrayList<>();
    for (int i = 0; i < 120; i++) {
      double mine = Games.noisy(random, 2 + i / 60.0);
      games.add(
          new PlayerRatings.Game(
              i,
              today.minusDays(2 * (119 - i)).toString(),
              "Lin",
              i % 9 == 0 ? "棋童小七" : "A long name of a club " + i % 7,
              "3d",
              i % 2 == 0 ? "2d" : "",
              i % 3 == 0 ? "W+R" : "B+2.5",
              false,
              Games.rating(mine, Games.noisy(random, 3), Games.story(200, 0.6, 1.2))));
    }
    Progress progress =
        new Progress.Library(games, PlayerDirectory.of(List.of(), List.of()))
            .of("lin", today, folder, Games.puzzles(today.minusDays(9), 9, 30), true);
    System.out.println(Pocket.pack(progress, folder));
  }
}
