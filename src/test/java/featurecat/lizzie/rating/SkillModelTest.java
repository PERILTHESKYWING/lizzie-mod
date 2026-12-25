package featurecat.lizzie.rating;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

class SkillModelTest {
  private static final double NONE = Double.NaN;

  /** A small club: players of known level, grades with the noise the model expects. */
  private static List<SkillModel.Game> club(double[] levels, int games, double shared, long seed) {
    Random random = new Random(seed);
    List<SkillModel.Game> list = new ArrayList<>();
    for (int i = 0; i < games; i++) {
      int b = random.nextInt(levels.length);
      int w = (b + 1 + random.nextInt(levels.length - 1)) % levels.length;
      double wild = random.nextGaussian() * Math.sqrt(shared);
      double own = Math.sqrt(1 - shared);
      double gb = SkillModel.reading(levels[b]) + 2.1 * (wild + own * random.nextGaussian());
      double gw = SkillModel.reading(levels[w]) + 2.1 * (wild + own * random.nextGaussian());
      double win = 1 / (1 + Math.exp(-0.75 * (levels[b] - levels[w])));
      int outcome = random.nextDouble() < win ? 1 : -1;
      list.add(
          new SkillModel.Game(
              i, 20000 + i / 4, "p" + b, "p" + w, gb, gw, 85, 85, NONE, NONE, outcome));
    }
    return list;
  }

  @Test
  void beatsTheAverageOfTheGrades() {
    double[] levels = {1, 2, 3, 4, 5, 6, 7};
    double model = 0;
    double plain = 0;
    int counted = 0;
    for (long seed = 0; seed < 40; seed++) {
      List<SkillModel.Game> games = club(levels, 28, 0.42, seed);
      Map<String, SkillTrack> tracks = SkillModel.fit(games);
      for (int p = 0; p < levels.length; p++) {
        String id = "p" + p;
        double sum = 0;
        int n = 0;
        for (SkillModel.Game g : games) {
          if (g.black().equals(id)) sum += g.blackLevel();
          else if (g.white().equals(id)) sum += g.whiteLevel();
          else continue;
          n++;
        }
        if (n < 3) continue;
        model += Math.pow(tracks.get(id).level() - levels[p], 2);
        plain += Math.pow(SkillModel.levelOf(sum / n) - levels[p], 2);
        counted++;
      }
    }
    double modelError = Math.sqrt(model / counted);
    double plainError = Math.sqrt(plain / counted);
    assertTrue(modelError < 0.85 * plainError, modelError + " against " + plainError);
  }

  @Test
  void gradesBeyondBothEndsStillGiveALevel() {
    for (double grade : new double[] {-9, 15}) {
      List<SkillModel.Game> games = new ArrayList<>();
      for (int i = 0; i < 12; i++) {
        double off = i % 3 - 1;
        games.add(
            new SkillModel.Game(
                i, 20000 + i, "a", "b" + i % 2, grade + off, grade, 85, 85, NONE, NONE, 1));
      }
      SkillTrack track = SkillModel.fit(games).get("a");
      for (SkillTrack.Point p : track.points()) {
        assertTrue(Double.isFinite(p.level() + p.sd() + p.hindsight() + p.shown()), p.toString());
      }
    }
  }

  @Test
  void saysHowUnsureItIs() {
    double[] levels = {2, 3, 4, 5, 6};
    int within = 0;
    int all = 0;
    for (long seed = 0; seed < 60; seed++) {
      Map<String, SkillTrack> tracks = SkillModel.fit(club(levels, 40, 0.42, 1000 + seed));
      for (int p = 0; p < levels.length; p++) {
        SkillTrack t = tracks.get("p" + p);
        if (Math.abs(t.level() - levels[p]) <= t.sd()) within++;
        all++;
      }
    }
    // one standard deviation holds two times in three
    double share = within / (double) all;
    assertTrue(share > 0.58 && share < 0.86, "within one sd: " + share);
  }

  @Test
  void aWildGameIsNotHeldAgainstEitherPlayer() {
    // the opponents are known from games of their own, as in any library
    List<SkillModel.Game> games = new ArrayList<>();
    for (int i = 0; i < 200; i++) {
      games.add(
          new SkillModel.Game(i, 100 + i / 10, "b" + i % 5, "", 5, NONE, 85, 85, NONE, NONE, 0));
    }
    for (int i = 0; i < 20; i++) {
      games.add(
          new SkillModel.Game(300 + i, 100 + i, "a", "b" + i % 5, 5, 5, 85, 85, NONE, NONE, 0));
    }
    List<SkillModel.Game> wild = new ArrayList<>(games);
    wild.add(new SkillModel.Game(900, 120, "a", "b0", 1, 1, 85, 85, NONE, NONE, 0));
    List<SkillModel.Game> own = new ArrayList<>(games);
    own.add(new SkillModel.Game(900, 120, "a", "b0", 1, 5, 85, 85, NONE, NONE, 0));
    double before = SkillModel.fit(games).get("a").level();
    double dropWild = before - SkillModel.fit(wild).get("a").level();
    double dropOwn = before - SkillModel.fit(own).get("a").level();
    assertTrue(dropOwn > 0);
    assertTrue(dropWild < 0.9 * dropOwn, dropWild + " against " + dropOwn);
  }

  @Test
  void followsAPlayerWhoGetsStronger() {
    Random random = new Random(4);
    List<SkillModel.Game> games = new ArrayList<>();
    for (int i = 0; i < 120; i++) {
      double level = SkillModel.reading(i < 60 ? 2 : 5);
      long day = 1000 + 5L * i;
      games.add(
          new SkillModel.Game(
              i, day, "me", "", level + 2 * random.nextGaussian(), NONE, 85, 85, NONE, NONE, 0));
    }
    SkillTrack t = SkillModel.fit(games).get("me");
    assertEquals(2, t.levelOn(1000 + 5 * 59), 1.1);
    assertEquals(5, t.level(), 1.1);
    assertTrue(Double.isNaN(t.levelOn(999)));
    // each point starts where the one before it ended
    for (int i = 1; i < t.points().size(); i++) {
      assertEquals(t.points().get(i - 1).level(), t.points().get(i).before(), 1e-9);
    }
  }

  @Test
  void beatingAStrongPlayerCounts() {
    List<SkillModel.Game> games = new ArrayList<>();
    for (int i = 0; i < 30; i++) {
      games.add(new SkillModel.Game(i, i, "strong", "x", 7, 7, 85, 85, NONE, NONE, 0));
    }
    List<SkillModel.Game> won = new ArrayList<>(games);
    won.add(new SkillModel.Game(30, 31, "me", "strong", 4, 7, 85, 85, NONE, NONE, 1));
    List<SkillModel.Game> lost = new ArrayList<>(games);
    lost.add(new SkillModel.Game(30, 31, "me", "strong", 4, 7, 85, 85, NONE, NONE, -1));
    assertTrue(
        SkillModel.fit(won).get("me").level() > SkillModel.fit(lost).get("me").level() + 0.2);
  }

  @Test
  void startsFromTheRankInTheRecord() {
    SkillModel.Game g = new SkillModel.Game(1, 5, "me", "", 8, NONE, 85, 0, 3, NONE, 0);
    double level = SkillModel.fit(List.of(g)).get("me").level();
    assertTrue(level > 3 && level < 6, "level " + level);
  }

  @Test
  void aKyuPlayerStaysAKyuPlayer() {
    // the grading model knows dan players only: it reads a 5 kyu as about 1 dan
    Random random = new Random(7);
    List<SkillModel.Game> games = new ArrayList<>();
    for (int i = 0; i < 40; i++) {
      double mine = SkillModel.reading(-4) + 1.5 * random.nextGaussian();
      double other = SkillModel.reading(-4) + 1.5 * random.nextGaussian();
      games.add(
          new SkillModel.Game(
              i, 100 + i, "me", "x" + i % 9, mine, other, 85, 85, -4, -4, i % 2 == 0 ? 1 : -1));
    }
    SkillTrack t = SkillModel.fit(games).get("me");
    assertEquals(-4, t.level(), 1.2);
    // and yet every game says how it went against their usual play
    double sum = 0;
    for (SkillTrack.Point p : t.points()) sum += p.shown() - p.hindsight();
    assertEquals(0, sum / t.points().size(), 0.6);
  }

  @Test
  void aSmallEngineReadsEverybodyHigher() {
    List<SkillModel.Game> usual = new ArrayList<>();
    List<SkillModel.Game> high = new ArrayList<>();
    for (int i = 0; i < 60; i++) {
      int rank = i % 6 + 2;
      double g = SkillModel.reading(rank);
      String a = "a" + i;
      String b = "b" + i;
      usual.add(new SkillModel.Game(i, i, a, b, g, g, 85, 85, rank, rank, 0));
      high.add(new SkillModel.Game(i, i, a, b, g + 1.5, g + 1.5, 85, 85, rank, rank, 0));
    }
    // a player without a rank, graded by the same engine
    double me = SkillModel.reading(3);
    usual.add(new SkillModel.Game(99, 70, "me", "", me, NONE, 85, 0, NONE, NONE, 0));
    high.add(new SkillModel.Game(99, 70, "me", "", me + 1.5, NONE, 85, 0, NONE, NONE, 0));
    double difference =
        SkillModel.fit(high).get("me").level() - SkillModel.fit(usual).get("me").level();
    assertEquals(0, difference, 0.35);
  }

  @Test
  void aPromotionInTheRecordCounts() {
    List<SkillModel.Game> games = new ArrayList<>();
    for (int i = 0; i < 20; i++) {
      int rank = i < 10 ? -3 : -1;
      double g = SkillModel.reading(-3);
      games.add(new SkillModel.Game(i, i, "me", "", g, NONE, 85, 0, rank, NONE, 0));
    }
    SkillTrack t = SkillModel.fit(games).get("me");
    double jump = t.points().get(10).level() - t.points().get(9).level();
    assertTrue(jump > 0.3, "jump " + jump);
  }

  @Test
  void readingAndLevelAreTheSameScale() {
    for (double level = -12; level <= 11.5; level += 0.5) {
      assertEquals(level, SkillModel.levelOf(SkillModel.reading(level)), 1e-9);
      assertTrue(SkillModel.reading(level + 0.5) > SkillModel.reading(level));
    }
  }

  @Test
  void readsRanksOfEveryServer() {
    assertEquals(5.5, SkillModel.declared("5段"));
    assertEquals(5.5, SkillModel.declared("5d"));
    assertEquals(9.5, SkillModel.declared("九段"));
    assertEquals(1.5, SkillModel.declared("初段"));
    assertEquals(0.5, SkillModel.declared("1级"));
    assertEquals(-3.5, SkillModel.declared("5k"));
    assertEquals(10.5, SkillModel.declared("P9段"));
    assertEquals(10.5, SkillModel.declared("9p"));
    assertEquals(10.5, SkillModel.declared("职业九段"));
    assertTrue(Double.isNaN(SkillModel.declared("")));
    assertTrue(Double.isNaN(SkillModel.declared("?")));
  }

  @Test
  void undatedGamesAreTheOldest() {
    List<SkillModel.Game> games =
        List.of(
            new SkillModel.Game(1, 500, "me", "", 6, NONE, 85, 0, NONE, NONE, 0),
            new SkillModel.Game(2, SkillModel.NO_DAY, "me", "", 2, NONE, 85, 0, NONE, NONE, 0));
    SkillTrack t = SkillModel.fit(games).get("me");
    assertEquals(2, t.points().get(0).gameId());
    assertEquals(SkillModel.NO_DAY, t.points().get(0).day());
    assertEquals(1, t.last().gameId());
  }

  /** Games of one player against strangers, all graded alike, with a rank or without. */
  private static SkillTrack same(double grade, int games, String rank) {
    List<SkillModel.Game> list = new ArrayList<>();
    double declared = SkillModel.declared(rank);
    for (int i = 0; i < games; i++) {
      list.add(
          new SkillModel.Game(
              i, 20000 + i, "me", "o" + i, grade, grade, 85, 85, declared, declared, 0));
    }
    return SkillModel.fit(list).get("me");
  }

  @Test
  void withoutAnyRankManyGamesDoNotMakeItSure() {
    SkillTrack silent = same(2.9, 60, "");
    assertTrue(silent.sd() < 0.6, "the grades agree: " + silent.sd());
    assertTrue(silent.common() > 0.9, "but the engine may read high: " + silent.common());
    SkillTrack ranked = same(2.9, 60, "4k");
    assertTrue(ranked.level() < 0, "a 4 kyu stays a kyu player: " + ranked.level());
    // a strong player's grade is not in doubt that much
    assertTrue(same(9.8, 60, "").common() < 0.8);
  }
}
