package featurecat.lizzie.gui;

import featurecat.lizzie.boss.BoardFight;
import featurecat.lizzie.boss.Boss;
import featurecat.lizzie.boss.BossBook;
import featurecat.lizzie.boss.Challenge;
import featurecat.lizzie.boss.Climb;
import featurecat.lizzie.boss.Event;
import featurecat.lizzie.boss.Fight;
import featurecat.lizzie.boss.Turn;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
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
  private Climb climb;
  private long since;
  private Runnable changed = () -> {};

  BossRoom(PracticeDesk desk, BossBook book, BossArena arena, BossSound sound) {
    this.desk = desk;
    this.book = book;
    this.arena = arena;
    this.sound = sound;
    stage = new BossStage(this);
    screen = new BossScreen(new Stand(), sound);
    poster = new BossPoster(desk, () -> fight(chosen));
    map = new BossMap(art, this::choose);
    add(map, Integer.valueOf(0));
    add(poster, Integer.valueOf(1));
    add(stage, Integer.valueOf(2));
    add(screen, Integer.valueOf(3));
    stage.setVisible(false);
  }

  /** What to do when another part of the room is on show. */
  void onChange(Runnable changed) {
    this.changed = changed;
  }

  boolean isFighting() {
    return stage.isVisible();
  }

  BossStage stage() {
    return stage;
  }

  BossScreen screen() {
    return screen;
  }

  /** Comes back to the mountain; a fight that is not over waits. */
  void mountain() {
    if (stage.isVisible()) stage.clear();
    climb = Climb.of(desk.answers().of(Fight.KIND), desk.settings().rank().index());
    if (chosen == null || climb.isBeaten(chosen)) chosen = next();
    stage.setVisible(false);
    map.setVisible(true);
    poster.setVisible(true);
    choose(chosen);
    changed.run();
  }

  /** Who is next: a fight that waits, or the first one on the path who was not beaten. */
  private Boss next() {
    for (Boss boss : Boss.PATH) if (!climb.isBeaten(boss) && arena.isWaiting(boss)) return boss;
    for (Boss boss : Boss.PATH) {
      if (!climb.isBeaten(boss) && arena.start(boss, climb.level()) != null) return boss;
    }
    return climb.isOpen(Boss.IMMORTAL) ? Boss.IMMORTAL : Boss.DRAGON;
  }

  private void choose(Boss boss) {
    chosen = boss;
    map.show(climb, boss);
    Challenge start = climb.isOpen(boss) ? arena.start(boss, climb.level()) : null;
    poster.show(boss, climb, start, arena.isWaiting(boss));
  }

  /** Begins the fight with a boss, or goes on with the one that was left. */
  void fight(Boss boss) {
    if (climb == null) mountain();
    chosen = boss;
    boolean goesOn = arena.isWaiting(boss);
    Fight fight = arena.fight(boss, climb.level());
    if (fight == null) return;
    BossFilm film = goesOn ? null : BossTales.entrance(fight, !book.see("met-" + boss.id()));
    enter(fight, film);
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
    desk.answers()
        .add(fight.result(Instant.now(), "", System.currentTimeMillis() - since));
    arena.over(fight);
    BossFilm film = BossTales.end(fight, end.won());
    Runnable then = () -> result(fight, end);
    if (film == null) then.run();
    else screen.play(film, then);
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
    climb = Climb.of(desk.answers().of(Fight.KIND), desk.settings().rank().index());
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
  }

  /** The same fight again, from before the move that lost it. */
  private void replay(Turn turn) {
    if (!(stage.fight() instanceof BoardFight board)) return;
    Fight again = arena.fight(board.challenge(), board.before(turn));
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
    }
  }

  /** What the films see of the stage. */
  private final class Stand implements BossFilm.Screen {
    @Override
    public BossView view() {
      return stage.view();
    }

    @Override
    public BossArt art() {
      return art;
    }

    @Override
    public StudyBoard.Grid grid() {
      StudyBoard.Grid grid = stage.board.grid();
      Rectangle at = stage.board.getBounds();
      return grid.moved(at.x, at.y);
    }

    @Override
    public void stone(Graphics2D g, boolean black, double x, double y, double size, double alpha) {
      BufferedImage picture = desk.stone(black, (int) Math.max(1, Math.round(size)));
      java.awt.Composite before = g.getComposite();
      if (alpha < 1) {
        g.setComposite(
            java.awt.AlphaComposite.getInstance(
                java.awt.AlphaComposite.SRC_OVER, (float) Math.max(0, Math.min(1, alpha))));
      }
      int left = (int) Math.round(x - size / 2);
      int top = (int) Math.round(y - size / 2);
      if (picture != null) {
        g.drawImage(picture, left, top, null);
      } else {
        g.setColor(black ? StudyStoneButton.BLACK_STONE : StudyStoneButton.WHITE_STONE);
        g.fill(new java.awt.geom.Ellipse2D.Double(x - size / 2, y - size / 2, size, size));
      }
      g.setComposite(before);
    }
  }
}
