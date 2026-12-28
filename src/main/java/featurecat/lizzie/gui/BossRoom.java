package featurecat.lizzie.gui;

import featurecat.lizzie.boss.BoardFight;
import featurecat.lizzie.boss.Boss;
import featurecat.lizzie.boss.BossBook;
import featurecat.lizzie.boss.Climb;
import featurecat.lizzie.boss.Event;
import featurecat.lizzie.boss.Fight;
import featurecat.lizzie.boss.Turn;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JLayeredPane;

/**
 * All of the boss fights in one place: the mountain, the stage of a fight, and the films over both.
 * The window of the PC and the page of the phone hold nothing but this.
 */
final class BossRoom extends JLayeredPane implements BossStage.Host {
  private final PracticeDesk desk;
  private final BossBook book;
  private final BossArena arena;
  private final BossSound sound;
  private final BossArt art = new BossArt();
  private final BossStage stage;
  private final BossScreen screen;
  private final BossMap map;
  private final BossPoster poster;
  private Boss chosen;

  /** Whether the player chose that guard, or it is only the next one on the path. */
  private boolean picked;

  private Climb climb;
  private long since;

  /** Whether the player has heard the mountain since they came. */
  private boolean arrived;

  private Runnable changed = () -> {};

  BossRoom(PracticeDesk desk, BossBook book, BossArena arena, BossSound sound) {
    this.desk = desk;
    this.book = book;
    this.arena = arena;
    this.sound = sound;
    stage = new BossStage(this);
    screen = new BossScreen(stage.screen(), sound);
    poster = new BossPoster(desk, art, () -> fight(chosen), this::pick);
    map =
        new BossMap(
            art,
            this::pick);
    add(map, Integer.valueOf(0));
    add(poster, Integer.valueOf(1));
    add(stage, Integer.valueOf(2));
    add(screen, Integer.valueOf(3));
    stage.setVisible(false);
    arena.onNews(this::news);
  }

  private void pick(Boss boss) {
    picked = true;
    choose(boss);
  }

  /** A start was found while the player looks at the mountain. */
  private void news() {
    if (map.isVisible() && climb != null) choose(picked ? chosen : next());
  }

  /** What to do when another part of the room is on show. */
  void onChange(Runnable changed) {
    this.changed = changed;
  }

  boolean isFighting() {
    return stage.isVisible();
  }

  BossMap map() {
    return map;
  }

  BossPoster poster() {
    return poster;
  }

  BossStage stage() {
    return stage;
  }

  BossScreen screen() {
    return screen;
  }

  /** Comes back to the mountain; a fight that is not over waits. */
  void mountain() {
    if (stage.isVisible()) {
      Fight fight = stage.fight();
      if (fight.state() != Fight.State.WON && fight.state() != Fight.State.LOST) arena.keep(fight);
      stage.clear();
    }
    climb = Climb.of(desk.answers().of(Fight.KIND), desk.settings().rank().index());
    arena.open(climb.level());
    if (chosen == null || climb.isBeaten(chosen)) {
      picked = false;
      chosen = next();
    }
    stage.setVisible(false);
    map.setVisible(true);
    poster.setVisible(true);
    choose(chosen);
    boolean story = !book.see("story");
    if (!arrived && !story) sound.play("mountain");
    arrived = true;
    changed.run();
    if (story) screen.play(BossTales.prologue(), () -> {});
  }

  /** Who is next: a fight that waits, or the first one on the path who was not beaten. */
  private Boss next() {
    for (Boss boss : Boss.PATH) if (!climb.isBeaten(boss) && arena.isWaiting(boss)) return boss;
    for (Boss boss : Boss.PATH) {
      if (!climb.isBeaten(boss) && arena.start(boss) != null) return boss;
    }
    return climb.isOpen(Boss.IMMORTAL) ? Boss.IMMORTAL : Boss.DRAGON;
  }

  private void choose(Boss boss) {
    chosen = boss;
    map.show(climb, boss);
    BossArena.Start start = climb.isOpen(boss) ? arena.start(boss) : null;
    poster.show(boss, climb, start, arena.isWaiting(boss));
  }

  /** Begins the fight with a boss, or goes on with the one that was left. */
  void fight(Boss boss) {
    if (climb == null) mountain();
    picked = true;
    chosen = boss;
    boolean goesOn = arena.isWaiting(boss);
    Fight fight = arena.fight(boss);
    if (fight == null) return;
    BossFilm film = goesOn ? null : BossTales.entrance(fight, !book.see("met-" + boss.id()));
    hear(boss.id(), film);
    enter(fight, film);
  }

  /** Plays the phrase of a moment, unless its film has one. */
  private void hear(String phrase, BossFilm film) {
    if (film == null || film.cues().stream().allMatch(cue -> BossSound.isStone(cue.sound()))) {
      sound.play(phrase);
    }
  }

  private void enter(Fight fight, BossFilm film) {
    stage.set(fight, BossTales.figure(fight.boss()));
    map.setVisible(false);
    poster.setVisible(false);
    stage.setVisible(true);
    changed.run();
    if (film == null) begin();
    else screen.play(film, this::begin);
  }

  private void begin() {
    since = System.currentTimeMillis();
    stage.begin();
  }

  @Override
  public PracticeDesk desk() {
    return desk;
  }

  @Override
  public BossArt art() {
    return art;
  }

  @Override
  public BossSound sound() {
    return sound;
  }

  @Override
  public void changed(Fight fight) {
    arena.keep(fight);
  }

  @Override
  public void over(Fight fight, Event.End end) {
    desk.answers().add(fight.result(Instant.now(), "", System.currentTimeMillis() - since));
    arena.over(fight);
    boolean traded = end.why() == Event.Why.TRADED;
    BossFilm film = BossTales.end(fight, end.won() && !traded);
    hear(end.won() ? "won" : "lost", film);
    stage.card().result(BossWords.result(fight.boss(), end), "", List.of());
    Runnable then = () -> result(fight, end);
    if (film != null) {
      screen.play(film, then);
      return;
    }
    if (!end.won()) stage.closer();
    then.run();
  }

  /** What came of it, and what to do now. */
  private void result(Fight fight, Event.End end) {
    List<BossCard.Choice> choices = new ArrayList<>();
    Boss boss = fight.boss();
    Turn turn = fight instanceof BoardFight board ? board.turningPoint() : null;
    String line = "";
    if (!end.won() && turn != null) {
      line = BossWords.turn(boss, turn);
      choices.add(new BossCard.Choice(StudyTexts.get("Boss.fromHere"), () -> replay(turn)));
      stage.turningPoint(turn);
    }
    if (end.won() && stage.gains()) line = StudyTexts.get("Boss.gains");
    climb = Climb.of(desk.answers().of(Fight.KIND), desk.settings().rank().index());
    arena.open(climb.level());
    if (end.won()) {
      Boss next = next();
      choices.add(
          new BossCard.Choice(
              StudyTexts.get("Boss.next", BossWords.name(next)), () -> fight(next)));
    } else {
      choices.add(new BossCard.Choice(StudyTexts.get("Boss.other"), () -> fight(boss)));
    }
    choices.add(new BossCard.Choice(StudyTexts.get("Boss.mountain"), this::mountain));
    stage.card().result(BossWords.result(boss, end), line, choices);
    if (end.won()) stage.card().earn(fight.earned(), () -> sound().play("stone"));
  }

  /** The same fight again, from before the move that lost it. */
  private void replay(Turn turn) {
    if (!(stage.fight() instanceof BoardFight board)) return;
    Fight again = arena.board(board.challenge(), board.before(turn));
    enter(again, null);
  }

  @Override
  public void leave() {
    mountain();
  }

  /** The room is closed or hidden: nothing moves and nothing is asked any more. */
  void rest() {
    screen.skip();
    if (stage.isVisible()) mountain();
    arrived = false;
    arena.close();
  }

  /** Escape: ends a film, else leaves the fight; false when there is nothing to leave. */
  boolean escape() {
    if (screen.isPlaying()) {
      screen.skip();
      return true;
    }
    if (!stage.isVisible()) return false;
    leave();
    return true;
  }

  @Override
  public void doLayout() {
    int width = getWidth();
    int height = getHeight();
    screen.setBounds(0, 0, width, height);
    stage.setBounds(0, 0, width, height);
    // A film over the mountain asks the stage for its measures, though it is not on show.
    stage.doLayout();
    boolean slim = width < 720;
    map.slim(slim);
    poster.slim(slim);
    if (slim) {
      int card = Math.max(136, Math.min(190, height / 4));
      map.setBounds(0, 0, width, height - card);
      poster.setBounds(0, height - card, width, card);
    } else {
      map.setBounds(0, 0, width, height);
      int card = Math.max(340, Math.min(440, width * 34 / 100));
      int high = Math.min(height - 48, card + 250);
      poster.setBounds(width - card - 24, (height - high) / 2, card, high);
      map.free(width - card - 48);
    }
  }
}
