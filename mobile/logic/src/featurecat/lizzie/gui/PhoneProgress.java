package featurecat.lizzie.gui;

import featurecat.lizzie.house.House;
import featurecat.lizzie.house.Houses;
import featurecat.lizzie.progress.Month;
import featurecat.lizzie.progress.MyGame;
import featurecat.lizzie.progress.PlayDays;
import featurecat.lizzie.progress.Pocket;
import featurecat.lizzie.progress.Progress;
import featurecat.lizzie.progress.Training;
import featurecat.lizzie.rating.KifuGame;
import java.awt.Dimension;
import java.awt.Screen;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.function.Consumer;
import javax.swing.JPanel;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.teavm.jso.JSObject;
import org.teavm.jso.dom.html.HTMLElement;

/**
 * Progress on the phone: the desktop's pages with what the computer packed ({@link Pocket}) and the
 * training of both. The page keeps the last package, so it opens without the computer, too.
 */
public final class PhoneProgress {
  /** What the page does for Progress. */
  public interface Page extends JSObject {
    void openGame(String sgf);

    /** Asks the computer; the answer is its JSON, or null and what went wrong. */
    void ask(String question, PhoneDesk.Answer answer);

    /** The computer was given work: how it is doing comes in {@link #says}. */
    void follow();

    void train();

    void knock();

    /** Lets the player pick kifus and sends them to the computer: "" when they are there. */
    void kifus(PhoneDesk.Answer done);

    /** The text of a game the player has copied. */
    void copied(PhoneDesk.Answer sgf);

    /** The game on the phone's board, or "". */
    String board();

    /** Asks the player for a line of text, or for a day. */
    void write(String title, String about, String now, boolean day, PhoneDesk.Answer written);

    /** Something the player asked for could not be done. */
    void problem(String words);

    /** The whole of the screen, for a film. */
    HTMLElement screen();

    /** Another page of Progress is on show, or its words changed. */
    void turned();
  }

  private static final Logger LOG = LoggerFactory.getLogger(PhoneProgress.class);

  /** Beside the answers, so the page keeps all of it, see Shelf. */
  static final Path FOLDER = LiveStudyDesk.folder().resolve("pc");

  private static final Path PACKED = FOLDER.resolve("progress.json");

  private static final ProgressTexts TEXTS = new ProgressTexts(new Words());

  private static Page page;
  private static Stage stage;
  private static Pocket pocket;
  private static Progress progress;
  private static ProgressSeen seen;
  private static PhoneRecords records;
  private static ProgressNav.Place place = ProgressNav.Place.OVERVIEW;
  private static final Map<ProgressNav.Place, ProgressPage> PAGES =
      new EnumMap<>(ProgressNav.Place.class);
  private static PhonePlayerPage player;
  private static Houses houses = Houses.EMPTY;
  private static PhoneGames games;

  /** The page of a player is on show, opened from the page {@link #place} says. */
  private static boolean onPlayer;

  private PhoneProgress() {}

  /** The desktop's words, which the page has. */
  private static final class Words extends ResourceBundle {
    @Override
    protected Object handleGetObject(String key) {
      String word = StudyTexts.get(key);
      return word.equals(key) ? null : word;
    }

    @Override
    public Enumeration<String> getKeys() {
      return Collections.emptyEnumeration();
    }

    @Override
    public Locale getLocale() {
      return Locale.ENGLISH;
    }
  }

  /** Holds the page on show, as wide as the phone and as high as it wants to be. */
  private static final class Stage extends JPanel {
    private int wide = 370;
    private ProgressPage shown;

    Stage() {
      super(null);
      setOpaque(false);
    }

    void open(ProgressPage next) {
      if (shown == next) return;
      if (shown != null) {
        shown.leave();
        remove(shown);
      }
      shown = next;
      add(next);
    }

    @Override
    public void doLayout() {
      if (getWidth() != wide) setSize(wide, getHeight());
      if (shown == null) return;
      Dimension size = shown.getPreferredSize();
      setSize(wide, size.height);
      shown.setBounds(0, 0, wide, size.height);
    }
  }

  private static final class Desk implements ProgressPage.Host {
    @Override
    public ProgressTexts texts() {
      return TEXTS;
    }

    @Override
    public void openGame(int gameId) {
      record(gameId, page::openGame, page::problem);
    }

    @Override
    public void moves(int gameId, Consumer<KifuGame> then) {
      MyGame game =
          progress.games().stream().filter(m -> m.id() == gameId).findFirst().orElse(null);
      String here = game == null ? null : records.get(game);
      Consumer<String> show =
          sgf -> {
            try {
              then.accept(KifuGame.parse(sgf));
              if (game != null) records.put(game, sgf);
              // a page has room for a board only when there is one
              PAGES.get(place).changed();
            } catch (IllegalArgumentException e) {
              LOG.warn("Cannot read game {}", gameId, e);
            }
          };
      if (here != null) show.accept(here);
      else record(gameId, show, problem -> {});
    }

    @Override
    public void knock() {
      page.knock();
    }

    @Override
    public ProgressSeen seen() {
      return seen;
    }

    @Override
    public void train() {
      page.train();
    }

    @Override
    public void player(String id) {
      PhoneProgress.player(id);
    }

    @Override
    public void addPlayers() {}
  }

  /** What the page of a player has the computer do. */
  private static final class Players implements ProgressPlayersPage.Desk {
    private void ask(JSONObject question) {
      PhoneProgress.ask(question, answer -> page.follow(), player::says);
    }

    @Override
    public void gradePlayer(String id) {
      ask(new JSONObject().put("do", "grade").put("who", id));
    }

    @Override
    public void stop() {
      ask(new JSONObject().put("do", "stop"));
    }

    @Override
    public void hang(String name) {
      ask(new JSONObject().put("do", "hang").put("name", name));
    }

    @Override
    public void takeDown(String id) {
      ask(new JSONObject().put("do", "takeDown").put("who", id));
    }

    @Override
    public void me(String name) {
      ask(new JSONObject().put("do", "me").put("name", name));
    }

    @Override
    public void alsoIs(ProgressPeople.Person person) {}

    @Override
    public void wall() {
      leave(ProgressNav.Place.WALL);
    }

    @Override
    public void houses() {
      leave(ProgressNav.Place.HOUSES);
    }

    /** From the page of the player to another one. */
    private void leave(ProgressNav.Place to) {
      onPlayer = false;
      if (place == to) put();
      else go(to.name());
    }
  }

  private static void ask(
      JSONObject question, Consumer<JSONObject> then, Consumer<String> problem) {
    page.ask(
        question.toString(),
        (text, why) -> {
          if (text == null) problem.accept(why);
          else then.accept(new JSONObject(text));
        });
  }

  /** The record of a game, which the computer has. */
  private static void record(int id, Consumer<String> then, Consumer<String> problem) {
    ask(
        new JSONObject().put("do", "record").put("game", id),
        answer -> then.accept(answer.getString("sgf")),
        problem);
  }

  public static void begin(Page host, HTMLElement holder) {
    page = host;
    if (stage == null) {
      stage = new Stage();
      seen = ProgressSeen.open(FOLDER);
      records = new PhoneRecords(FOLDER.resolve("records.json"));
      Desk desk = new Desk();
      for (ProgressNav.Place each : ProgressNav.Place.values()) PAGES.put(each, page(each, desk));
      player = new PhonePlayerPage(desk, new Players(), PhoneProgress::back);
      if (Files.exists(PACKED)) {
        try {
          JSONObject packed = new JSONObject(Files.readString(PACKED));
          pocket = Pocket.open(packed, FOLDER);
          houses(packed);
        } catch (IOException | JSONException e) {
          LOG.warn("Could not read {}", PACKED, e);
        }
      }
    }
    holder.appendChild(stage.element());
  }

  /**
   * The page of a place. A new place of the desktop's needs its line here, or the phone does not
   * compile. Its page is the desktop's own one, if that lays out for a width of 345, too.
   */
  private static ProgressPage page(ProgressNav.Place place, Desk desk) {
    return switch (place) {
      case OVERVIEW -> new PhoneLevelPage(desk, to -> go(to.name()));
      case GAMES -> {
        games = new PhoneGames(desk, page, PhoneProgress::ask, FOLDER.resolve("games.json"));
        yield games.page;
      }
      case TITLES -> new PhoneTitlesPage(desk);
      case FEATS -> new PhoneFeatsPage(desk);
      case GRAPHS -> new PhoneGraphsPage(desk);
      case MONTH -> new PhoneMonthPage(desk, PhoneProgress::film);
      case PLAYERS -> new ProgressPlayersPage(desk, PhoneProgress::ask);
      case HOUSES -> new ProgressHousesPage(
              desk,
              new ProgressHousesPage.Desk() {
                @Override
                public void join(House house) {
                  PhoneProgress.join(house);
                }

                @Override
                public void found() {}
              });
      case WALL -> new PhoneWallPage(desk);
    };
  }

  /** The width in the desktop's pixels. */
  public static void fit(int width) {
    stage.wide = width;
    stage.revalidate();
  }

  /** Whether there is anything to show. */
  public static boolean ready() {
    return pocket != null;
  }

  // The training of both: what the page sends and what comes back

  public static int answers() {
    return PhoneStudy.answers().count();
  }

  /** The answers after the first {@code count}, as a list of lines. */
  public static String answersSince(int count) {
    return new JSONArray(PhoneStudy.answers().since(count)).toString();
  }

  public static void takeAnswers(String lines) {
    JSONArray all = new JSONArray(lines);
    List<String> list = new ArrayList<>();
    for (int i = 0; i < all.length(); i++) list.add(all.getString(i));
    PhoneStudy.answers().take(list);
  }

  /** The days something was trained on the phone that leaves no answer. */
  public static String days() {
    JSONArray days = new JSONArray();
    for (LocalDate day : PlayDays.open(FOLDER).days()) days.put(day.toEpochDay());
    return days.toString();
  }

  /** Something was trained that leaves no answer. */
  static void trained() {
    PlayDays.open(FOLDER).add(LocalDate.now());
  }

  /** What the computer packed; it is kept for the next time. */
  public static void take(String packed) {
    JSONObject all = new JSONObject(packed);
    pocket = Pocket.receive(all, FOLDER, LocalDate.now());
    houses(all);
    try {
      Files.createDirectories(FOLDER);
      Files.write(PACKED, packed.getBytes(StandardCharsets.UTF_8));
    } catch (IOException e) {
      LOG.warn("Could not keep {}", PACKED, e);
    }
  }

  /** The player chooses a house: the page shows it at once, and the computer keeps it. */
  private static void join(House house) {
    Houses before = houses;
    houses(before.with(house));
    ask(
        new JSONObject().put("do", "house").put("house", house.name()),
        answer -> {},
        problem -> {
          houses(before);
          page.problem(problem);
        });
  }

  /** Everybody's house, which a computer with an older Lizzie does not send. */
  private static void houses(JSONObject packed) {
    JSONObject all = packed.optJSONObject("houses");
    if (all != null) houses(Houses.open(all));
  }

  private static void houses(Houses now) {
    houses = now;
    ((ProgressHousesPage) PAGES.get(ProgressNav.Place.HOUSES)).houses(houses);
    ((ProgressPlayersPage) PAGES.get(ProgressNav.Place.PLAYERS)).houses(houses);
    player.houses(houses);
  }

  /** Works everything out again, with what was trained since, and puts it on show. */
  public static void show() {
    if (pocket == null) {
      // only the list of players, to say who one is
      place = ProgressNav.Place.PLAYERS;
    } else {
      Training.Log log = new Training.Log(PhoneStudy.answers().all(), ZoneId.systemDefault());
      progress = pocket.progress(log, LocalDate.now());
      for (ProgressPage each : PAGES.values()) each.show(progress);
      player.show(progress);
    }
    boolean came = !Screen.isHeld(stage);
    if (came) Screen.hold(stage);
    stage.open(onShow());
    stage.revalidate();
    if (came) onShow().enter();
  }

  private static ProgressPage onShow() {
    return onPlayer ? player : PAGES.get(place);
  }

  private static void put() {
    stage.open(onShow());
    onShow().enter();
    page.turned();
  }

  public static void go(String name) {
    ProgressNav.Place to = ProgressNav.Place.valueOf(name);
    if (to == place && !onPlayer || !PAGES.containsKey(to)) return;
    place = to;
    onPlayer = false;
    put();
  }

  private static void player(String id) {
    onPlayer = true;
    player.look(id);
    put();
    look();
  }

  private static void back() {
    onPlayer = false;
    put();
  }

  /** Asks for the player on show. */
  private static void look() {
    String id = player.id();
    ask(
        new JSONObject().put("do", "person").put("who", id),
        answer -> {
          if (!id.equals(player.id())) return;
          if (answer.has("who")) player.heard(answer);
          else player.says(answer.optString("words"));
        },
        problem -> {
          if (id.equals(player.id())) player.says(problem);
        });
  }

  /** How the computer is doing; once it is done its lists may say something else. */
  public static void says(boolean busy, String words, boolean done) {
    if (stage == null) return;
    player.status(new ProgressFeed.Status(busy, words));
    if (!done) return;
    ((ProgressPlayersPage) PAGES.get(ProgressNav.Place.PLAYERS)).renew();
    if (games.page.isShowing()) games.look();
    if (onPlayer) look();
  }

  /** Plays the film of a month over the whole screen. */
  private static void film(Month month, ProgressBoard best) {
    HTMLElement screen = page.screen();
    PhoneFilm[] film = new PhoneFilm[1];
    film[0] =
        new PhoneFilm(
            TEXTS,
            month,
            progress.track(),
            best,
            page::knock,
            () -> {
              Screen.drop(film[0]);
              screen.removeChild(film[0].element());
            });
    double scale = Screen.scale();
    film[0].setBounds(
        0,
        0,
        (int) Math.ceil(screen.getClientWidth() / scale),
        (int) Math.ceil(screen.getClientHeight() / scale));
    film[0].element().getStyle().setProperty("z-index", "2");
    screen.appendChild(film[0].element());
    Screen.hold(film[0]);
    film[0].start();
  }

  /** The pages there are, in their order: [[key, name, whether it is on show], ...]. */
  public static String places() {
    JSONArray all = new JSONArray();
    for (ProgressNav.Place each : PAGES.keySet()) {
      if (each == ProgressNav.Place.HOUSES && !PAGES.get(each).ready()) continue;
      all.put(
          new JSONArray()
              .put(each.name())
              .put(TEXTS.get("page." + each.name().toLowerCase(Locale.ROOT)))
              .put(each == place));
    }
    return all.toString();
  }

  public static void close() {
    onShow().leave();
    Screen.drop(stage);
  }
}
