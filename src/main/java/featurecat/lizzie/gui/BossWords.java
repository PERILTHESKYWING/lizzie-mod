package featurecat.lizzie.gui;

import featurecat.lizzie.boss.BoardFight;
import featurecat.lizzie.boss.Boss;
import featurecat.lizzie.boss.Challenge;
import featurecat.lizzie.boss.Earned;
import featurecat.lizzie.boss.Event;
import featurecat.lizzie.boss.Fight;
import featurecat.lizzie.boss.Grade;
import featurecat.lizzie.boss.ImmortalStones;
import featurecat.lizzie.boss.Turn;
import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.GoPosition;
import java.awt.Color;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.Locale;

/** What is said about a fight: only what is true on the board, in as few words as it takes. */
final class BossWords {
  private BossWords() {}

  static String name(Boss boss) {
    return StudyTexts.get("Boss." + boss.id());
  }

  /** The number beside the boss, such as "4.5" or "64%"; {@link #about} says what it counts. */
  static String measure(Boss boss, double measure) {
    if (Double.isNaN(measure)) return "";
    if (boss == Boss.FOX) return String.valueOf(Math.round(measure));
    if (boss.isLife()) return Math.round(100 * (boss == Boss.DRAGON ? 1 - measure : measure)) + "%";
    String points = number(Math.abs(measure));
    return points.equals("0") ? StudyTexts.get("Boss.even") : points;
  }

  /**
   * What the number counts; "" where it says all there is to say.
   *
   * @param idle whether it says what happens if the player looks away
   */
  static String about(Boss boss, double measure, boolean idle) {
    if (boss == Boss.FOX) return StudyTexts.get("Boss.fox.tails");
    if (boss.isLife()) {
      if (idle) return StudyTexts.get("Boss.life.idle");
      return StudyTexts.get(boss == Boss.DRAGON ? "Boss.life.its" : "Boss.life.yours");
    }
    String points = number(Math.abs(measure));
    if (points.equals("0")) return "";
    return StudyTexts.get(
        (points.equals("1") ? "Boss.point." : "Boss.points.") + (measure > 0 ? "ahead" : "behind"));
  }

  /** Who it is: the Rival has a name of their own. */
  static String name(Fight fight) {
    if (fight.boss() != Boss.RIVAL || !(fight instanceof BoardFight board)) {
      return name(fight.boss());
    }
    String opponent = opponent(board.challenge());
    return opponent.isBlank() ? name(fight.boss()) : opponent;
  }

  /** The day of the game a fight comes from, as the record has it, or "". */
  static String day(Fight fight) {
    return fight instanceof BoardFight board ? board.challenge().game().info().date() : "";
  }

  private static String opponent(Challenge start) {
    GameMetadata info = start.game().info();
    return start.black() ? info.whitePlayer() : info.blackPlayer();
  }

  /** How they fight, in a sentence or two; {@code start} is null while nobody knows it. */
  static String about(Boss boss, Challenge start) {
    if (start == null) return StudyTexts.get("Boss." + boss.id() + ".about");
    GameMetadata info = start.game().info();
    String opponent = opponent(start);
    if (boss == Boss.RIVAL && !opponent.isBlank() && !info.date().isBlank()) {
      if (start.own()) return StudyTexts.get("Boss.rival.beat", opponent, info.date());
      String loser = start.black() ? info.blackPlayer() : info.whitePlayer();
      return StudyTexts.get("Boss.rival.famous", loser, opponent, info.date().substring(0, 4));
    }
    if (boss == Boss.IMMORTAL && !ImmortalStones.isKataGo(start.level())) {
      return StudyTexts.get("Boss.immortal.near");
    }
    return StudyTexts.get("Boss." + boss.id() + ".about");
  }

  /** Points as players say them: whole ones, and halves below ten. */
  static String number(double points) {
    double half = Math.round(points * 2) / 2.0;
    if (half >= 10 || half == Math.rint(half)) return String.valueOf(Math.round(points));
    return String.valueOf(half);
  }

  /** Something said about a move, in the colour of good or of bad news. */
  record Said(String words, Color tone) {
    private static final Said NOTHING = new Said("", XianjingStyle.PAPER);

    private static Said good(String key, String... values) {
      return new Said(StudyTexts.get(key, (Object[]) values), XianjingStyle.CELADON);
    }

    private static Said bad(String key, String... values) {
      return new Said(StudyTexts.get(key, (Object[]) values), XianjingStyle.SEAL);
    }
  }

  /**
   * How the group of a fight stands after the player's move.
   *
   * @param hold how many more moves it has to stay as it is, or 0 when it does not count yet
   * @param before whether it counted before the move and does no longer
   * @param ko whether only a ko keeps it from counting
   * @param best what the best move would have made of it, in the measure of the fight
   */
  record Stand(int hold, boolean before, boolean ko, double best) {
    static Stand of(BoardFight fight) {
      boolean counts = fight.held() > 0;
      return new Stand(
          fight.toHold(),
          !counts && fight.heldBefore() > 0,
          !counts && fight.isKo() && fight.isGoal(),
          fight.best());
    }
  }

  /** What the player's last move did; no words when it is not worth any. */
  static Said blow(Boss boss, Event.Blow what, Stand stand) {
    Turn turn = what.turn();
    double change = what.to() - what.from();
    if (turn.grade().compareTo(Grade.MISTAKE) >= 0) {
      // Whatever the boss had given away before: this move was not the way to take it.
      return boss.isLife()
          ? Said.bad("Boss.life.best", measure(boss, stand.best()).replace("%", ""))
          : Said.bad("Boss.turn", number(turn.lost()));
    }
    String id = "Boss." + boss.id();
    String left =
        boss.isLife() && stand.hold() > 0
            ? StudyTexts.get(id + ".hold", String.valueOf(stand.hold()))
            : "";
    if (turn.grade() == Grade.ONLY) {
      return new Said((StudyTexts.get("Boss.only") + " " + left).trim(), XianjingStyle.BRASS);
    }
    if (!left.isEmpty()) return new Said(left, XianjingStyle.CELADON);
    if (boss.isLife() && stand.ko()) {
      return new Said(StudyTexts.get("Boss.ko"), XianjingStyle.PAPER);
    }
    if (boss.isLife() && stand.before()) return Said.bad(id + ".unsafe");
    int taken = taken(turn);
    if (taken > 0) return Said.good("Boss.taken", String.valueOf(taken));
    if (boss.isLife()) {
      if (Math.abs(change) < 0.08) return Said.NOTHING;
      String percent = String.valueOf(Math.round(100 * Math.abs(change)));
      String key = (boss == Boss.DRAGON) == (change > 0) ? "Boss.life.less" : "Boss.life.more";
      return change > 0 ? Said.good(key, percent) : Said.bad(key, percent);
    }
    if (change >= 1) return Said.good("Boss.gained", number(change));
    // The bar may fall without a mistake, when KataGo thought better of it.
    return turn.lost() < 1 ? Said.NOTHING : Said.bad("Boss.gave", number(turn.lost()));
  }

  /** What is said of the move that cost the most. */
  static String turn(Boss boss, Turn turn) {
    if (boss.isLife()) return StudyTexts.get("Boss.turn.life");
    return StudyTexts.get("Boss.turn", number(turn.lost()));
  }

  /** What is said when a third, or two thirds, of the way are behind the player. */
  static String stage(int stage) {
    return StudyTexts.get("Boss.stage" + stage);
  }

  /** What came of a fight, in a few words. */
  static String result(Boss boss, Event.End end) {
    if (end.why() == Event.Why.GAVE_UP) return StudyTexts.get("Boss.gaveUp");
    if (end.why() == Event.Why.TRADED) return StudyTexts.get("Boss." + boss.id() + ".traded");
    return StudyTexts.get("Boss." + boss.id() + (end.won() ? ".won" : ".lost"));
  }

  /** What one of the stones of a won fight is for. */
  static String earned(Earned.Feat feat) {
    return StudyTexts.get("Boss.earned." + feat.name().toLowerCase(Locale.ROOT));
  }

  /** The stones a move captured. */
  private static int taken(Turn turn) {
    if (turn.point() < 0) return 0;
    GoPosition before = turn.before();
    GoPosition after = before.copy();
    byte own = before.isBlackToMove() ? GoPosition.BLACK : GoPosition.WHITE;
    after.play(turn.point(), own);
    int taken = 0;
    for (int p = 0; p < before.width() * before.height(); p++) {
      if (before.get(p) != GoPosition.EMPTY && after.get(p) == GoPosition.EMPTY) taken++;
    }
    return taken;
  }

  /**
   * The job of the fight in one line.
   *
   * @param stones how many stones the group it is about has now
   * @param lead how far ahead the player is, or 0 while nobody has counted
   */
  static String job(Boss boss, int stones, double lead) {
    String id = "Boss." + boss.id() + ".job";
    return switch (boss) {
      case DRAGON, TIGER -> StudyTexts.get(id, String.valueOf(stones));
      case TORTOISE ->
          Math.abs(lead) < 1
              ? StudyTexts.get("Boss.tortoise.behind")
              : StudyTexts.get(id, number(Math.abs(lead)));
      default -> StudyTexts.get(id);
    };
  }

  /** The solid band of a film: a name, and below it what the fight is about. */
  static void band(
      Graphics2D g, Rectangle band, boolean slim, String name, String job, double now) {
    g.setColor(XianjingStyle.LACQUER);
    g.fillRect(band.x, band.y, band.width, band.height);
    int large = slim ? 34 : 44;
    int small = slim ? 20 : 26;
    line(g, name, true, large, band, 0.34, XianjingStyle.PAPER, StudyMotion.part(now, 1250, 1550));
    line(g, job, false, small, band, 0.72, XianjingStyle.BRASS, StudyMotion.part(now, 1700, 2000));
  }

  private static void line(
      Graphics2D g,
      String text,
      boolean strong,
      int size,
      Rectangle band,
      double down,
      Color colour,
      double in) {
    if (in <= 0) return;
    int fits = size;
    g.setFont(StudyUi.font(text, strong, fits));
    while (fits > 14 && g.getFontMetrics().stringWidth(text) > band.width - 40) {
      g.setFont(StudyUi.font(text, strong, --fits));
    }
    FontMetrics metrics = g.getFontMetrics();
    g.setColor(StudyUi.mix(XianjingStyle.LACQUER, colour, in));
    g.drawString(
        text,
        (float) (band.getCenterX() - metrics.stringWidth(text) / 2.0),
        StudyUi.baseline(metrics, (float) (band.y + band.height * down)));
  }
}
