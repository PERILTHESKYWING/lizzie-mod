package featurecat.lizzie.phoneapp;

import featurecat.lizzie.gui.PhoneBoard;
import featurecat.lizzie.gui.PhoneCoach;
import featurecat.lizzie.gui.PhoneDesk;
import featurecat.lizzie.gui.PhoneGrill;
import featurecat.lizzie.gui.PhoneProgress;
import featurecat.lizzie.gui.PhoneStudy;
import org.teavm.jso.JSExport;
import org.teavm.jso.canvas.CanvasRenderingContext2D;
import org.teavm.jso.dom.html.HTMLElement;

/**
 * What the page calls: every door into Lizzie's training code, since only this class is exported.
 */
public final class Logic {
  private Logic() {}

  // The Train menu

  @JSExport
  public static void study(PhoneDesk.Page page, HTMLElement panel, HTMLElement over) {
    PhoneStudy.begin(page, panel, over);
  }

  @JSExport
  public static void studySize(double scale) {
    PhoneStudy.size(scale);
  }

  @JSExport
  public static void studyGame(int size) {
    PhoneStudy.game(size);
  }

  @JSExport
  public static String studyItems() {
    return PhoneStudy.items();
  }

  @JSExport
  public static void studyOpen(String id) {
    PhoneStudy.open(id);
  }

  @JSExport
  public static boolean studyOn(String id) {
    return PhoneStudy.isOn(id);
  }

  @JSExport
  public static String studyTitle() {
    return PhoneStudy.title();
  }

  @JSExport
  public static void bosses(HTMLElement holder) {
    PhoneStudy.bosses(holder);
  }

  @JSExport
  public static void bossesFit(int width, int height) {
    PhoneStudy.bossesFit(width, height);
  }

  @JSExport
  public static boolean bossesBack() {
    return PhoneStudy.bossesBack();
  }

  @JSExport
  public static void bossesFight(String id) {
    PhoneStudy.bossesFight(id);
  }

  @JSExport
  public static void bossesHide() {
    PhoneStudy.bossesHide();
  }

  @JSExport
  public static void practice(HTMLElement board, HTMLElement panel) {
    PhoneStudy.practice(board, panel);
  }

  @JSExport
  public static int practiceDrills() {
    return PhoneStudy.practiceDrills();
  }

  @JSExport
  public static void practiceOpen(int drill) {
    PhoneStudy.practiceOpen(drill);
  }

  @JSExport
  public static String practiceTitle() {
    return PhoneStudy.practiceTitle();
  }

  @JSExport
  public static boolean practiceDrill() {
    return PhoneStudy.practiceDrill();
  }

  @JSExport
  public static void practiceHome() {
    PhoneStudy.practiceHome();
  }

  @JSExport
  public static void practiceHide() {
    PhoneStudy.practiceHide();
  }

  @JSExport
  public static void practiceFit(int board, int width, int room) {
    PhoneStudy.practiceFit(board, width, room);
  }

  @JSExport
  public static void studyClose() {
    PhoneStudy.close();
  }

  @JSExport
  public static void studyLook() {
    PhoneStudy.look();
  }

  @JSExport
  public static boolean studyTap(int point) {
    return PhoneStudy.tap(point);
  }

  @JSExport
  public static void studyFit(int width, int room) {
    PhoneStudy.fit(width, room);
  }

  @JSExport
  public static void studyPaint(
      CanvasRenderingContext2D context, double left, double top, double square) {
    PhoneStudy.paint(context, left, top, square);
  }

  // The files of the tools, see Shelf

  @JSExport
  public static String files(String folder) {
    return Shelf.list(folder);
  }

  @JSExport
  public static String fileRead(String file) {
    return Shelf.read(file);
  }

  @JSExport
  public static void fileWrite(String file, String text) {
    Shelf.write(file, text);
  }

  // Progress

  @JSExport
  public static void progress(PhoneProgress.Page page, HTMLElement holder) {
    PhoneProgress.begin(page, holder);
  }

  @JSExport
  public static void progressFit(int width) {
    PhoneProgress.fit(width);
  }

  @JSExport
  public static boolean progressReady() {
    return PhoneProgress.ready();
  }

  @JSExport
  public static void progressTake(String packed) {
    PhoneProgress.take(packed);
  }

  @JSExport
  public static void progressShow() {
    PhoneProgress.show();
  }

  @JSExport
  public static void progressGo(String place) {
    PhoneProgress.go(place);
  }

  @JSExport
  public static int progressAnswers() {
    return PhoneProgress.answers();
  }

  @JSExport
  public static String progressSince(int count) {
    return PhoneProgress.answersSince(count);
  }

  @JSExport
  public static void progressTakeAnswers(String lines) {
    PhoneProgress.takeAnswers(lines);
  }

  @JSExport
  public static String progressDays() {
    return PhoneProgress.days();
  }

  @JSExport
  public static void progressSays(boolean busy, String words, boolean done) {
    PhoneProgress.says(busy, words, done);
  }

  @JSExport
  public static String progressPlaces() {
    return PhoneProgress.places();
  }

  @JSExport
  public static void progressClose() {
    PhoneProgress.close();
  }

  // Grill Me

  @JSExport
  public static boolean grillStart(String mistakes) {
    return PhoneGrill.start(mistakes);
  }

  @JSExport
  public static void grillPaint(
      CanvasRenderingContext2D context, double left, double top, double square) {
    PhoneGrill.paint(context, left, top, square);
  }

  @JSExport
  public static void grillOpen(PhoneBoard.Page page, int size) {
    PhoneGrill.open(page, size);
  }

  @JSExport
  public static void grillPace(int least, int low, int high) {
    PhoneGrill.pace(least, low, high);
  }

  @JSExport
  public static void grillDo(String what) {
    PhoneGrill.act(what);
  }

  @JSExport
  public static void grillHints(boolean shown) {
    PhoneGrill.hints(shown);
  }

  @JSExport
  public static boolean grillTap(int point) {
    return PhoneGrill.tap(point);
  }

  @JSExport
  public static String grillState() {
    return PhoneGrill.state();
  }

  // The AI Coach's game

  @JSExport
  public static String coachChoices() {
    return PhoneCoach.choices();
  }

  @JSExport
  public static void coachBegin(PhoneCoach.Page page, JsNode node, String options, String kept) {
    PhoneCoach.begin(page, node, options, kept);
  }

  @JSExport
  public static void coachEnd() {
    PhoneCoach.end();
  }

  @JSExport
  public static void coachTurn(JsNode node) {
    PhoneCoach.turn(node);
  }

  @JSExport
  public static void coachRules(double komi) {
    PhoneCoach.rules(komi);
  }

  @JSExport
  public static void coachPlayed(JsNode node) {
    PhoneCoach.played(node);
  }

  @JSExport
  public static void coachReply(JsNode node, PhoneDesk.Answer answer) {
    PhoneCoach.reply(node, answer);
  }

  @JSExport
  public static void coachJudged(PhoneDesk.Answer answer) {
    PhoneCoach.judged(answer);
  }

  @JSExport
  public static void coachHold() {
    PhoneCoach.hold();
  }

  @JSExport
  public static void coachGoOn() {
    PhoneCoach.goOn();
  }

  @JSExport
  public static void coachTakenBack(JsNode node) {
    PhoneCoach.takenBack(node);
  }

  @JSExport
  public static void coachHint() {
    PhoneCoach.hint();
  }

  @JSExport
  public static void coachCloseHint() {
    PhoneCoach.closeHint();
  }

  @JSExport
  public static void coachShowBest() {
    PhoneCoach.showBest();
  }

  @JSExport
  public static void coachCount(JsNode node) {
    PhoneCoach.count(node);
  }

  @JSExport
  public static void coachOver(int winner, double margin) {
    PhoneCoach.over(winner, margin);
  }

  @JSExport
  public static void coachLeave() {
    PhoneCoach.leave();
  }

  @JSExport
  public static String coachKeep() {
    return PhoneCoach.keep();
  }

  @JSExport
  public static String coachState() {
    return PhoneCoach.state();
  }

  @JSExport
  public static void coachPaint(
      CanvasRenderingContext2D context, double left, double top, double square) {
    PhoneCoach.paint(context, left, top, square);
  }

  public static void main(String[] args) {}
}
