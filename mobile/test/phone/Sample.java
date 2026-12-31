package featurecat.lizzie.progress;

import featurecat.lizzie.house.Houses;
import featurecat.lizzie.house.Sorting;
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
    System.out.println(Pocket.pack(progress, folder).put("houses", houses(random).pack()));
  }

  /** The player between two houses, and forty others. */
  private static Houses houses(Random random) {
    List<Sorting.Stand> way = List.of(new Sorting.Stand(1, 0.5, 20300), new Sorting.Stand(0, 1, 20400));
    List<Sorting.Stand> walk = List.of(new Sorting.Stand(1, 1, 1), new Sorting.Stand(-0.6, 0.5, 120));
    List<Houses.Member> all = new ArrayList<>();
    all.add(new Houses.Member("lin", "Lin", new Sorting(-0.6, 0.5, 0.3, 120, way, walk)));
    for (int i = 0; i < 40; i++) {
      String name = i == 0 ? "棋童小七" : "A long name of a club " + i;
      double reach = 1.5 * random.nextGaussian();
      double height = 1.5 * random.nextGaussian();
      all.add(
          new Houses.Member(
              i == 0 ? name : name.replace(" ", "").toLowerCase(),
              name,
              new Sorting(reach, height, 0.3, 120 - i, List.of(), List.of())));
    }
    return new Houses("lin", 120, all);
  }
}
