package featurecat.lizzie.gui;

import featurecat.lizzie.training.GrillGrade;
import featurecat.lizzie.training.GrillSession;
import featurecat.lizzie.training.GrillVerdict;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Function;

/**
 * Clawd's one-liners on Grill Me's pop-ups: hype for the engine's move, warm words for a good one,
 * a nudge for a closer one and a roast (or, with roasts off, a kind word) for a miss. A line is
 * picked at random from its kind, never the one just shown. Pure, so tests need no panel.
 */
final class GrillQuips {
  enum Kind {
    /** The engine's move at the first try. */
    PERFECT("GrillMe.quips.perfect", Tone.RIGHT),
    /** A first-try solve that makes a streak of three or more. */
    STREAK("GrillMe.quips.streak", Tone.RIGHT),
    /** A great or good move, or the engine's move after a retry. */
    GOOD("GrillMe.quips.good", Tone.RIGHT),
    /** Better than the game, still a mistake. */
    CLOSER("GrillMe.quips.closer", Tone.CLOSE),
    MISS("GrillMe.quips.miss", Tone.WRONG),
    MISS_KIND("GrillMe.quips.missKind", Tone.WRONG),
    /** The game's own blunder again. */
    SAME("GrillMe.quips.same", Tone.WRONG),
    SAME_KIND("GrillMe.quips.sameKind", Tone.WRONG),
    /** The answer was shown before any try. */
    REVEALED("GrillMe.quips.revealed", Tone.CLOSE),
    /** The engine hit back in a fight: answer again. */
    FIGHT("GrillMe.quips.fight", Tone.CLOSE),
    /** A fight played out to its end, every move found. */
    FIGHT_WON("GrillMe.quips.fightWon", Tone.RIGHT);

    final String key;
    final Tone tone;

    Kind(String key, Tone tone) {
      this.key = key;
      this.tone = tone;
    }
  }

  /** Which icon and colour family the pop-up uses. */
  enum Tone {
    RIGHT,
    CLOSE,
    WRONG
  }

  /** A streak this long or longer earns a streak line. */
  static final int STREAK_LINE = 3;

  /** The lines of each kind in one text, separated by this. */
  static final String SEPARATOR = "|";

  private final Function<Kind, String> source;
  private final Random random;
  private final Map<Kind, String> last = new EnumMap<>(Kind.class);

  /**
   * @param source the text of a kind's lines, separated by {@link #SEPARATOR}
   */
  GrillQuips(Function<Kind, String> source, Random random) {
    this.source = source;
    this.random = random;
  }

  /** The lines of the panel's language. */
  static GrillQuips live() {
    return new GrillQuips(kind -> GrillMePanel.text(kind.key, FALLBACK.get(kind)), new Random());
  }

  /** What kind of line an award earns; null when it earns none. */
  static Kind kind(GrillSession.Award award, boolean roast) {
    if (award == null || award.grade() == null) {
      return null;
    }
    GrillGrade grade = award.grade();
    if (grade.gameMove()) {
      return roast ? Kind.SAME : Kind.SAME_KIND;
    }
    GrillVerdict verdict = grade.verdict();
    if (verdict == GrillVerdict.MISS) {
      return roast ? Kind.MISS : Kind.MISS_KIND;
    }
    if (verdict == GrillVerdict.BETTER) {
      return Kind.CLOSER;
    }
    if (award.firstTry() && award.streak() >= STREAK_LINE) {
      return Kind.STREAK;
    }
    // "That's the AI's move!" is for that move only: one as good as it can be perfect too.
    return verdict == GrillVerdict.PERFECT && grade.playedBest() && award.firstTry()
        ? Kind.PERFECT
        : Kind.GOOD;
  }

  /** A line of {@code kind}, not the one shown last for it when there is a choice. */
  String pick(Kind kind) {
    List<String> lines = lines(kind);
    if (lines.isEmpty()) {
      return "";
    }
    String previous = last.get(kind);
    List<String> choices = new ArrayList<>(lines);
    if (choices.size() > 1) {
      choices.remove(previous);
    }
    String line = choices.get(random.nextInt(choices.size()));
    last.put(kind, line);
    return line;
  }

  List<String> lines(Kind kind) {
    String text = source.apply(kind);
    if (text == null || text.isBlank()) {
      text = FALLBACK.get(kind);
    }
    List<String> lines = new ArrayList<>();
    for (String line : text.split("\\" + SEPARATOR)) {
      String trimmed = line.trim();
      if (!trimmed.isEmpty() && !lines.contains(trimmed)) {
        lines.add(trimmed);
      }
    }
    return lines;
  }

  /** The English lines, for a missing bundle entry. */
  static final Map<Kind, String> FALLBACK = new EnumMap<>(Kind.class);

  static {
    FALLBACK.put(
        Kind.PERFECT,
        "That’s the AI’s move!|Did you peek at KataGo?|Pro move. Who taught you?"
            + "|Exactly what the AI wanted.|KataGo nods in respect.|Clean. Calm. Perfect.");
    FALLBACK.put(Kind.STREAK, "You’re on fire!|Unstoppable!|Keep the streak alive!");
    FALLBACK.put(
        Kind.GOOD,
        "Nice, that works.|Solid move.|The AI approves.|Way better than the game!|Good eye.");
    FALLBACK.put(
        Kind.CLOSER,
        "Warmer… not hot yet.|Better than the game. Barely.|Close. Look once more."
            + "|Half right is half wrong.");
    FALLBACK.put(
        Kind.MISS,
        "Bold. Wrong, but bold.|KataGo just sighed.|Did your cat play that?"
            + "|Is that a new joseki?|Even the stones look confused.|Ouch. That hurts to watch.");
    FALLBACK.put(
        Kind.MISS_KIND,
        "Not quite. Look again!|Almost. Try once more.|Tricky one. You can do it."
            + "|Breathe, then read it out.");
    FALLBACK.put(
        Kind.SAME,
        "Same blunder, new day.|History repeats itself.|You really love that move, huh?"
            + "|Déjà vu!");
    FALLBACK.put(
        Kind.SAME_KIND,
        "That was the game move. Try another!|Same as the game. Look around!"
            + "|Old habit! Try something new.");
    FALLBACK.put(
        Kind.FIGHT, "Your move again!|They hit back. Answer it!|Keep fighting!|Not over yet!");
    FALLBACK.put(
        Kind.FIGHT_WON,
        "Fight won!|You played it all the way out.|Every reply answered.|That fight is yours.");
    FALLBACK.put(
        Kind.REVEALED, "Peeking? I won’t tell.|Now you know. Next time!|Study it, then try again.");
  }
}
