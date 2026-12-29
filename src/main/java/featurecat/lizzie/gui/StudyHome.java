package featurecat.lizzie.gui;

import featurecat.lizzie.analysis.remote.PhoneVault;
import featurecat.lizzie.boss.BossBook;
import featurecat.lizzie.practice.Questions;
import featurecat.lizzie.study.CriticalMoments;
import featurecat.lizzie.util.Utils;
import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import javax.swing.JLayeredPane;
import javax.swing.SwingUtilities;

/**
 * Everything of the study tools the main window holds: the panel beside the board and its tools.
 */
final class StudyHome {
  private final StudyDesk desk;
  private final StudyPanel panel;
  private final StudyCaption caption = new StudyCaption();
  private final ThinkFirst thinkFirst;
  private final StudyMusic music;
  private HowHardTool howHard;
  private WorthTool worth;
  private AgesTool ages;
  private AskTool ask;
  private ProverbTool proverbs;
  private HighlightsTool highlights;
  private GuessTool guess;
  private GhostTool ghost;
  private PracticeWindow practice;
  private BossWindow bosses;
  private final MyGamesHome myGames;
  private final LiveAlerts alerts;
  private final GhostHome ghosts;
  private final PhoneHome phone;

  StudyHome(StudyDesk desk) {
    this(
        desk,
        new PhoneHome(desk.settings(), desk::engine, LiveStudyDesk::phoneGames, new PhoneVault()));
  }

  StudyHome(StudyDesk desk, PhoneHome phone) {
    this.desk = desk;
    this.panel = new StudyPanel(desk);
    this.thinkFirst =
        new ThinkFirst(
            desk.settings(),
            desk.game()::current,
            desk::boardTaken,
            hidden -> desk.hideSuggestions("think first", hidden),
            System::currentTimeMillis);
    this.music =
        new StudyMusic(
            desk.settings(),
            desk.game()::current,
            () -> thinkFirst.isHolding() || desk.boardTaken());
    this.myGames = new MyGamesHome(desk, panel, this::myGames);
    this.alerts = new LiveAlerts(desk, this::guess);
    this.ghosts = new GhostHome(desk, this::ghost);
    this.phone = phone;
  }

  StudyPanel panel() {
    return panel;
  }

  /** Puts the panel and what is drawn over the board into the window. */
  void addTo(JLayeredPane window) {
    window.add(desk.drawing(), Integer.valueOf(12));
    window.add(panel, Integer.valueOf(13));
    window.add(caption, Integer.valueOf(14));
    List<StudyCard> cards = List.of(myGames.card(), alerts.card(), ghosts.card());
    for (StudyCard card : cards) window.add(card, Integer.valueOf(14));
    desk.onRoom(() -> cards.forEach(card -> card.follow(desk.window())));
    phone.begin();
    desk.beginProgress();
  }

  /** The user's phone, which may use this computer's engine. */
  PhoneHome phone() {
    return phone;
  }

  StudyDesk desk() {
    return desk;
  }

  /** "How hard was it?" on the game on the board. */
  void howHard() {
    if (howHard == null) howHard = new HowHardTool(desk);
    open(howHard);
  }

  /** The player's level, league, name plate and seals. */
  void progress() {
    desk.showProgress();
  }

  /** "How big is it?" on the position on the board. */
  void worth() {
    if (worth == null) worth = new WorthTool(desk);
    open(worth);
  }

  /** "What would they play?" in the position on the board. */
  void ages() {
    if (ages == null) ages = new AgesTool(desk);
    open(ages);
  }

  /** "Ask why" on the position on the board. */
  void ask() {
    if (ask == null) ask = new AskTool(desk);
    open(ask);
  }

  /** "Proverbs" on the game on the board. */
  void proverbs() {
    if (proverbs == null) proverbs = new ProverbTool(desk);
    open(proverbs);
  }

  /** "Highlights" of the game on the board. */
  void highlights() {
    if (highlights == null) {
      highlights =
          new HighlightsTool(
              desk, LiveStudyDesk.folder().resolve("films"), new DesktopOutlet(() -> panel));
    }
    open(highlights);
  }

  /** "Guess the next move" of the game on the board. */
  void guess() {
    if (guess == null) guess = new GuessTool(desk);
    open(guess);
  }

  /** "Your ghost": an opponent made of the player's games. */
  void ghost() {
    if (ghost == null) ghost = new GhostTool(desk);
    open(ghost);
  }

  /** The ghost in the AI Coach. */
  GhostHome ghosts() {
    return ghosts;
  }

  /** "My Fox games": the player's own games, analysed. */
  void myGames() {
    open(myGames.tool());
  }

  /** The practice window with its drills. */
  void practice() {
    if (practice == null) practice = practiceWindow(desk.practice());
    practice.show(SwingUtilities.getWindowAncestor(panel));
  }

  /** Lanke Mountain with its boss fights. */
  void bosses() {
    if (bosses == null) bosses = new BossWindow(bossRoom(desk.practice()));
    bosses.show(SwingUtilities.getWindowAncestor(panel));
  }

  static BossRoom bossRoom(PracticeDesk desk) {
    Path folder = LiveStudyDesk.folder().resolve("bosses");
    BossBook book = new BossBook(folder.resolve("fights.json"));
    return new BossRoom(desk, book, new BossArena(desk, book, folder), desk.sound());
  }

  static PracticeWindow practiceWindow(PracticeDesk desk) {
    PracticeBoard board = new PracticeBoard(desk);
    Questions questions = new Questions(desk.games(), desk.engine(), new Random());
    return new PracticeWindow(
        board,
        List.of(
            new ComebackDrill(desk, board, Clock.systemDefaultZone()),
            new PuzzleDrill(desk, board, desk.puzzles()),
            new RushDrill(desk, board, desk.puzzles()),
            new GuessDrill(desk, board),
            new ReadAheadDrill(desk, board, new Random()),
            new CountDrill(desk, board, questions),
            new SenteDrill(desk, board, questions),
            new WeakGroupDrill(desk, board, questions)));
  }

  StudyCaption caption() {
    return caption;
  }

  StudyMusic music() {
    return music;
  }

  ThinkFirst thinkFirst() {
    return thinkFirst;
  }

  /**
   * Goes to the next position of the game where one move is far better than any other (or back to
   * the one before), and gives the player time to find it.
   */
  void critical(boolean forward) {
    GrillMeHost game = desk.game();
    if (desk.boardTaken() || game.current() == null) return;
    Optional<CriticalMoments.Moment> moment = CriticalMoments.next(game.current(), forward);
    if (moment.isEmpty()) {
      boolean unknown = CriticalMoments.isUnknown(game.current(), forward);
      String none = forward ? "Study.critical.none" : "Study.critical.noneBefore";
      say(StudyTexts.get(unknown ? "Study.noAnalysis" : none));
      return;
    }
    thinkFirst.reveal();
    game.show(moment.get().node());
    thinkFirst.think();
    game.refreshBoard();
    say(StudyTexts.get("Study.critical.here", String.valueOf(Math.round(moment.get().gap()))));
  }

  /** Writes a line at the foot of the board for a moment. */
  void say(String text) {
    Rectangle board = desk.boardArea();
    if (board != null) caption.say(text, board);
  }

  /** The shortcuts of the study tools; true when this was one. */
  boolean keyPressed(KeyEvent event) {
    if (event.getModifiersEx() != KeyEvent.ALT_DOWN_MASK) return false;
    int key = event.getKeyCode();
    if (key != KeyEvent.VK_DOWN && key != KeyEvent.VK_UP) return false;
    critical(key == KeyEvent.VK_DOWN);
    event.consume();
    return true;
  }

  private void open(StudyTool tool) {
    if (desk.boardTaken()) {
      Utils.showMsg(StudyTexts.get("Study.boardTaken"));
      return;
    }
    desk.clearSide();
    panel.open(tool);
  }

  /** Another panel takes the column beside the board. */
  void makeRoom() {
    panel.close();
  }

  /** The window was refreshed. */
  void look() {
    desk.drawing().follow(desk.boardArea());
    thinkFirst.look();
    music.look();
    myGames.look();
    alerts.look();
    ghosts.look();
    panel.look();
  }

  /** A left click on the main panel; true when the tool on show took it. */
  boolean boardClicked(int screenX, int screenY) {
    return panel.boardClicked(screenX, screenY);
  }

  /** The app closes. */
  void shutDown() {
    music.close();
    phone.close();
    desk.closeProgress();
    desk.engine().close();
    desk.practice().close();
    desk.myGames().close();
  }
}
