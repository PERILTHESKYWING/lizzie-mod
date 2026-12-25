package featurecat.lizzie.gui;

import featurecat.lizzie.progress.Month;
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
import java.util.Collections;
import java.util.EnumMap;
import java.util.Enumeration;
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
 * Progress on the phone: the desktop's pages with what the computer packed ({@link Pocket}) and
 * the training of both. The page keeps the last package, so it opens without the computer, too.
 */
public final class PhoneProgress {
  /** What the page does for Progress. */
  public interface Page extends JSObject {
    void openGame(int id);

    /** The record of a game, as SGF. */
    void moves(int id, PhoneDesk.Answer answer);

    void train();

    void knock();

    /** The whole of the screen, for a film. */
    HTMLElement screen();

    /** Another page of Progress is on show, or its words changed. */
    void turned();

    /** Opens the page of a player. */
    void player(String id);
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
  private static ProgressNav.Place place = ProgressNav.Place.OVERVIEW;
  private static final Map<ProgressNav.Place, ProgressPage> PAGES =
      new EnumMap<>(ProgressNav.Place.class);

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
      page.openGame(gameId);
    }

    @Override
    public void moves(int gameId, Consumer<KifuGame> then) {
      page.moves(
          gameId,
          (sgf, problem) -> {
            if (sgf == null) return;
            try {
              then.accept(KifuGame.parse(sgf));
            } catch (IllegalArgumentException e) {
              LOG.warn("Cannot read game {}", gameId, e);
            }
          });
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
      page.player(id);
    }

    @Override
    public void addPlayers() {}
  }

  public static void begin(Page host, HTMLElement holder) {
    page = host;
    if (stage == null) {
      stage = new Stage();
      seen = ProgressSeen.open(FOLDER);
      Desk desk = new Desk();
      PAGES.put(ProgressNav.Place.OVERVIEW, new PhoneLevelPage(desk, to -> go(to.name())));
      PAGES.put(ProgressNav.Place.TITLES, new PhoneTitlesPage(desk));
      PAGES.put(ProgressNav.Place.FEATS, new PhoneFeatsPage(desk));
      PAGES.put(ProgressNav.Place.GRAPHS, new PhoneGraphsPage(desk));
      PAGES.put(ProgressNav.Place.MONTH, new PhoneMonthPage(desk, PhoneProgress::film));
      PAGES.put(ProgressNav.Place.WALL, new PhoneWallPage(desk));
      if (Files.exists(PACKED)) {
        try {
          pocket = Pocket.open(new JSONObject(Files.readString(PACKED)), FOLDER);
        } catch (IOException | JSONException e) {
          LOG.warn("Could not read {}", PACKED, e);
        }
      }
    }
    holder.appendChild(stage.element());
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

  /** What the computer packed; it is kept for the next time. */
  public static void take(String packed) {
    pocket = Pocket.receive(new JSONObject(packed), FOLDER, LocalDate.now());
    try {
      Files.createDirectories(FOLDER);
      Files.write(PACKED, packed.getBytes(StandardCharsets.UTF_8));
    } catch (IOException e) {
      LOG.warn("Could not keep {}", PACKED, e);
    }
  }

  /** Works everything out again, with what was trained since, and puts it on show. */
  public static void show() {
    if (pocket == null) return;
    Training.Log log = new Training.Log(PhoneStudy.answers().all(), ZoneId.systemDefault());
    progress = pocket.progress(log, LocalDate.now());
    for (ProgressPage each : PAGES.values()) each.show(progress);
    boolean came = !Screen.isHeld(stage);
    if (came) Screen.hold(stage);
    stage.open(PAGES.get(place));
    stage.revalidate();
    if (came) PAGES.get(place).enter();
  }

  public static void go(String name) {
    ProgressNav.Place to = ProgressNav.Place.valueOf(name);
    if (to == place || !PAGES.containsKey(to)) return;
    place = to;
    stage.open(PAGES.get(to));
    PAGES.get(to).enter();
    page.turned();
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
      all.put(
          new JSONArray()
              .put(each.name())
              .put(TEXTS.get("page." + each.name().toLowerCase(Locale.ROOT)))
              .put(each == place));
    }
    return all.toString();
  }

  public static void close() {
    PAGES.get(place).leave();
    Screen.drop(stage);
  }
}
