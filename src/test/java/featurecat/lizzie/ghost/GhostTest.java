package featurecat.lizzie.ghost;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.OpeningDatabase;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.explorer.SgfReader;
import featurecat.lizzie.opponent.Lookahead;
import featurecat.lizzie.opponent.MoveOption;
import featurecat.lizzie.opponent.OpponentBoard;
import featurecat.lizzie.opponent.Turn;
import featurecat.lizzie.practice.GameShelf;
import featurecat.lizzie.rules.Stone;
import featurecat.lizzie.study.HumanView;
import featurecat.lizzie.study.StudyQuery;
import featurecat.lizzie.study.StudyRank;
import featurecat.lizzie.training.CoachLevel;
import featurecat.lizzie.training.OwnStrength;
import featurecat.lizzie.training.PlayStrength;
import featurecat.lizzie.training.Reading;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

public class GhostTest {
  /** A record in which Black takes the 3-4 point and White answers on the star. */
  static String record(String black, String white, String rank, String last) {
    return "(;GM[1]SZ[19]KM[7.5]PB["
        + black
        + "]PW["
        + white
        + "]BR["
        + rank
        + "]WR[1d];B[pc];W[dd];B[dq];W[pp];B[cf];W["
        + last
        + "])";
  }

  /** The Opening Explorer's kifus: {@code count} games of "Ko Yose" with Black. */
  static final class Kifus implements GameShelf.Library {
    final Map<Integer, String> records = new HashMap<>();
    private final List<OpeningDatabase.GameRef> refs = new ArrayList<>();

    void add(String sgf) {
      int id = refs.size();
      records.put(id, sgf);
      refs.add(
          new OpeningDatabase.GameRef(
              id, GameMetadata.of(SgfReader.parse(sgf).get(0), "test"), true));
    }

    @Override
    public void games(Consumer<List<OpeningDatabase.GameRef>> result) {
      result.accept(refs);
    }

    @Override
    public String record(int id) {
      return records.get(id);
    }
  }

  private static Kifus kifus(int count) {
    Kifus kifus = new Kifus();
    String[] last = {"fc", "nq", "qn", "cn", "jd", "jp", "dj", "pj", "nc", "fq", "jj", "ck"};
    for (int i = 0; i < count; i++) {
      kifus.add(record(i % 2 == 0 ? "Ko Yose" : "ko yose ", "Other " + i, "P9\u6bb5", last[i]));
    }
    return kifus;
  }

  @Test
  void playersWithEnoughGamesHaveGhostsThatPlayTheirOpening() {
    Kifus kifus = kifus(11);
    GhostMaker maker = new GhostMaker(null, kifus);
    List<GhostMaker.Player> players = maker.players().join();
    assertEquals(1, players.size(), "the others have one game each");
    GhostMaker.Player player = players.get(0);
    assertEquals("Ko Yose", player.name());
    assertEquals(11, player.games().size(), "however the name is written");

    Ghost ghost = maker.of(player, List.of()).join();
    assertTrue(ghost.professional());
    assertFalse(ghost.own());
    assertEquals(StudyRank.dan(9), ghost.rank());
    assertEquals(11, ghost.habits().games());
    HumanView view = new HumanView(Map.of("Q16", 0.6, "R17", 0.2, "Q17", 0.2));
    Ghost.Guess guess = ghost.guess(new GoPosition(19, 19), true, view, "R4");
    assertEquals("Q17", guess.favourite(), "the 3-4 point, whichever way it faces");
    assertTrue(guess.right("q17"));
    assertFalse(guess.right("R4"));
    assertEquals(0, guess.usual());
    assertEquals(11, guess.known().of(), "the first moves of eleven games");
  }

  @Test
  void theGameOnTheBoardIsNotLearntFrom() {
    Kifus kifus = kifus(11);
    GhostMaker maker = new GhostMaker(null, kifus);
    GhostMaker.Player player = maker.players().join().get(0);
    PlayedGame shown =
        PlayedGame.read(
            "0", player.games().get(0).metadata(), kifus.record(player.games().get(0).id()));
    List<Integer> playing = Arrays.stream(shown.moves()).boxed().toList();
    assertEquals(10, maker.of(player, playing).join().habits().games());
    assertEquals(11, maker.of(player, playing.subList(0, 3)).join().habits().games());
  }

  @Test
  void itLearnsFromAsManyOfTheNewestGamesAsWanted() {
    Kifus kifus = kifus(11);
    int[] read = {0};
    GameShelf.Library counted =
        new GameShelf.Library() {
          @Override
          public void games(Consumer<List<OpeningDatabase.GameRef>> result) {
            kifus.games(result);
          }

          @Override
          public String record(int id) {
            read[0]++;
            return kifus.record(id);
          }
        };
    GhostMaker maker = new GhostMaker(null, counted);
    GhostMaker.Player player = maker.players().join().get(0);
    Ghost all = maker.of(player, List.of()).join();
    assertEquals(11, all.games().size());
    assertEquals(11, read[0]);
    Ghost few = maker.of(player, List.of(), 6).join();
    assertEquals(6, few.habits().games());
    assertEquals(
        all.games().subList(0, 6).stream().map(g -> g.game().id()).toList(),
        few.games().stream().map(g -> g.game().id()).toList());
    assertEquals(11, read[0], "they were read already");
  }

  @Test
  void theStrongestOnFoxCountAsProfessionals() {
    assertTrue(GhostMaker.isProfessional("10d"));
    assertTrue(GhostMaker.isProfessional("11\u6bb5"));
    assertFalse(GhostMaker.isProfessional("9d"));
    assertFalse(GhostMaker.isProfessional("10k"));
    assertFalse(GhostMaker.isProfessional("12\u7ea7"));
    assertFalse(GhostMaker.isProfessional(""));
  }

  @Test
  void itCanLeaveThePlayersOpeningsAndBeAsStrongAsSomebodyElse() {
    GhostMaker maker = new GhostMaker(null, kifus(11));
    Ghost ghost = maker.of(maker.players().join().get(0), List.of()).join();
    Ghost me = new Ghost("", StudyRank.dan(2), false, null);
    GhostStyle style = new GhostStyle(ghost, me, 0, false);
    assertEquals(PlayStrength.ofRank(2), style.strength());
    assertEquals("rank_2d", OwnStrength.play(CoachLevel.DAN_9, style).profile());
    Stone[] stones = new Stone[361];
    Arrays.fill(stones, Stone.EMPTY);
    Turn turn =
        new Turn(
            new OpponentBoard(19, 19, stones, true, 0),
            List.of(option("Q16", 0.6), option("Q17", 0.4)),
            0,
            Lookahead.NONE);
    assertEquals(1, style.appeal(turn)[1], "any opening");
    GhostStyle stronger = new GhostStyle(me, me, 2, true);
    assertTrue(stronger.strength().reading().usual() < me.strength().reading().usual());
    PlayStrength then = new PlayStrength(1, false, Reading.even(0.3));
    assertEquals(then, stronger.keeping(then).strength(), "a game goes on as it began");
    assertEquals(2, stronger.keeping(then).above());
  }

  @Test
  void ranksAreReadAsTheServersWriteThem() {
    StudyRank unknown = StudyRank.kyu(7);
    assertEquals(StudyRank.dan(3), GhostMaker.rank("3d", unknown));
    assertEquals(StudyRank.dan(2), GhostMaker.rank("2\u6bb5", unknown));
    assertEquals(StudyRank.kyu(5), GhostMaker.rank("5\u7ea7", unknown));
    assertEquals(StudyRank.kyu(12), GhostMaker.rank("12 kyu", unknown));
    assertEquals(StudyRank.dan(9), GhostMaker.rank("4p", unknown));
    assertEquals(StudyRank.dan(9), GhostMaker.rank("\u804c\u4e1a\u4e5d\u6bb5", unknown));
    assertEquals(unknown, GhostMaker.rank("", unknown));
    assertEquals(unknown, GhostMaker.rank("?", unknown));
    assertFalse(GhostMaker.isProfessional("3d"));
  }

  @Test
  void inTheAiCoachItLikesWhatThePlayerPlaysAndLeavesTheRestAlone() {
    GhostMaker maker = new GhostMaker(null, kifus(11));
    Ghost ghost = maker.of(maker.players().join().get(0), List.of()).join();
    GhostStyle style = new GhostStyle(ghost);
    Stone[] stones = new Stone[361];
    Arrays.fill(stones, Stone.EMPTY);
    List<MoveOption> options =
        List.of(option("Q16", 0.6), option("Q17", 0.2), option("R17", 0.2), option("K10", 0));
    Turn turn = new Turn(new OpponentBoard(19, 19, stones, true, 0), options, 0, Lookahead.NONE);
    double[] appeal = style.appeal(turn);
    assertTrue(appeal[1] > 2, "their opening: " + Arrays.toString(appeal));
    assertTrue(appeal[0] < 1, Arrays.toString(appeal));
    assertEquals(1, appeal[3], "nobody of the rank plays it");
    double after = 0;
    for (int i = 0; i < 3; i++) after += appeal[i] * options.get(i).share();
    assertEquals(1, after, 1e-9, "the odds only move between the options");
  }

  @Test
  void theBoardIsSeenTheRightWayRound() {
    Kifus kifus = kifus(11);
    GhostMaker maker = new GhostMaker(null, kifus);
    Ghost ghost = maker.of(maker.players().join().get(0), List.of()).join();
    // After Q17 D16 D3 Q4 the player approaches D16 at C14.
    Stone[] stones = new Stone[361];
    Arrays.fill(stones, Stone.EMPTY);
    OpponentBoard empty = new OpponentBoard(19, 19, stones, true, 4);
    for (String stone : List.of("BQ17", "WD16", "BD3", "WQ4")) {
      int[] at = empty.point(stone.substring(1));
      stones[at[0] * 19 + at[1]] = stone.startsWith("B") ? Stone.BLACK : Stone.WHITE;
    }
    Turn turn =
        new Turn(
            new OpponentBoard(19, 19, stones, true, 4),
            List.of(option("C14", 0.1), option("F17", 0.1), option("O4", 0.8)),
            0,
            Lookahead.NONE);
    double[] appeal = new GhostStyle(ghost).appeal(turn);
    assertTrue(appeal[0] > 4, Arrays.toString(appeal));
  }

  private static MoveOption option(String move, double share) {
    return new MoveOption(move, share, 20, 0, 10, 0);
  }

  @Test
  void anUnknownMoveOrPositionIsNoGuess() {
    Ghost ghost = new Ghost("", StudyRank.dan(1), false, new PlayerHabits());
    HumanView view = new HumanView(Map.of("pass", 1.0));
    assertNull(ghost.guess(new GoPosition(19, 19), true, view, "Q16"));
    assertNull(
        ghost.guess(new GoPosition(19, 19), true, new HumanView(Map.of("Q16", 1.0)), "pass"));
    assertTrue(ghost.own());
    assertEquals(-1, StudyQuery.point("pass", 19, 19));
  }
}
