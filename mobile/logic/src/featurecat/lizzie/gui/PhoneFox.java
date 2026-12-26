package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.OpeningImporter.FoxGame;
import featurecat.lizzie.explorer.OpeningImporter.FoxSource;
import featurecat.lizzie.explorer.OpeningImporter.Later;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/** Fox games as the page fetches them. */
final class PhoneFox implements FoxSource {
  /** Longer than a look at a player's games takes, which starts over with every answer. */
  private static final long KEPT = 60_000;

  private final PhoneDesk.Page page;
  private final Map<String, Answer> answers = new HashMap<>();

  PhoneFox(PhoneDesk.Page page) {
    this.page = page;
  }

  /** What came, or what went wrong instead. */
  private record Answer(String text, String problem, long at) {}

  /** The page cannot be waited for, so an answer stays here until it was asked for again. */
  private String ask(String what, String of, String after) throws IOException {
    long now = System.currentTimeMillis();
    answers.values().removeIf(old -> now - old.at() > KEPT);
    String question = String.join(" ", what, after, of);
    Answer answer = answers.get(question);
    if (answer == null) throw new Coming(question, what, of, after);
    if (answer.problem() == null) return answer.text();
    answers.remove(question);
    throw new IOException(answer.problem());
  }

  private final class Coming extends Later {
    private final List<Runnable> waiting = new ArrayList<>();

    Coming(String question, String what, String of, String after) {
      page.fox(
          what,
          of,
          after,
          (text, problem) -> {
            answers.put(question, new Answer(text, problem, System.currentTimeMillis()));
            waiting.forEach(Runnable::run);
          });
    }

    @Override
    public void then(Runnable again) {
      waiting.add(again);
    }
  }

  @Override
  public String findUid(String accountName) throws IOException {
    return ask("uid", accountName, "");
  }

  @Override
  public String nick(String wanted, String uid) throws IOException {
    return wanted.equals(uid) ? ask("nick", uid, "") : wanted;
  }

  @Override
  public List<FoxGame> games(String uid, String after) throws IOException {
    JSONArray list = new JSONArray(ask("games", uid, after));
    List<FoxGame> games = new ArrayList<>();
    for (int i = 0; i < list.length(); i++) {
      JSONObject game = list.getJSONObject(i);
      String day = game.getString("date");
      games.add(
          new FoxGame(
              game.getString("id"),
              day.length() < 10 ? null : LocalDate.parse(day.substring(0, 10))));
    }
    return games;
  }

  @Override
  public String download(String gameId) throws IOException {
    return ask("game", gameId, "");
  }

  @Override
  public String toSgf(String record) {
    return record;
  }
}
