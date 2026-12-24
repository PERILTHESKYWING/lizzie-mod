package featurecat.lizzie.ghost;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.OpeningDatabase;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.mygames.MyGame;
import featurecat.lizzie.mygames.MyGames;
import featurecat.lizzie.practice.GameShelf;
import featurecat.lizzie.study.StudyRank;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Makes ghosts out of games: the user's own from their Fox games, anyone else's from the kifus of
 * the Opening Explorer. Reads them on a background thread.
 */
public final class GhostMaker {
  private static final Logger LOG = LoggerFactory.getLogger(GhostMaker.class);

  /** The newest games of a player are enough; people change. */
  private static final int MOST = 200;

  /** Players with fewer games are not offered; one with more names is offered under each. */
  private static final int OFFERED = 10;

  private static final int PLAYERS = 60;

  /** Two games that begin with the same moves up to here are the same one. */
  private static final int SAME = 40;

  private static final Pattern RANK = Pattern.compile("(\\d{1,2})\\s*(\\p{L}+)");

  /** Someone in the Opening Explorer's kifus, with their newest games first. */
  public record Player(String name, List<OpeningDatabase.GameRef> games) {}

  private final MyGames mine;
  private final GameShelf.Library library;

  public GhostMaker(MyGames mine, GameShelf.Library library) {
    this.mine = mine;
    this.library = library;
  }

  /** How many games the user's own ghost can learn from. */
  public int ownGames() {
    return mine.all().size();
  }

  /**
   * The user's own ghost.
   *
   * @param playing the moves of the game on the board, which it does not know
   * @param fallback the user's rank when their games do not say it
   */
  public CompletableFuture<Ghost> own(List<Integer> playing, StudyRank fallback) {
    List<MyGame> games = mine.all();
    return CompletableFuture.supplyAsync(
        () -> {
          PlayerHabits habits = new PlayerHabits();
          String rank = "";
          for (MyGame game : games.subList(0, Math.min(MOST, games.size()))) {
            try {
              PlayedGame played = mine.played(game);
              if (played == null) continue;
              GameMetadata info = played.info();
              if (rank.isEmpty()) rank = game.black() ? info.blackRank() : info.whiteRank();
              if (!isSame(played, playing)) habits.add(played, game.black());
            } catch (IOException e) {
              LOG.warn("The game {} is left out of the ghost", game.id(), e);
            }
          }
          return new Ghost("", rank(rank, fallback), false, habits);
        });
  }

  /** Who has the most games in the Opening Explorer. */
  public CompletableFuture<List<Player>> players() {
    CompletableFuture<List<OpeningDatabase.GameRef>> asked = new CompletableFuture<>();
    library.games(asked::complete);
    return asked.thenApplyAsync(GhostMaker::players);
  }

  static List<Player> players(List<OpeningDatabase.GameRef> all) {
    Map<String, List<OpeningDatabase.GameRef>> by = new HashMap<>();
    for (OpeningDatabase.GameRef ref : all) {
      GameMetadata info = ref.metadata();
      if (!ref.hasRecord() || info.width() != 19 || info.height() != 19) continue;
      for (String name : List.of(info.blackPlayer(), info.whitePlayer())) {
        if (!name.isBlank()) by.computeIfAbsent(key(name), k -> new ArrayList<>()).add(ref);
      }
    }
    Comparator<Player> most = Comparator.comparingInt(p -> -p.games().size());
    return by.entrySet().stream()
        .filter(e -> e.getValue().size() >= OFFERED)
        .map(
            e -> {
              List<OpeningDatabase.GameRef> games = new ArrayList<>(e.getValue());
              games.sort(
                  Comparator.comparing((OpeningDatabase.GameRef r) -> r.metadata().date())
                      .reversed());
              GameMetadata info = games.get(0).metadata();
              boolean black = key(info.blackPlayer()).equals(e.getKey());
              return new Player(
                  (black ? info.blackPlayer() : info.whitePlayer()).strip(), List.copyOf(games));
            })
        .sorted(most.thenComparing(Player::name))
        .limit(PLAYERS)
        .toList();
  }

  private static String key(String name) {
    return name.strip().toLowerCase(Locale.ROOT);
  }

  /** The ghost of someone in the Opening Explorer. */
  public CompletableFuture<Ghost> of(Player player, List<Integer> playing) {
    return CompletableFuture.supplyAsync(
        () -> {
          PlayerHabits habits = new PlayerHabits();
          String rank = "";
          for (OpeningDatabase.GameRef ref : player.games()) {
            if (habits.games() >= MOST) break;
            GameMetadata info = ref.metadata();
            boolean black = key(info.blackPlayer()).equals(key(player.name()));
            if (rank.isEmpty()) rank = black ? info.blackRank() : info.whiteRank();
            try {
              String record = library.record(ref.id());
              PlayedGame game =
                  record == null ? null : PlayedGame.read(String.valueOf(ref.id()), info, record);
              if (game != null && !isSame(game, playing)) habits.add(game, black);
            } catch (IOException e) {
              LOG.warn("Game {} is left out of the ghost", ref.id(), e);
            }
          }
          return new Ghost(
              player.name(), rank(rank, StudyRank.dan(9)), isProfessional(rank), habits);
        });
  }

  /** Whether a record is of the game on the board. */
  static boolean isSame(PlayedGame game, List<Integer> playing) {
    int count = Math.min(SAME, Math.min(game.length(), playing.size()));
    if (count < Math.min(SAME, game.length())) return false;
    for (int i = 0; i < count; i++) if (game.moves()[i] != playing.get(i)) return false;
    return true;
  }

  static boolean isProfessional(String rank) {
    String text = rank.toLowerCase(Locale.ROOT);
    return text.contains("p") || text.contains("\u804c") || text.contains("\u8077");
  }

  /** "3d", "2段", "5级", "9p" or "P9段" as a rank; professionals are 9 dan. */
  static StudyRank rank(String text, StudyRank fallback) {
    if (text == null || text.isBlank()) return fallback;
    if (isProfessional(text)) return StudyRank.dan(9);
    Matcher found = RANK.matcher(text.toLowerCase(Locale.ROOT));
    if (!found.find() || found.group(1) == null) return fallback;
    int number = Math.max(1, Integer.parseInt(found.group(1)));
    String unit = found.group(2);
    boolean dan = unit.startsWith("d") || unit.startsWith("\u6bb5") || unit.startsWith("\ub2e8");
    boolean kyu =
        unit.startsWith("k")
            || unit.startsWith("\u7ea7")
            || unit.startsWith("\u7d1a")
            || unit.startsWith("\uae09");
    return dan
        ? StudyRank.dan(Math.min(9, number))
        : kyu ? StudyRank.kyu(Math.min(20, number)) : fallback;
  }
}
