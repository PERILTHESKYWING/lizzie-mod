package featurecat.lizzie.gui;

import featurecat.lizzie.ghost.Ghost;
import featurecat.lizzie.ghost.GhostStyle;
import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.study.AnswerLog;
import java.awt.Component;
import java.awt.Screen;
import java.util.Set;
import javax.swing.JLayeredPane;
import org.json.JSONArray;
import org.teavm.jso.canvas.CanvasRenderingContext2D;
import org.teavm.jso.dom.html.HTMLElement;

/** The desktop's Train menu for the phone: its tools, with the page as their window. */
public final class PhoneStudy {
  private static PhoneDesk desk;
  private static StudyHome home;
  private static JLayeredPane window;
  private static StrengthTool strength;
  private static boolean practising;
  private static String place = "";

  private PhoneStudy() {}

  /** Puts the tools' column into {@code panel}, and what lies over the board into {@code over}. */
  public static void begin(PhoneDesk.Page page, HTMLElement panel, HTMLElement over) {
    desk = new PhoneDesk(page);
    home = new StudyHome(desk);
    window = new JLayeredPane();
    window.element().getStyle().setProperty("pointer-events", "none");
    home.addTo(window);
    for (Component part : window.getComponents()) {
      if (part instanceof StudyPanel || part instanceof StudyCard) {
        part.element().getStyle().setProperty("pointer-events", "auto");
      }
    }
    window.remove(home.panel());
    over.appendChild(window.element());
    panel.appendChild(home.panel().element());
    Screen.hold(window);
    Screen.hold(home.panel());
  }

  /** The page's size changed: {@code scale} is how large a pixel of the desktop is. */
  public static void size(double scale) {
    Screen.setScale(scale);
    JSONArray room = new JSONArray(desk.page().room());
    window.setBounds(
        0,
        0,
        (int) Math.ceil(room.getDouble(0) / scale),
        (int) Math.ceil(room.getDouble(1) / scale));
  }

  static PhoneDesk desk() {
    return desk;
  }

  /** The ghost made last, for the AI Coach; null without one. */
  static GhostStyle ghost() {
    return home.ghosts().style();
  }

  static void offer(Ghost ghost) {
    home.ghosts().offer(ghost);
  }

  /** What the player answered, in the drills and in Grill Me. */
  static AnswerLog answers() {
    return desk.answers();
  }

  public static void game(int size) {
    PhoneBoard.size(size);
  }

  /** What a phone does without of the desktop's Train menu: music from its speaker is no quiet one. */
  private static final Set<String> NOT_HERE = Set.of("study.music");

  /** The tool for one player's strength, which on the desktop is no tool of the Train menu. */
  private static final String STRENGTH = "strength";

  /** The desktop's Train menu: [[name, key of its words, whether it is a switch], ...]. */
  public static String items() {
    JSONArray all = new JSONArray();
    for (StudyItems.Item item : StudyItems.ALL) {
      if (NOT_HERE.contains(item.id())) continue;
      all.put(new JSONArray().put(item.id()).put(item.key()).put(item.state() != null));
    }
    return all.toString();
  }

  /** Opens a tool of the menu, or turns a switch. */
  public static void open(String id) {
    if (id.equals(STRENGTH)) strength();
    else StudyItems.of(id).action().accept(home);
  }

  public static boolean isOn(String id) {
    return StudyItems.of(id).state().test(home);
  }

  private static void strength() {
    if (strength == null) strength = new StrengthTool(desk);
    if (home.panel().tool() != strength) home.panel().open(strength);
  }

  /** Puts the boss fights into the page, which was asked to open them. */
  public static void bosses(HTMLElement holder) {
    BossWindow.current().into(holder);
  }

  public static void bossesFit(int width, int height) {
    BossWindow.current().fit(width, height);
  }

  /** The way back: ends a film, or leaves the fight; false when the page itself is to close. */
  public static boolean bossesBack() {
    return BossWindow.current().room().escape();
  }

  /** Begins the fight with a boss, or goes on with it; for the check of every screen. */
  public static void bossesFight(String id) {
    BossWindow.current().room().fight(featurecat.lizzie.boss.Boss.of(id));
  }

  public static void bossesHide() {
    BossWindow.current().hide();
  }

  /** Puts the practice window's board and its column into the page, which was asked to open it. */
  public static void practice(HTMLElement board, HTMLElement panel) {
    if (practising) return;
    practising = true;
    PracticeWindow practice = PracticeWindow.current();
    practice.onChange(desk.board()::relayout);
    board.appendChild(practice.place().element());
    panel.appendChild(practice.side().element());
    Screen.hold(practice.place());
    Screen.hold(practice.side());
  }

  /** How many drills there are, for the check that opens each (mobile/test/phone). */
  public static int practiceDrills() {
    return StudyHome.practiceWindow(desk).drills();
  }

  public static void practiceOpen(int drill) {
    PracticeWindow.current().open(drill);
  }

  /** What stands over the practice window's column. */
  public static String practiceTitle() {
    return PracticeWindow.current().title();
  }

  /** Whether a drill is on show, so there is a way back to the list. */
  public static boolean practiceDrill() {
    return PracticeWindow.current().isDrill();
  }

  public static void practiceHome() {
    PracticeWindow.current().home();
  }

  public static void practiceHide() {
    PracticeWindow.current().hide();
  }

  /** The side of the board, the width of the column and the room for it. */
  public static void practiceFit(int board, int width, int room) {
    PracticeWindow.current().fitBoard(board);
    PracticeWindow.current().fit(width, room);
  }

  /** The title of the tool on show, or null. */
  public static String title() {
    StudyTool tool = home.panel().tool();
    return tool == null ? null : tool.title();
  }

  public static void close() {
    home.makeRoom();
  }

  /** The page shows another position, or knows more about this one. */
  public static void look() {
    home.look();
    String now = desk.page().place();
    if (!now.equals(place)) desk.drawing().repaint();
    place = now;
  }

  /** A tap on the board; true when the tool on show took it. */
  public static boolean tap(int point) {
    return home.boardClicked(point % Board.boardWidth, point / Board.boardWidth);
  }

  /** The width of the column and the room for it, in the desktop's pixels. */
  public static void fit(int width, int room) {
    home.panel().fit(width, room);
  }

  /** Draws the tool's marks over the page's board, see {@link PhoneBoard#paintMarks}. */
  public static void paint(
      CanvasRenderingContext2D context, double left, double top, double square) {
    desk.board().paintMarks(context, left, top, square);
  }

  public static void forget() {
    BoardHistoryNode.forget();
  }
}
