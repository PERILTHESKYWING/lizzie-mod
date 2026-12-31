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

  /** All the games there are, within what the memory of a small computer takes. */
  public static final int ALL = 5000;

  /** Players with fewer games are not offered; one with more names is offered under each. */
  private static final int OFFERED = 10;

  /** Two games that begin with the same moves up to here are the same one. */
  private static final int SAME = 40;

  private static final Pattern RANK = Pattern.compile("(\\d{1,2})\\s*(\\p{L}+)");

  /** Someone in the Opening Explorer's kifus, with their newest games first. */
  public record Player(String name, List<OpeningDatabase.GameRef> games) {}

  private final MyGames mine;
  private final GameShelf.Library library;
  private final GhostMeter meter;

  /** The games read last: another choice of how many does not read them again. */
  private volatile Read last = new Read("", List.of(), List.of(), "");

  /**
   * The games of one player as they were read.
   *
   * @param ids names them, newest first; the ones that could not be read as well
   */
  private record Read(String name, List<String> ids, List<Ghost.Learnt> games, String rank) {}

  /** One game to read. */
  private interface Source {
    /** Whether the player had Black. */
    boolean black();

    String id();

    /** What the record calls the player's rank, or "". */
    String rank(GameMetadata info);

    PlayedGame read() throws IOException;
  }

  public GhostMaker(MyGames mine, GameShelf.Library library) {
    this(mine, library, null);
  }

  /**
   * @param meter knows how strong ghosts are, or null when nobody asks
   */
  public GhostMaker(MyGames mine, GameShelf.Library library, GhostMeter meter) {
    this.mine = mine;
    this.library = library;
    this.meter = meter;
  }

  /** What measures the ghosts' strength, or null. */
  public GhostMeter meter() {
    return meter;
  }

  /** How many games the user's own ghost can learn from. */
  public int ownGames() {
    return mine.all().size();
  }

  /** The user's own ghost, from all their games. */
  public CompletableFuture<Ghost> own(List<Integer> playing, StudyRank fallback) {
    return own(playing, fallback, ALL);
  }

  /**
   * The user's own ghost.
   *
   * @param playing the moves of the game on the board, which it does not know
   * @param fallback the user's rank when their games do not say it
   * @param most so many of the newest games it learns from
   */
  public CompletableFuture<Ghost> own(List<Integer> playing, StudyRank fallback, int most) {
    List<Source> games = mine.all().stream().map(this::source).toList();
    return CompletableFuture.supplyAsync(() -> ghost("", games, playing, fallback, most));
  }

  private Source source(MyGame game) {
    return new Source() {
      @Override
      public boolean black() {
        return game.black();
      }

      @Override
      public String id() {
        return game.id();
      }

      @Override
      public String rank(GameMetadata info) {
        return game.black() ? info.blackRank() : info.whiteRank();
      }

      @Override
      public PlayedGame read() throws IOException {
        return mine.played(game);
      }
    };
  }

  private Ghost ghost(
      String name, List<Source> games, List<Integer> playing, StudyRank fallback, int most) {
    Read read = read(name, games.subList(0, Math.min(most, games.size())));
    boolean professional = isProfessional(read.rank());
    StudyRank rank = rank(read.rank(), fallback);
    PlayerHabits habits = new PlayerHabits(professional || rank.isStrongest());
    List<Ghost.Learnt> learnt = new ArrayList<>();
    for (Ghost.Learnt each : read.games()) {
      if (learnt.size() == most) break;
      if (isSame(each.game(), playing)) continue;
      habits.add(each.game(), each.black());
      learnt.add(each);
    }
    Ghost ghost = new Ghost(name, rank, professional, habits, learnt);
    return meter == null ? ghost : meter.known(ghost);
  }

  /** Reads {@code games}, or takes them from the last time. */
  private Read read(String name, List<Source> games) {
    List<String> ids = games.stream().map(Source::id).toList();
    Read before = last;
    boolean there =
        before.name().equals(name)
            && before.ids().size() >= ids.size()
            && before.ids().subList(0, ids.size()).equals(ids);
    if (there) return before;
    List<Ghost.Learnt> read = new ArrayList<>();
    String rank = "";
    for (Source each : games) {
      try {
        PlayedGame game = each.read();
        if (game == null) continue;
        if (rank.isEmpty()) rank = each.rank(game.info());
        read.add(new Ghost.Learnt(game, each.black()));
      } catch (IOException e) {
        LOG.warn("Game {} is left out of the ghost", each.id(), e);
      }
    }
    Read now = new Read(name, ids, List.copyOf(read), rank);
    last = now;
    return now;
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
        .toList();
  }

  private static String key(String name) {
    return name.strip().toLowerCase(Locale.ROOT);
  }

  /** The ghost of someone in the Opening Explorer, from all their games. */
  public CompletableFuture<Ghost> of(Player player, List<Integer> playing) {
    return of(player, playing, ALL);
  }

  public CompletableFuture<Ghost> of(Player player, List<Integer> playing, int most) {
    List<Source> games =
        player.games().stream().map(ref -> source(ref, key(player.name()))).toList();
    return CompletableFuture.supplyAsync(
        () -> ghost(player.name(), games, playing, StudyRank.dan(9), most));
  }

  private Source source(OpeningDatabase.GameRef ref, String name) {
    boolean black = key(ref.metadata().blackPlayer()).equals(name);
    return new Source() {
      @Override
      public boolean black() {
        return black;
      }

      @Override
      public String id() {
        return String.valueOf(ref.id());
      }

      @Override
      public String rank(GameMetadata info) {
        return black ? info.blackRank() : info.whiteRank();
      }

      @Override
      public PlayedGame read() throws IOException {
        String record = library.record(ref.id());
        return record == null ? null : PlayedGame.read(id(), ref.metadata(), record);
      }
    };
  }

  /** Whether a record is of the game on the board. */
  static boolean isSame(PlayedGame game, List<Integer> playing) {
    int count = Math.min(SAME, Math.min(game.length(), playing.size()));
    if (count < Math.min(SAME, game.length())) return false;
    for (int i = 0; i < count; i++) if (game.moves()[i] != playing.get(i)) return false;
    return true;
  }

  /** A professional, or a 10 or 11 dan on Fox, where nobody gets that far without being as good. */
  static boolean isProfessional(String rank) {
    String text = rank.toLowerCase(Locale.ROOT);
    if (text.contains("p") || text.contains("\u804c") || text.contains("\u8077")) return true;
    Matcher found = RANK.matcher(text);
    return found.find() && Integer.parseInt(found.group(1)) > 9 && isDan(found.group(2));
  }

  private static boolean isDan(String unit) {
    return unit.startsWith("d") || unit.startsWith("\u6bb5") || unit.startsWith("\ub2e8");
  }

  /** "3d", "2段", "5级", "9p" or "P9段" as a rank; professionals are 9 dan. */
  static StudyRank rank(String text, StudyRank fallback) {
    if (text == null || text.isBlank()) return fallback;
    if (isProfessional(text)) return StudyRank.dan(9);
    Matcher found = RANK.matcher(text.toLowerCase(Locale.ROOT));
    if (!found.find() || found.group(1) == null) return fallback;
    int number = Math.max(1, Integer.parseInt(found.group(1)));
    String unit = found.group(2);
    boolean kyu =
        unit.startsWith("k")
            || unit.startsWith("\u7ea7")
            || unit.startsWith("\u7d1a")
            || unit.startsWith("\uae09");
    return isDan(unit)
        ? StudyRank.dan(Math.min(9, number))
        : kyu ? StudyRank.kyu(Math.min(20, number)) : fallback;
  }
}
