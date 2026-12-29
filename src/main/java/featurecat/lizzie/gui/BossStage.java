package featurecat.lizzie.gui;

import featurecat.lizzie.boss.BoardFight;
import featurecat.lizzie.boss.Boss;
import featurecat.lizzie.boss.Event;
import featurecat.lizzie.boss.Fight;
import featurecat.lizzie.boss.Grade;
import featurecat.lizzie.boss.TailFight;
import featurecat.lizzie.boss.Turn;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.study.StudyQuery;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import javax.swing.JPanel;

/**
 * The stage of a fight: the scenery with the boss, the board, and the card. It hears what happens
 * in the {@link Fight}, shows one thing after the other, and lets the boss go on when it is done.
 */
final class BossStage extends JPanel {
  /** What happens around the stage. */
  interface Host {
    PracticeDesk desk();

    BossArt art();

    BossSound sound();

    /** The fight changed, so it can be kept for another day. */
    void changed(Fight fight);

    /** The fight is over and its last move has been shown. */
    void over(Fight fight, Event.End end);

    /** The player leaves; the fight waits for them. */
    void leave();
  }

  /** How long the boss takes to answer, so that a move is seen before the next one comes. */
  private static final int PACE = 420;

  private static final int LOOK = 260;

  /** The rings of the group to be killed, jade as the dragon, and of the one to be saved. */
  private static final Color ITS = new Color(0x58, 0xA8, 0x7E);

  static final Color YOURS = new Color(0xE9, 0xAE, 0x35);

  /** How many moves of the boss's best answer are played out after a fight was lost. */
  private static final int ANSWER = 5;

  final PracticeBoard board;
  private final Host host;
  private final BossCard card;
  private final BossBeats beats = new BossBeats();
  private final BossOffers offers;
  private final StudyMotion bar = new StudyMotion();
  private final StudyMotion blow = new StudyMotion();
  private BossFigure figure;
  private Fight fight;
  private BossView view = BossView.of(1200, 800, false);

  /** Where the bar is seen to stand, on its way to where it is. */
  private double shown;

  private double measure = Double.NaN;
  private double strike;

  /** When the Fox made the offer that is on the board. */
  private long offered;

  private double hit;

  /** The last blow was the player's to regret: the boss's answer comes down harder. */
  private boolean punishing;

  /** The film that plays over the stage or that ended the fight, or null. */
  private BossFilm film;

  private final BossStill still = new BossStill();

  BossStage(Host host) {
    super(null);
    this.host = host;
    board = new PracticeBoard(host.desk());
    card = new BossCard(host.desk(), new Hands());
    offers = new BossOffers(board, card, beats, host.sound());
    add(board);
    add(card);
    board.onClick(this::clicked);
    board.onStone(host.sound()::stone);
    board.addMouseListener(
        new MouseAdapter() {
          @Override
          public void mousePressed(MouseEvent event) {
            card.hush();
          }
        });
  }

  BossView view() {
    return view;
  }

  /**
   * What a film plays on: this stage, with the stones and the boss that the film draws left out.
   */
  BossFilm.Screen screen() {
    return new BossFilm.Screen() {
      @Override
      public BossView view() {
        return view;
      }

      @Override
      public BossArt art() {
        return host.art();
      }

      @Override
      public StudyBoard.Grid grid() {
        return board.grid().moved(board.getX(), board.getY());
      }

      @Override
      public void stone(
          Graphics2D g, boolean black, double x, double y, double size, double alpha) {
        board.paintLoose(g, black, x, y, size, alpha);
      }

      @Override
      public void set(Graphics2D g, int point, boolean black, double alpha, double down) {
        board.paintSet(g, point, black, alpha, down);
      }

      @Override
      public void behind(Graphics2D g) {
        still.paint(g, BossStage.this);
      }

      @Override
      public void playing(BossFilm next) {
        still.drop();
        // After the film that ends a fight the stage stays as the film left it.
        if (next == null && film != null && film.isLast()) return;
        film = next;
        board.hide(next == null ? Set.of() : next.stones());
        BossStage.this.repaint();
      }
    };
  }

  BossCard card() {
    return card;
  }

  Fight fight() {
    return fight;
  }

  /** Puts a fight on the stage. Nothing moves until {@link #begin}. */
  void set(Fight next, BossFigure figure) {
    clear();
    fight = next;
    film = null;
    this.figure = figure;
    doLayout();
    fight.listen(this::happened);
    shown = 0;
    measure = Double.NaN;
    if (fight instanceof TailFight tails) offers.place(tails);
    else place();
    card.meet(fight);
    repaint();
  }

  private void place() {
    board.show(fight.position());
    board.last(fight.last());
    mark();
  }

  /** The colour of the group a fight is about: the boss's own, or yours that it hunts. */
  static Color mark(Boss boss) {
    return boss == Boss.TIGER ? YOURS : ITS;
  }

  /** The group the fight is about can be told from all others at any time. */
  private void mark() {
    if (!(fight instanceof BoardFight b) || b.challenge().target().isEmpty()) return;
    board.ring(b.challenge().group(board.position()), mark(fight.boss()));
  }

  /** The fight begins: from here on a click plays. */
  void begin() {
    fight.start();
    ready();
  }

  private void ready() {
    boolean yours = fight.state() == Fight.State.YOURS;
    board.ghost(yours ? fight.isBlack() : null);
    board.setCursor(Cursor.getPredefinedCursor(yours ? Cursor.HAND_CURSOR : Cursor.DEFAULT_CURSOR));
    card.turn(fight);
  }

  private void clicked(int point) {
    if (fight == null || fight.state() != Fight.State.YOURS || !beats.isEmpty()) return;
    fight.play(point);
  }

  private void happened(Event event) {
    if (event instanceof Event.Played played) {
      board.ghost(null);
      board.overlay().clear();
      put(played.point(), fight.isBlack());
      card.looking();
    } else if (event instanceof Event.Blow hitBy) {
      beats.then(LOOK, () -> show(hitBy));
    } else if (event instanceof Event.Offer) {
      offered = System.currentTimeMillis();
      offers.offer((TailFight) fight);
      ready();
      host.changed(fight);
    } else if (event instanceof Event.Tail tail) {
      // Of an offer that comes back the player has seen what is right.
      if (!((TailFight) fight).isAgain()) note((TailFight) fight);
      offers.tail((TailFight) fight, tail);
      slide(fight.progress());
      host.changed(fight);
    } else if (event instanceof Event.Fooled fooled) {
      strike();
      note((TailFight) fight);
      offers.fooled((TailFight) fight, fooled);
      host.changed(fight);
    } else if (event instanceof Event.Reply reply) {
      put(reply.point(), !fight.isBlack());
      if (punishing) strike();
      punishing = false;
      ready();
      host.changed(fight);
    } else if (event instanceof Event.Twice) {
      card.say(StudyTexts.get("Boss.twice"), XianjingStyle.PAPER);
    } else if (event instanceof Event.Look look) {
      if (Double.isNaN(measure)) measure = measureOf(look);
      card.open(fight, look);
      repaint();
    } else if (event instanceof Event.Stage stage) {
      beats.then(
          60,
          () -> {
            host.sound().play("stage");
            card.stage(fight, stage.stage());
          });
    } else if (event instanceof Event.Back) {
      place();
      measure = ((BoardFight) fight).bar();
      slide(fight.progress());
      ready();
    } else if (event instanceof Event.End end) {
      board.ghost(null);
      beats.then(
          500,
          () -> {
            // A group that lives is no longer hunted.
            if (end.won() && end.why() != Event.Why.TRADED) board.ring(ITS);
            board.overlay().clear();
            host.over(fight, end);
          });
    } else if (event instanceof Event.Failed failed) {
      card.failed(failed.why(), fight::again);
    }
  }

  /** Puts what the player said to an offer into the answer log. */
  private void note(TailFight fox) {
    long took = System.currentTimeMillis() - offered;
    host.desk().answers().add(fox.answered(Instant.now(), "", took));
  }

  private double measureOf(Event.Look look) {
    return fight instanceof BoardFight b ? b.bar() : look.reading().lead();
  }

  private void put(int point, boolean black) {
    board.play(point, black ? GoPosition.BLACK : GoPosition.WHITE, "");
    mark();
  }

  /** What the player's move did: where, how much, and what it does to the boss. */
  private void show(Event.Blow what) {
    Turn turn = what.turn();
    boolean good = turn.grade().compareTo(Grade.FAIR) < 0;
    double from = measure;
    measure = what.to();
    punishing = turn.grade().compareTo(Grade.MISTAKE) >= 0;
    if (turn.grade() == Grade.ONLY && turn.point() >= 0) {
      board.overlay().ring(turn.point(), XianjingStyle.BRASS, 0);
      board.draw();
    }
    card.blow(fight, what, from);
    boolean better = good && what.to() > what.from();
    if (punishing) host.sound().play("bad");
    else if (turn.grade() == Grade.ONLY) host.sound().play("only");
    else if (better) host.sound().play("good");
    if (better) {
      blow.play(
          520,
          t -> {
            hit = t < 1 ? t : 0;
            repaint(view.scene());
          });
    }
    slide(fight.progress());
    host.changed(fight);
    int rest = turn.grade() == Grade.ONLY ? 900 : punishing ? 700 : 0;
    beats.then(PACE + rest, fight::go);
  }

  private void strike() {
    blow.play(
        420,
        t -> {
          strike = t < 1 ? t : 0;
          repaint(view.scene());
        });
  }

  /** A guard who has won comes a step closer and stays. */
  void closer() {
    if (fight instanceof BoardFight) slide(-1);
  }

  private void slide(double to) {
    double from = shown;
    bar.play(
        460,
        t -> {
          shown = from + (to - from) * StudyMotion.settle(t);
          repaint(view.scene());
        });
  }

  /**
   * Goes back to the board before the move that cost the most: the move comes again and what it let
   * the boss do, and then the better one shows.
   */
  void turningPoint(Turn turn) {
    int width = turn.before().width();
    int height = turn.before().height();
    List<Integer> points = new ArrayList<>();
    List<Byte> colours = new ArrayList<>();
    boolean black = turn.before().isBlackToMove();
    points.add(turn.point());
    colours.add(black ? GoPosition.BLACK : GoPosition.WHITE);
    for (String move : turn.answer()) {
      int point = StudyQuery.point(move, width, height);
      if (point < 0 || points.size() > ANSWER) break;
      black = !black;
      points.add(point);
      colours.add(black ? GoPosition.BLACK : GoPosition.WHITE);
    }
    board.show(turn.before());
    board.playOut(
        points,
        colours,
        560,
        () ->
            beats.then(
                1100,
                () -> {
                  board.show(turn.before());
                  int best = StudyQuery.point(turn.best(), width, height);
                  if (turn.point() >= 0) board.overlay().ring(turn.point(), BossOffers.WRONG, 0);
                  if (best >= 0) board.overlay().ring(best, BossOffers.RIGHT, 200);
                  board.draw();
                  if (best >= 0) card.also(StudyTexts.get("Boss.turn.better"));
                }));
  }

  /** The moves that won a fight, each with the points it brought, one after the other. */
  void gains() {
    if (!(fight instanceof BoardFight won)) return;
    StudyBoard drawing = board.overlay().clear();
    int at = 300;
    for (BoardFight.Gain gain : won.gains()) {
      // A stone that was captured since then is not there to point at.
      if (board.position().get(gain.point()) == GoPosition.EMPTY) continue;
      String points = "+" + Math.round(gain.points());
      drawing.tag(gain.point(), points, XianjingStyle.BRASS, XianjingStyle.LACQUER, at);
      at += 420;
    }
    board.draw();
  }

  /** Ends everything that moves; the fight itself can go on another day. */
  void clear() {
    beats.clear();
    bar.finish();
    blow.finish();
    board.stop();
    board.overlay().clear();
    board.ghost(null);
    if (fight != null) {
      fight.close();
      fight.listen(event -> {});
    }
  }

  /** Lets everything that waits happen at once, for tests. */
  void hurry() {
    beats.finish();
    bar.finish();
    blow.finish();
  }

  BossFigure.Mood mood() {
    return new BossFigure.Mood(shown, measure, strike, hit);
  }

  @Override
  public void doLayout() {
    boolean low = figure != null && figure.isLow();
    view = BossView.of(Math.max(1, getWidth()), Math.max(1, getHeight()), low);
    board.setBounds(view.board());
    card.setBounds(view.card());
    card.slim(view.isSlim());
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      StudyUi.smooth(g);
      Rectangle scene = view.scene();
      if (view.isSlim()) {
        g.setColor(XianjingStyle.LACQUER);
        g.fillRect(0, 0, getWidth(), getHeight());
      }
      if (figure == null) return;
      int height = view.isSlim() ? scene.height : getHeight();
      g.clipRect(0, 0, getWidth(), height);
      Rectangle whole = figure.frame(host.art(), view);
      host.art().spread(g, figure.scenery(), whole, getWidth());
      if (film == null || !film.hasFigure()) figure.paint(g, host.art(), view, mood());
      if (!view.isSlim()) paintShadow(g, view.board());
    } finally {
      g.dispose();
    }
  }

  private static void paintShadow(Graphics2D g, Rectangle board) {
    for (int i = 5; i > 0; i--) {
      g.setColor(new Color(20, 34, 26, 14));
      g.fillRoundRect(
          board.x - i, board.y - i + 5, board.width + 2 * i, board.height + 2 * i, 10, 10);
    }
  }

  /** What the buttons of the card do. */
  private final class Hands implements BossCard.Hands {
    @Override
    public void back() {
      if (fight.canGoBack()) {
        beats.clear();
        punishing = false;
        fight.back();
      }
    }

    @Override
    public void pass() {
      if (fight.state() == Fight.State.YOURS && beats.isEmpty()) fight.play(GoPosition.PASS);
    }

    @Override
    public void leave() {
      host.leave();
    }
  }
}
