package featurecat.lizzie.gui;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.function.Consumer;
import javax.swing.Timer;
import org.json.JSONException;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The desktop's page of games on the phone. The computer has the games: it is asked what the page
 * shows, and told what the player adds and corrects. What it said last stays on the phone.
 */
final class PhoneGames implements ProgressGamesPage.Desk {
  private static final Logger LOG = LoggerFactory.getLogger(PhoneGames.class);

  /** Between two looks while the computer is at it, and while it finds out about opponents. */
  private static final int SOON = 1200;

  private static final int LATER = 10_000;

  /** Looks after something was asked for, as the computer begins a moment later. */
  private static final int LOOKS = 3;

  final ProgressGamesPage page;
  private final PhoneProgress.Page phone;
  private final ProgressPlayersPage.Computer computer;
  private final ProgressTexts texts;
  private final Path kept;
  private final Timer again = new Timer(SOON, e -> look());
  private String mark = "";
  private int looks;

  PhoneGames(
      ProgressPage.Host host,
      PhoneProgress.Page phone,
      ProgressPlayersPage.Computer computer,
      Path kept) {
    this.phone = phone;
    this.computer = computer;
    this.texts = host.texts();
    this.kept = kept;
    again.setRepeats(false);
    page =
        new ProgressGamesPage(host, this) {
          @Override
          void enter() {
            super.enter();
            look();
          }

          @Override
          void leave() {
            super.leave();
            again.stop();
          }
        };
    page.said(texts.get("loading"));
    if (!Files.exists(kept)) return;
    try {
      take(new JSONObject(Files.readString(kept)));
    } catch (IOException | JSONException | IllegalArgumentException e) {
      LOG.warn("Could not read {}", kept, e);
    }
  }

  private void take(JSONObject answer) {
    if (!answer.has("games")) return;
    page.games(PocketGames.open(answer.getJSONObject("games")));
    mark = answer.getString("mark");
  }

  /** What the computer has now. */
  void look() {
    ask(new JSONObject(), problem -> {
      page.said(problem);
      page.changed();
    });
  }

  private void ask(JSONObject question, Consumer<String> problem) {
    computer.ask(
        question.put("do", "games").put("have", page.ready() ? mark : ""), this::heard, problem);
  }

  /** Has the computer do something; what comes of it shows a little later. */
  private void act(String what, JSONObject with) {
    looks = LOOKS;
    ask(with.put("act", what), phone::problem);
  }

  private void heard(JSONObject answer) {
    page.reading(answer.optBoolean("adding"));
    ScoutState opponents = PocketGames.scout(answer.getJSONArray("opponents"));
    page.opponents(opponents);
    boolean fresh = answer.has("games");
    boolean before = !mark.isEmpty();
    if (fresh) {
      take(answer);
      try {
        Files.createDirectories(kept.getParent());
        Files.write(kept, answer.toString().getBytes(StandardCharsets.UTF_8));
      } catch (IOException e) {
        LOG.warn("Could not keep {}", kept, e);
      }
    }
    page.changed();
    boolean busy = answer.optBoolean("busy");
    // other games make another level: the figures of the other pages follow
    if (busy || fresh && before) phone.follow();
    if (looks > 0) looks--;
    else if (!busy && !searches(opponents)) return;
    if (!page.isShowing()) return;
    again.setInitialDelay(busy || looks > 0 ? SOON : LATER);
    again.restart();
  }

  private static boolean searches(ScoutState opponents) {
    return switch (opponents.doing()) {
      case WAITING, FETCHING, GRADING -> true;
      case OFF, NO_GAMES, DONE, NO_FOX, FAILED -> false;
    };
  }

  // ---- what the player does

  @Override
  public boolean home() {
    return false;
  }

  @Override
  public void choose() {
    phone.kifus(
        (sent, problem) -> {
          looks = LOOKS;
          if (sent != null) look();
          else if (problem != null) phone.problem(problem);
        });
  }

  @Override
  public void paste() {
    phone.copied(
        (sgf, problem) -> {
          if (sgf != null) act("take", new JSONObject().put("sgf", sgf));
          else if (problem != null) phone.problem(problem);
        });
  }

  @Override
  public void board() {
    String sgf = phone.board();
    if (sgf.isEmpty()) phone.problem(texts.get("games.boardEmpty"));
    else act("take", new JSONObject().put("sgf", sgf).put("board", true));
  }

  @Override
  public void undo() {
    act("undo", new JSONObject());
  }

  @Override
  public void date(ProgressGames.Row game) {
    LocalDate day = game.day() == null ? LocalDate.now() : game.day();
    phone.write(
        texts.get("games.when"),
        ProgressGamesPage.whose(game),
        day.toString(),
        true,
        (written, problem) -> {
          if (written == null) return;
          act("date", new JSONObject().put("game", game.id()).put("day", written));
        });
  }

  @Override
  public void side(int game, boolean black) {
    act("side", new JSONObject().put("game", game).put("black", black));
  }

  @Override
  public void alsoMe(String name) {
    act("alsoMe", new JSONObject().put("name", name));
  }

  @Override
  public void noneOfThem() {
    act("noneOfThem", new JSONObject());
  }

  @Override
  public void addFox() {
    phone.write(
        texts.get("games.addFox"),
        texts.get("games.addFoxAbout"),
        "",
        false,
        (name, problem) -> {
          if (name != null) act("addFox", new JSONObject().put("name", name));
        });
  }

  @Override
  public void removeFox(String name) {
    act("removeFox", new JSONObject().put("name", name));
  }

  /** The folders of the computer are chosen there. */
  @Override
  public void addFolder() {}

  @Override
  public void removeFolder(String path) {
    act("removeFolder", new JSONObject().put("path", path));
  }

  @Override
  public void opponents(boolean on) {
    act("opponents", new JSONObject().put("on", on));
  }

  @Override
  public void opponentsDepth(int depth) {
    act("depth", new JSONObject().put("depth", depth));
  }
}
