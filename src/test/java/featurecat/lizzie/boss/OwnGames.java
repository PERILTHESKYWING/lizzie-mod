package featurecat.lizzie.boss;

import featurecat.lizzie.explorer.OpeningImporter;
import featurecat.lizzie.mygames.MyGames;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Locale;
import java.util.function.IntToDoubleFunction;
import org.json.JSONArray;
import org.json.JSONObject;

/** Analysed Fox games of a player called "me", as the app keeps them. */
final class OwnGames {
  static final int MOVES = 120;

  private OwnGames() {}

  /**
   * Keeps a game that "me" played with Black and lost. T1 is always the best move, S1 as good.
   *
   * @param lead Black's lead after so many moves
   * @param mistakes the numbers of the player's mistakes
   */
  static void keep(Path folder, String id, String date, IntToDoubleFunction lead, int... mistakes)
      throws IOException {
    keep(folder, id, date, true, "LOST", lead, mistakes);
  }

  static void keep(
      Path folder,
      String id,
      String date,
      boolean black,
      String result,
      IntToDoubleFunction lead,
      int... mistakes)
      throws IOException {
    StringBuilder sgf = new StringBuilder("(;SZ[19]KM[7.5]RU[Chinese]DT[" + date + "]");
    sgf.append(black ? "PB[me]PW[huanle_88]WR[4段]" : "PB[huanle_88]PW[me]BR[4段]").append("RE[W+R]");
    sgf.append(analysis(0, lead));
    for (int i = 0; i < MOVES; i++) {
      sgf.append(i % 2 == 0 ? ";B[" : ";W[").append(point(i)).append(']');
      sgf.append(analysis(i + 1, lead));
    }
    Files.writeString(folder.resolve(id + ".sgf"), sgf.append(')'));
    JSONArray list = new JSONArray();
    for (int number : mistakes) {
      double lost = lead.applyAsDouble(number - 1) - lead.applyAsDouble(number);
      list.put(new JSONArray().put(number).put("A1").put(black ? lost : -lost));
    }
    JSONObject game =
        new JSONObject()
            .put("account", "me")
            .put("id", id)
            .put("date", date)
            .put("black", black)
            .put("opponent", "huanle_88")
            .put("rank", "4段")
            .put("result", result)
            .put("moves", MOVES)
            .put("state", "READY")
            .put("mistakes", list)
            .put("opened", false);
    Files.writeString(
        folder.resolve("games.jsonl"),
        game + "\n",
        StandardOpenOption.CREATE,
        StandardOpenOption.APPEND);
  }

  /** Every second point of every second row, so that nothing is ever captured. */
  private static String point(int move) {
    return "" + (char) ('a' + 2 * (move % 9)) + (char) ('a' + move / 9);
  }

  private static String analysis(int moves, IntToDoubleFunction lead) {
    double mine = lead.applyAsDouble(moves) * (moves % 2 == 0 ? 1 : -1);
    return String.format(
        Locale.ROOT,
        "LZ[KataGo %.2f 120 %.2f 0.0 0.0\n%s info %s info %s]",
        100 - 100 * FakeKataGo.odds(mine),
        mine,
        move("T1", 80, mine),
        move("S1", 20, mine - 0.5),
        move("R1", 20, mine - 9));
  }

  private static String move(String name, int visits, double lead) {
    return String.format(
        Locale.ROOT,
        "move %s visits %d winrate %d scoreMean %.2f prior 1000 order 0 pv %s %s",
        name,
        visits,
        Math.round(10000 * FakeKataGo.odds(lead)),
        lead,
        name,
        name.equals("T1") ? "S1" : "T1");
  }

  /** The games in {@code folder}, without anybody to fetch more from. */
  static MyGames open(Path folder, FakeKataGo kataGo) {
    MyGames games =
        new MyGames(
            folder,
            new OpeningImporter.FoxSource() {
              @Override
              public String findUid(String name) {
                return "";
              }

              @Override
              public String nick(String wanted, String uid) {
                return wanted;
              }

              @Override
              public List<OpeningImporter.FoxGame> games(String uid, String after) {
                return List.of();
              }

              @Override
              public String download(String id) {
                return null;
              }

              @Override
              public String toSgf(String record) {
                return record;
              }
            },
            kataGo.engine);
    games.follow("me");
    return games;
  }
}
