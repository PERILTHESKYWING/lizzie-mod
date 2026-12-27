package featurecat.lizzie.gui;

import featurecat.lizzie.boss.BoardFight;
import featurecat.lizzie.boss.Boss;
import featurecat.lizzie.boss.BossBook;
import featurecat.lizzie.boss.Challenge;
import featurecat.lizzie.boss.Fight;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import javax.swing.SwingUtilities;
import org.json.JSONObject;
import org.slf4j.LoggerFactory;

/** Who fights the player and where: the fight that was left, or a new start for their rank. */
final class BossArena {
  /** How long KataGo looks at a move of a fight. */
  private static final int VISITS = 100;

  private final PracticeDesk desk;
  private final BossBook book;
  private final List<Challenge> shipped;
  private final Map<Boss, Challenge> chosen = new EnumMap<>(Boss.class);

  BossArena(PracticeDesk desk, BossBook book) {
    this(desk, book, shipped());
  }

  BossArena(PracticeDesk desk, BossBook book, List<Challenge> starts) {
    this.desk = desk;
    this.book = book;
    this.shipped = List.copyOf(starts);
  }

  private static List<Challenge> shipped() {
    List<Challenge> read = new ArrayList<>();
    try (InputStream in = BossArena.class.getResourceAsStream("/boss/challenges.jsonl")) {
      if (in == null) return read;
      BufferedReader lines =
          new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
      for (String line = lines.readLine(); line != null; line = lines.readLine()) {
        if (line.isBlank()) continue;
        Challenge challenge = Challenge.read(new JSONObject(line));
        if (challenge != null) read.add(challenge);
      }
    } catch (IOException e) {
      LoggerFactory.getLogger(BossArena.class).warn("The starts of the fights are missing", e);
    }
    return read;
  }

  /** Whether a fight with this boss was left and waits. */
  boolean isWaiting(Boss boss) {
    return book.waiting(boss) != null;
  }

  /** Where the next fight with a boss starts, or null when there is no start yet. */
  Challenge start(Boss boss, int level) {
    JSONObject left = book.waiting(boss);
    if (left != null && left.has("challenge")) {
      Challenge challenge = Challenge.read(left.getJSONObject("challenge"));
      if (challenge != null) return challenge;
    }
    Challenge ready = chosen.get(boss);
    if (ready == null || book.isUsed(ready.id())) {
      ready = choose(boss, level);
      chosen.put(boss, ready);
    }
    return ready;
  }

  /** The start nearest to the player's rank that was not played yet, or else the oldest one. */
  private Challenge choose(Boss boss, int level) {
    Challenge best = null;
    int cost = Integer.MAX_VALUE;
    for (Challenge each : shipped) {
      if (each.boss() != boss) continue;
      int its = Math.abs(each.level() - level) + (book.isUsed(each.id()) ? 1000 : 0);
      if (its < cost) {
        cost = its;
        best = each;
      }
    }
    return best;
  }

  /** The next fight with a boss, or null when there is no start yet. */
  Fight fight(Boss boss, int level) {
    Challenge start = start(boss, level);
    if (start == null) return null;
    JSONObject left = book.waiting(boss);
    return fight(start, left);
  }

  /**
   * @param left the moves that were played already, or null
   */
  Fight fight(Challenge start, JSONObject left) {
    BoardFight fight =
        new BoardFight(
            start, desk.engine(), SwingUtilities::invokeLater, Math::random, VISITS);
    if (left != null) fight.resume(left);
    return fight;
  }

  void keep(Fight fight) {
    if (fight instanceof BoardFight board) book.keep(fight.boss(), board.json());
  }

  void over(Fight fight) {
    if (fight instanceof BoardFight board) {
      book.over(fight.boss(), board.challenge().id());
      chosen.remove(fight.boss());
    }
  }
}
