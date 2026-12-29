package featurecat.lizzie.explorer;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;
import org.json.JSONArray;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The local opening database: collections, game metadata and the position index.
 *
 * <p>Layout in the database directory:
 *
 * <ul>
 *   <li>{@code library.json}: collections, counters, and the names of the current games file and
 *       index segments. It is written last and atomically, so it always describes a complete set of
 *       files; files it does not name are leftovers and are deleted on open.
 *   <li>{@code games-N.jsonl}: one line per game (id, fingerprint, collections, metadata).
 *   <li>{@code seg-N.bin}: immutable index segments, records sorted by canonical position key. Each
 *       import appends a segment, so adding games never rebuilds the index; segments are merged
 *       when there are many of them.
 * </ul>
 *
 * <p>Not thread-safe: one owner thread ({@link OpeningExplorerService}) does all reads and writes.
 */
public final class OpeningDatabase {
  private static final Logger LOGGER = LoggerFactory.getLogger(OpeningDatabase.class);
  private static final int SCHEMA = 1;
  private static final int SEGMENT_MAGIC = 0x4C5A4F45; // "LZOE"
  private static final int MERGE_THRESHOLD = 8;
  private static final String RECORDS = "records.bin";
  private static final String LIBRARY = "library.json";

  /** Files nothing names are only taken away after so long: another copy may be writing them. */
  private static final long LEFTOVER_MILLIS = 60 * 60 * 1000L;

  /** Begins the source of a game that came from Fox: "fox:account:id". */
  private static final String FOX = "fox:";

  /** Games shorter than this are never merged: short identical games can be different games. */
  public static final int MIN_DUPLICATE_MOVES = SgfGameIndexer.PREFIX_MOVES;

  /**
   * Moves that tell a game from every other when the players are the same as well; see {@link
   * #MIN_DUPLICATE_MOVES}.
   */
  private static final int MIN_SURE_MOVES = 30;

  private static final int DEDUP_VERSION = 2;

  /** 1: games without a day took it from the names of the files they came from. */
  private static final int DATES_VERSION = 1;

  private static final int MAX_NAME = 80;

  private record Link(int game, int collection) {}

  /** A named collection of games. */
  public record Collection(int id, String name, int games) {}

  /** What happened to one game offered to {@link #addGame}. */
  public enum AddResult {
    ADDED,
    /** Same game already indexed; it is now also a member of the target collection. */
    DUPLICATE_LINKED,
    /** Same game already in the target collection; nothing changed. */
    DUPLICATE
  }

  private static final class GameEntry {
    final int id;
    final String fingerprint;
    final Set<Integer> collections;
    GameMetadata metadata;
    final int moves;

    /** Digest of the first 100 moves, "" for shorter games or games indexed before it existed. */
    final String prefix;

    /** Where the game's compressed record is in records.bin, or -1 when none was stored. */
    long recordOffset = -1;

    int recordLength;

    GameEntry(
        int id,
        String fingerprint,
        Set<Integer> collections,
        GameMetadata metadata,
        int moves,
        String prefix) {
      this.prefix = prefix == null ? "" : prefix;
      this.id = id;
      this.fingerprint = fingerprint;
      this.collections = collections;
      this.metadata = metadata;
      this.moves = moves;
    }
  }

  private static final class Segment {
    final String name;
    final long[] hi;
    final long[] lo;
    final int[] game;
    final short[] move;
    final byte[] flags;

    Segment(String name, long[] hi, long[] lo, int[] game, short[] move, byte[] flags) {
      this.name = name;
      this.hi = hi;
      this.lo = lo;
      this.game = game;
      this.move = move;
      this.flags = flags;
    }

    int size() {
      return game.length;
    }

    /** First record index whose key is not below (h, l). */
    int lowerBound(long h, long l) {
      int a = 0;
      int b = game.length;
      while (a < b) {
        int m = (a + b) >>> 1;
        if (PositionKey.compare(hi[m], lo[m], h, l) < 0) a = m + 1;
        else b = m;
      }
      return a;
    }
  }

  private final Path dir;
  private final Map<Integer, String> collectionNames = new LinkedHashMap<>();
  private final Map<Integer, GameEntry> games = new LinkedHashMap<>();
  private final Map<String, Integer> byFingerprint = new HashMap<>();
  private final List<Segment> segments = new ArrayList<>();
  private int nextGameId = 1;
  private int nextCollectionId = 1;
  private int nextFileNumber = 1;
  private String gamesFile;
  private int generation;
  private int dedupVersion;
  private int datesVersion;
  private int lastAddedId;

  // Pending batch, written by commit().
  private final List<SgfGameIndexer.IndexedGame> pendingGames = new ArrayList<>();
  private final List<Integer> pendingIds = new ArrayList<>();

  /** Memberships given to games since the last commit, for {@link #rollback}. */
  private final List<Link> pendingLinks = new ArrayList<>();

  private final List<String> pendingRecords = new ArrayList<>();

  /** Records for games indexed before records were stored, met again in an import. */
  private final Map<Integer, String> pendingFills = new LinkedHashMap<>();

  private boolean dirtyGames;

  /** What library.json held when it was read or written here last, and what its file was like. */
  private String known;

  private String knownFile = "";

  // Filter cache.
  private OpeningFilter cachedFilter;
  private int cachedGeneration = -1;
  private BitSet cachedAllowed;

  private OpeningDatabase(Path dir) {
    this.dir = dir;
  }

  /** Opens (or creates) the database in {@code dir}. Damaged files are reported, never deleted. */
  public static OpeningDatabase open(Path dir) throws IOException {
    Files.createDirectories(dir);
    OpeningDatabase db = null;
    for (int tries = 1; db == null; tries++) {
      OpeningDatabase now = new OpeningDatabase(dir);
      try {
        now.load();
        db = now;
      } catch (IOException e) {
        // another copy of the app put new files in the place of those that were being read
        if (tries == 3 || !now.changedOutside()) throw e;
      }
    }
    if (db.dedupVersion < DEDUP_VERSION) {
      db.removeDuplicateGames(MIN_DUPLICATE_MOVES);
    }
    if (db.datesVersion < DATES_VERSION) db.findDates();
    return db;
  }

  public Path directory() {
    return dir;
  }

  /** Changes with the games: which there are, where they belong and what is known of them. */
  int generation() {
    return generation;
  }

  /**
   * Whether another copy of the app wrote the library since this one read or wrote it. What is in
   * memory here is old then: writing it would throw away what the other one took in.
   */
  boolean changedOutside() {
    Path library = dir.resolve(LIBRARY);
    try {
      String file = state(library);
      if (file.isEmpty() || file.equals(knownFile)) return false;
      if (!Files.readString(library, StandardCharsets.UTF_8).equals(known)) return true;
      knownFile = file;
      return false;
    } catch (IOException e) {
      return false; // it is being replaced: seen the next time
    }
  }

  private static String state(Path file) throws IOException {
    if (!Files.exists(file)) return "";
    return Files.getLastModifiedTime(file).toMillis() + ":" + Files.size(file);
  }

  private void checkOwn() throws IOException {
    if (changedOutside()) {
      throw new IOException("another open copy of the app changed the library; please try again");
    }
  }

  // ---------------------------------------------------------------- collections

  public List<Collection> collections() {
    Map<Integer, Integer> counts = new HashMap<>();
    for (GameEntry g : games.values()) {
      for (Integer c : g.collections) counts.merge(c, 1, Integer::sum);
    }
    List<Collection> result = new ArrayList<>();
    for (Map.Entry<Integer, String> e : collectionNames.entrySet()) {
      result.add(new Collection(e.getKey(), e.getValue(), counts.getOrDefault(e.getKey(), 0)));
    }
    return result;
  }

  /** The collection of that name (letter case aside), created when there is none. */
  public int createCollection(String name) throws IOException {
    String clean = collectionName(name);
    if (clean.isEmpty()) throw new IllegalArgumentException("Collection name is empty");
    Integer existing = collectionNamed(clean);
    if (existing != null) return existing;
    checkOwn();
    int id = nextCollectionId++;
    collectionNames.put(id, clean);
    writeLibrary();
    return id;
  }

  /** Renames a collection. Another collection's name is refused: {@link #mergeCollections} then. */
  public void renameCollection(int id, String name) throws IOException {
    String clean = collectionName(name);
    if (!collectionNames.containsKey(id) || clean.isEmpty()) return;
    Integer existing = collectionNamed(clean);
    if (existing != null && existing != id) {
      throw new IllegalArgumentException("Another collection has this name");
    }
    checkOwn();
    collectionNames.put(id, clean);
    writeLibrary();
  }

  /** A name as it is stored; every lookup must shorten it the same way. */
  private static String collectionName(String name) {
    String clean = name == null ? "" : name.trim();
    return clean.length() > MAX_NAME ? clean.substring(0, MAX_NAME).trim() : clean;
  }

  private Integer collectionNamed(String clean) {
    for (Map.Entry<Integer, String> e : collectionNames.entrySet()) {
      if (e.getValue().equalsIgnoreCase(clean)) return e.getKey();
    }
    return null;
  }

  /** Deletes a collection; games that belong to no other collection leave the index. */
  public void deleteCollection(int id) throws IOException {
    if (collectionNames.remove(id) == null) return;
    List<Integer> orphaned = new ArrayList<>();
    for (GameEntry g : games.values()) {
      if (g.collections.remove(id) && g.collections.isEmpty()) orphaned.add(g.id);
    }
    for (Integer gameId : orphaned) {
      GameEntry g = games.remove(gameId);
      byFingerprint.remove(g.fingerprint);
    }
    generation++;
    dirtyGames = true;
    commit();
  }

  public int gameCount() {
    return games.size();
  }

  /**
   * Combines collections into one: every game of {@code sources} joins the collection {@code name}
   * (created when no collection has that name, which may also be one of the sources), and the other
   * sources are removed. Games stay in any other collections they belong to.
   *
   * @return the combined collection's id
   */
  public int mergeCollections(Set<Integer> sources, String name) throws IOException {
    int target = createCollection(name);
    Set<Integer> removed = new HashSet<>(sources);
    removed.remove(target);
    removed.retainAll(collectionNames.keySet());
    for (GameEntry g : games.values()) {
      boolean member = g.collections.contains(target);
      for (Integer s : removed) member |= g.collections.remove(s);
      if (member) g.collections.add(target);
    }
    for (Integer s : removed) collectionNames.remove(s);
    generation++;
    dirtyGames = true;
    commit();
    return target;
  }

  /** A stored game that came from Fox: its id here, main-line moves and year (0: unknown). */
  public record StoredFoxGame(int id, int moves, int year) {}

  /**
   * Stored games imported from Fox, by Fox game id (the last part of a "fox:account:id" source), so
   * an import can skip games it already has instead of downloading them again.
   */
  public Map<String, StoredFoxGame> foxGames() {
    Map<String, StoredFoxGame> result = new HashMap<>();
    for (GameEntry g : games.values()) {
      String source = g.metadata.source();
      if (!source.startsWith(FOX)) continue;
      String id = source.substring(source.lastIndexOf(':') + 1);
      if (!id.isEmpty())
        result.putIfAbsent(id, new StoredFoxGame(g.id, g.moves, g.metadata.year()));
    }
    return result;
  }

  /**
   * Makes a stored game a member of {@code collectionId} too. Call {@link #commit}.
   *
   * @return false when it already was, or the game is not stored
   */
  public boolean linkGame(int gameId, int collectionId) {
    if (!collectionNames.containsKey(collectionId)) {
      throw new IllegalArgumentException("Unknown collection " + collectionId);
    }
    GameEntry e = games.get(gameId);
    return e != null && link(e, collectionId);
  }

  private boolean link(GameEntry e, int collectionId) {
    if (!e.collections.add(collectionId)) return false;
    pendingLinks.add(new Link(e.id, collectionId));
    dirtyGames = true;
    generation++;
    return true;
  }

  // ---------------------------------------------------------------- what is known of a game

  /** What is known of a game, or null when it is not here. */
  public GameMetadata metadata(int gameId) {
    GameEntry e = games.get(gameId);
    return e == null ? null : e.metadata;
  }

  /** Corrects what is known of a game; its record stays as it came. Call {@link #commit}. */
  public void describe(int gameId, GameMetadata metadata) {
    GameEntry e = games.get(gameId);
    if (e == null || e.metadata.equals(metadata)) return;
    e.metadata = metadata;
    dirtyGames = true;
    generation++;
  }

  /** Takes games out of every collection. */
  public void removeGames(java.util.Collection<Integer> ids) throws IOException {
    for (Integer id : ids) {
      GameEntry g = games.remove(id);
      if (g != null) byFingerprint.remove(g.fingerprint);
    }
    generation++;
    dirtyGames = true;
    commit();
  }

  /** The same game came again: what only the other copy says of it stays known. */
  private void knownFrom(GameEntry e, GameMetadata other) {
    GameMetadata m = e.metadata.filledFrom(other);
    LocalDate today = LocalDate.now();
    if (GameDates.day(m.date(), GameDates.Order.YMD, today) == null
        && GameDates.day(other.date(), GameDates.Order.YMD, today) != null) {
      m = m.withDate(other.date());
    }
    // a file saved from Fox: now its account is known, and where to look for more
    if (!m.source().startsWith(FOX) && other.source().startsWith(FOX)) {
      m = m.withSource(other.source());
    }
    if (!m.equals(e.metadata)) describe(e.id, m);
  }

  /** Looks for the days of games that came in without one in the names of their files. */
  private void findDates() throws IOException {
    LocalDate today = LocalDate.now();
    List<GameEntry> open = new ArrayList<>();
    List<String> names = new ArrayList<>();
    for (GameEntry g : games.values()) {
      String source = g.metadata.source();
      if (source.startsWith(FOX)) continue;
      String date = g.metadata.date();
      if (GameDates.isPlain(date)) continue;
      open.add(g);
      names.add(source);
    }
    GameDates.Order order = GameDates.order(names, today, GameDates.country());
    for (GameEntry g : open) {
      String date = GameDates.of(g.metadata.date(), g.metadata.source(), order, today, null);
      describe(g.id, g.metadata.withDate(date));
    }
    datesVersion = DATES_VERSION;
    if (!Files.exists(dir.resolve(LIBRARY))) return; // nothing to write about yet
    commit();
  }

  // ---------------------------------------------------------------- import

  /** Adds an indexed game to the pending batch (or links a duplicate). Call {@link #commit}. */
  public AddResult addGame(SgfGameIndexer.IndexedGame game, int collectionId) {
    if (!collectionNames.containsKey(collectionId)) {
      throw new IllegalArgumentException("Unknown collection " + collectionId);
    }
    Integer existing = byFingerprint.get(game.fingerprint);
    if (existing != null) {
      GameEntry e = games.get(existing);
      if (e.recordOffset < 0
          && game.record != null
          && !game.record.isEmpty()
          && !pendingIds.contains(existing)) {
        // imported before records were kept: the same file again brings the record along
        pendingFills.putIfAbsent(existing, game.record);
      }
      knownFrom(e, game.metadata);
      return link(e, collectionId) ? AddResult.DUPLICATE_LINKED : AddResult.DUPLICATE;
    }
    int id = nextGameId++;
    Set<Integer> colls = new LinkedHashSet<>();
    colls.add(collectionId);
    games.put(
        id,
        new GameEntry(
            id, game.fingerprint, colls, game.metadata, game.mainLineMoves, game.prefixDigest));
    pendingRecords.add(game.record);
    byFingerprint.put(game.fingerprint, id);
    pendingGames.add(game);
    pendingIds.add(id);
    lastAddedId = id;
    dirtyGames = true;
    generation++;
    return AddResult.ADDED;
  }

  /** Writes pending games as a new index segment, then the games file and the library. */
  public void commit() throws IOException {
    checkOwn();
    if (!pendingFills.isEmpty() && pendingGames.isEmpty()) appendRecords();
    if (!pendingGames.isEmpty()) {
      appendRecords();
      segments.add(writeSegment(buildSegment()));
      pendingGames.clear();
      pendingIds.clear();
      pendingRecords.clear();
    }
    if (segments.size() > MERGE_THRESHOLD) {
      Segment merged = writeSegment(mergeSegments());
      List<Segment> old = new ArrayList<>(segments);
      segments.clear();
      segments.add(merged);
      writeAll();
      for (Segment s : old) discard(s.name);
      return;
    }
    writeAll();
  }

  private void writeAll() throws IOException {
    pendingLinks.clear();
    if (dirtyGames || gamesFile == null) {
      String previous = gamesFile;
      String next = "games-" + (nextFileNumber++) + ".jsonl";
      writeGames(dir.resolve(next));
      gamesFile = next; // only now: a library naming a file that is not there never opens again
      writeLibrary();
      if (previous != null) discard(previous);
      dirtyGames = false;
    } else {
      writeLibrary();
    }
  }

  /** Deletes a file nothing names any more; one that is held open goes at a later start. */
  private void discard(String name) {
    try {
      Files.deleteIfExists(dir.resolve(name));
    } catch (IOException e) {
      LOGGER.info("Old opening index file {} stays for now: {}", name, e.toString());
    }
  }

  /** Id given to the game most recently added by {@link #addGame}. */
  public int lastAddedId() {
    return lastAddedId;
  }

  /**
   * Removes games whose main line is the same as an earlier game's, whatever their player names,
   * dates or file names: identical move sequences produce identical index records, so games are
   * compared by a 128-bit digest of their main-line records (mirrored or rotated copies of the same
   * record match too). Games under {@code minMoves} moves are left alone, unless the same two
   * people played them. The fullest copy is kept, joins the collections of the removed copies and
   * is known by what was said of the earliest. Pending games must be committed first.
   *
   * @return the ids of the removed games, each with that of the copy that was kept
   */
  public Map<Integer, Integer> removeDuplicateGames(int minMoves) throws IOException {
    if (!pendingGames.isEmpty()) throw new IllegalStateException("commit pending games first");
    long[] h1 = new long[nextGameId];
    long[] h2 = new long[nextGameId];
    int[] count = new int[nextGameId];
    Map<Integer, PositionKey> ends = new HashMap<>(); // of the shorter games
    for (Segment s : segments) {
      for (int i = 0; i < s.size(); i++) {
        int g = s.game[i];
        if (g >= nextGameId || (s.flags[i] & SgfGameIndexer.FLAG_VARIATION) != 0) continue;
        long v = s.hi[i] * 0x9E3779B97F4A7C15L ^ s.lo[i] ^ ((long) s.move[i] << 8 | s.flags[i]);
        h1[g] += mix(v);
        h2[g] += mix(v ^ 0xD1B54A32D192ED03L);
        count[g]++;
        if (s.move[i] != CanonicalPosition.END) continue;
        GameEntry e = games.get(g);
        if (e != null && e.moves >= MIN_SURE_MOVES && e.moves < minMoves) {
          ends.put(g, new PositionKey(s.hi[i], s.lo[i]));
        }
      }
    }
    // Group games that share their first 100 moves, or (for games indexed before that digest
    // existed) their whole main line; keep the longest record of each group.
    Map<String, Integer> byPrefix = new HashMap<>();
    Map<String, Integer> byLine = new HashMap<>();
    Map<Integer, Integer> parent = new HashMap<>();
    for (GameEntry g : games.values()) {
      if (count[g.id] == 0) continue;
      String line = h1[g.id] + ":" + h2[g.id] + ":" + count[g.id];
      if (g.moves < minMoves) {
        String names = players(g.metadata);
        if (g.moves < MIN_SURE_MOVES || names.isEmpty()) continue;
        line += ":" + names;
      }
      parent.put(g.id, g.id);
      if (!g.prefix.isEmpty()) union(parent, g.id, byPrefix.putIfAbsent(g.prefix, g.id));
      union(parent, g.id, byLine.putIfAbsent(line, g.id));
    }
    for (Map.Entry<Integer, PositionKey> end : ends.entrySet()) {
      // only one of them: two games that both go on from here are two games
      GameEntry full = null;
      for (GameEntry e : goingOn(games.get(end.getKey()), end.getValue())) {
        if (full == null || better(e, full)) full = e;
      }
      if (full == null) continue;
      parent.putIfAbsent(end.getKey(), end.getKey());
      parent.putIfAbsent(full.id, full.id);
      union(parent, end.getKey(), full.id);
    }
    Map<Integer, Integer> keepOfGroup = new HashMap<>();
    for (Integer id : parent.keySet()) {
      int root = find(parent, id);
      Integer kept = keepOfGroup.get(root);
      if (kept == null || better(games.get(id), games.get(kept))) keepOfGroup.put(root, id);
    }
    Map<Integer, Integer> removed = new LinkedHashMap<>();
    List<Integer> newestFirst = new ArrayList<>(parent.keySet());
    newestFirst.sort(Comparator.reverseOrder());
    for (Integer id : newestFirst) {
      int keepId = keepOfGroup.get(find(parent, id));
      if (keepId == id) continue;
      GameEntry g = games.remove(id);
      GameEntry keep = games.get(keepId);
      keep.collections.addAll(g.collections);
      if (keep.recordOffset < 0 && g.recordOffset >= 0) {
        // the kept game was indexed before records were stored: it takes the copy's record
        keep.recordOffset = g.recordOffset;
        keep.recordLength = g.recordLength;
      }
      GameMetadata other = g.metadata;
      if (id < keepId) {
        // the fuller record came later: what was said of the game before, which the user may have
        // corrected and which the player's book names it by, stays
        other = keep.metadata;
        keep.metadata = g.metadata;
      }
      knownFrom(keep, other);
      byFingerprint.remove(g.fingerprint);
      removed.put(id, keepId);
    }
    if (!removed.isEmpty() || dedupVersion < DEDUP_VERSION) {
      dedupVersion = DEDUP_VERSION;
      if (!removed.isEmpty()) {
        generation++;
        dirtyGames = true;
      }
      commit();
    }
    return removed;
  }

  /**
   * The games that go on from the end of {@code begun}: a game that was saved while it was played
   * and again when it was over came in twice, for the first time without its end.
   */
  private List<GameEntry> goingOn(GameEntry begun, PositionKey end) {
    List<GameEntry> full = new ArrayList<>();
    for (Segment s : segments) {
      for (int i = s.lowerBound(end.hi(), end.lo()); i < s.size(); i++) {
        if (s.hi[i] != end.hi() || s.lo[i] != end.lo()) break;
        if ((s.flags[i] & SgfGameIndexer.FLAG_VARIATION) != 0) continue;
        GameEntry e = games.get(s.game[i]);
        if (e != null && e.moves > begun.moves && goesOn(begun.metadata, e.metadata)) full.add(e);
      }
    }
    return full;
  }

  /** Whether nothing said of a game that broke off speaks against another being the whole of it. */
  private static boolean goesOn(GameMetadata begun, GameMetadata full) {
    LocalDate today = LocalDate.now();
    LocalDate day = GameDates.day(begun.date(), GameDates.Order.YMD, today);
    LocalDate then = GameDates.day(full.date(), GameDates.Order.YMD, today);
    boolean sameBlack = begun.blackPlayer().equalsIgnoreCase(full.blackPlayer());
    boolean sameWhite = begun.whitePlayer().equalsIgnoreCase(full.whitePlayer());
    boolean known =
        sameBlack && !begun.blackPlayer().isEmpty()
            || sameWhite && !begun.whitePlayer().isEmpty()
            || day != null && day.equals(then);
    return known
        && (sameBlack || begun.blackPlayer().isEmpty() || full.blackPlayer().isEmpty())
        && (sameWhite || begun.whitePlayer().isEmpty() || full.whitePlayer().isEmpty())
        && (day == null || then == null || day.equals(then))
        && (begun.result().isEmpty() || begun.result().equalsIgnoreCase(full.result()));
  }

  /** The two names, "" unless there are both. */
  private static String players(GameMetadata m) {
    if (m.blackPlayer().isEmpty() || m.whitePlayer().isEmpty()) return "";
    return (m.blackPlayer() + "\n" + m.whitePlayer()).toLowerCase(Locale.ROOT);
  }

  private static void union(Map<Integer, Integer> parent, int a, Integer b) {
    if (b == null) return;
    int ra = find(parent, a);
    int rb = find(parent, b);
    if (ra != rb) parent.put(Math.max(ra, rb), Math.min(ra, rb));
  }

  private static int find(Map<Integer, Integer> parent, int a) {
    int r = a;
    while (parent.get(r) != r) r = parent.get(r);
    parent.put(a, r);
    return r;
  }

  /** The longer record wins; on equal length the earlier import. */
  private static boolean better(GameEntry a, GameEntry b) {
    return a.moves != b.moves ? a.moves > b.moves : a.id < b.id;
  }

  private static long mix(long z) {
    z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
    z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
    return z ^ (z >>> 31);
  }

  /** Abandons games added, and games put into collections, since the last commit. */
  public void rollback() {
    for (Link link : pendingLinks) {
      GameEntry e = games.get(link.game());
      if (e != null) e.collections.remove(link.collection());
    }
    pendingLinks.clear();
    for (Integer id : pendingIds) {
      GameEntry e = games.remove(id);
      if (e != null) byFingerprint.remove(e.fingerprint);
    }
    pendingGames.clear();
    pendingIds.clear();
    pendingRecords.clear();
    pendingFills.clear();
    generation++;
  }

  // ---------------------------------------------------------------- query

  /** Statistics for a canonical position, restricted to games accepted by {@code filter}. */
  public OpeningStats query(PositionKey key, OpeningFilter filter, boolean includeVariations) {
    BitSet allowed = allowedGames(filter);
    int gamesReaching = 0;
    int ended = 0;
    int raw = 0;
    Map<Integer, int[]> perMove = new HashMap<>(); // move -> {games, raw}
    Set<Integer> distinctGames = new HashSet<>();
    Set<Long> gameMovePairs = new HashSet<>();
    for (Segment s : segments) {
      for (int i = s.lowerBound(key.hi(), key.lo()); i < s.size(); i++) {
        if (s.hi[i] != key.hi() || s.lo[i] != key.lo()) break;
        int g = s.game[i];
        if (!allowed.get(g)) continue;
        int flags = s.flags[i];
        boolean variation = (flags & SgfGameIndexer.FLAG_VARIATION) != 0;
        if (variation && !includeVariations) continue;
        int move = s.move[i];
        raw++;
        int[] counts = perMove.computeIfAbsent(move, k -> new int[2]);
        counts[1]++;
        if (!includeVariations) {
          if ((flags & SgfGameIndexer.FLAG_FIRST) != 0) {
            gamesReaching++;
            counts[0]++;
          }
        } else {
          distinctGames.add(g);
          if (gameMovePairs.add(((long) g << 20) | (move & 0xFFFFF))) counts[0]++;
        }
      }
    }
    if (includeVariations) gamesReaching = distinctGames.size();
    List<OpeningStats.MoveStat> moves = new ArrayList<>();
    for (Map.Entry<Integer, int[]> e : perMove.entrySet()) {
      if (e.getKey() == CanonicalPosition.END) {
        ended = e.getValue()[0];
        continue;
      }
      moves.add(new OpeningStats.MoveStat(e.getKey(), e.getValue()[0], e.getValue()[1]));
    }
    moves.sort(
        Comparator.comparingInt(OpeningStats.MoveStat::games)
            .thenComparingInt(OpeningStats.MoveStat::rawOccurrences)
            .reversed()
            .thenComparingInt(OpeningStats.MoveStat::canonicalMove));
    // A move seen only in repeats of the position (never at a game's first occurrence) keeps a raw
    // count but 0 games; it stays in the list so raw counts add up.
    return new OpeningStats(key, includeVariations, gamesReaching, ended, raw, List.copyOf(moves));
  }

  /**
   * The games behind one row of {@link #query}: games whose vote at this position is {@code
   * canonicalMove}, counted exactly as the statistics count them (first main-line occurrence, or
   * any line in variation mode). Newest first by date, at most {@code limit}.
   */
  public List<GameRef> gamesPlaying(
      PositionKey key,
      int canonicalMove,
      OpeningFilter filter,
      boolean includeVariations,
      int limit) {
    BitSet allowed = allowedGames(filter);
    Set<Integer> ids = new LinkedHashSet<>();
    for (Segment s : segments) {
      for (int i = s.lowerBound(key.hi(), key.lo()); i < s.size(); i++) {
        if (s.hi[i] != key.hi() || s.lo[i] != key.lo()) break;
        if (!allowed.get(s.game[i]) || s.move[i] != canonicalMove) continue;
        int flags = s.flags[i];
        boolean variation = (flags & SgfGameIndexer.FLAG_VARIATION) != 0;
        boolean counts =
            includeVariations || (!variation && (flags & SgfGameIndexer.FLAG_FIRST) != 0);
        if (counts && games.containsKey(s.game[i])) ids.add(s.game[i]);
      }
    }
    List<GameRef> result = new ArrayList<>();
    for (Integer id : ids) {
      GameEntry e = games.get(id);
      result.add(new GameRef(id, e.metadata, e.recordOffset >= 0));
    }
    result.sort(Comparator.comparing((GameRef r) -> r.metadata().date()).reversed());
    return result.size() > limit ? List.copyOf(result.subList(0, limit)) : result;
  }

  /** A game behind a statistics row: its id, metadata, and whether its record is stored. */
  public record GameRef(int id, GameMetadata metadata, boolean hasRecord) {}

  /** Every game the filter selects, newest first by date. */
  public List<GameRef> games(OpeningFilter filter) {
    List<GameRef> result = new ArrayList<>();
    for (GameEntry e : games.values()) {
      if (filter.accepts(e.collections, e.metadata)) {
        result.add(new GameRef(e.id, e.metadata, e.recordOffset >= 0));
      }
    }
    result.sort(
        Comparator.comparing((GameRef r) -> r.metadata().date())
            .reversed()
            .thenComparing(r -> -r.id()));
    return result;
  }

  /** Values found in the games of the given collections, each with how many games have it. */
  public record Facets(
      Map<String, Integer> players,
      Map<String, Integer> ranks,
      Map<String, Integer> events,
      Map<Integer, Integer> years,
      int games) {}

  /**
   * Players, ranks, events and years in {@code collections} (all when empty), most common first.
   */
  public Facets facets(Set<Integer> collections) {
    Map<String, Integer> players = new HashMap<>();
    Map<String, Integer> ranks = new HashMap<>();
    Map<String, Integer> events = new HashMap<>();
    Map<Integer, Integer> years = new HashMap<>();
    OpeningFilter scope = OpeningFilter.ALL.withCollections(collections);
    int n = 0;
    for (GameEntry g : games.values()) {
      if (!scope.accepts(g.collections, g.metadata)) continue;
      n++;
      GameMetadata m = g.metadata;
      count(players, m.blackPlayer());
      if (!m.whitePlayer().equals(m.blackPlayer())) count(players, m.whitePlayer());
      count(ranks, m.blackRank());
      if (!m.whiteRank().equals(m.blackRank())) count(ranks, m.whiteRank());
      count(events, m.event());
      if (m.year() > 0) years.merge(m.year(), 1, Integer::sum);
    }
    return new Facets(sorted(players), sorted(ranks), sorted(events), sortedYears(years), n);
  }

  private static void count(Map<String, Integer> map, String value) {
    if (value != null && !value.isBlank()) map.merge(value.trim(), 1, Integer::sum);
  }

  private static Map<String, Integer> sorted(Map<String, Integer> map) {
    Map<String, Integer> out = new LinkedHashMap<>();
    map.entrySet().stream()
        .sorted(
            Map.Entry.<String, Integer>comparingByValue()
                .reversed()
                .thenComparing(Map.Entry.comparingByKey()))
        .forEach(e -> out.put(e.getKey(), e.getValue()));
    return out;
  }

  private static Map<Integer, Integer> sortedYears(Map<Integer, Integer> map) {
    Map<Integer, Integer> out = new LinkedHashMap<>();
    map.keySet().stream().sorted(Comparator.reverseOrder()).forEach(y -> out.put(y, map.get(y)));
    return out;
  }

  /** The stored main-line SGF of a game, or null when none was stored (imported before v3). */
  public String record(int gameId) throws IOException {
    GameEntry e = games.get(gameId);
    if (e == null || e.recordOffset < 0) return null;
    try (java.io.RandomAccessFile f =
        new java.io.RandomAccessFile(dir.resolve(RECORDS).toFile(), "r")) {
      byte[] packed = new byte[e.recordLength];
      f.seek(e.recordOffset);
      f.readFully(packed);
      try (InputStream in =
          new java.util.zip.GZIPInputStream(new java.io.ByteArrayInputStream(packed))) {
        return new String(in.readAllBytes(), StandardCharsets.UTF_8);
      }
    }
  }

  /**
   * Appends the pending games' records (and records found for older games) to records.bin and
   * remembers where each one is.
   */
  private void appendRecords() throws IOException {
    Path file = dir.resolve(RECORDS);
    long offset = Files.exists(file) ? Files.size(file) : 0;
    try (OutputStream out =
        new BufferedOutputStream(
            Files.newOutputStream(file, StandardOpenOption.CREATE, StandardOpenOption.APPEND))) {
      List<Integer> ids = new ArrayList<>(pendingIds);
      List<String> texts = new ArrayList<>(pendingRecords);
      while (texts.size() < ids.size()) texts.add(null);
      ids.addAll(pendingFills.keySet());
      texts.addAll(pendingFills.values());
      pendingFills.clear();
      for (int k = 0; k < ids.size(); k++) {
        String text = texts.get(k);
        GameEntry e = games.get(ids.get(k));
        if (text == null || text.isEmpty() || e == null) continue;
        java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
        try (OutputStream gz = new java.util.zip.GZIPOutputStream(buf)) {
          gz.write(text.getBytes(StandardCharsets.UTF_8));
        }
        byte[] packed = buf.toByteArray();
        out.write(packed);
        e.recordOffset = offset;
        e.recordLength = packed.length;
        offset += packed.length;
      }
    }
    sync(file);
    dirtyGames = true;
  }

  /** Metadata of the games reaching a position (any move); capped. */
  public List<GameMetadata> gamesAt(PositionKey key, OpeningFilter filter, int limit) {
    BitSet allowed = allowedGames(filter);
    Set<Integer> ids = new LinkedHashSet<>();
    for (Segment s : segments) {
      for (int i = s.lowerBound(key.hi(), key.lo()); i < s.size() && ids.size() < limit; i++) {
        if (s.hi[i] != key.hi() || s.lo[i] != key.lo()) break;
        if (allowed.get(s.game[i])) ids.add(s.game[i]);
      }
    }
    List<GameMetadata> result = new ArrayList<>();
    for (Integer id : ids) result.add(games.get(id).metadata);
    return result;
  }

  private BitSet allowedGames(OpeningFilter filter) {
    if (filter.equals(cachedFilter) && cachedGeneration == generation) return cachedAllowed;
    BitSet allowed = new BitSet(nextGameId);
    for (GameEntry g : games.values()) {
      if (filter.accepts(g.collections, g.metadata)) allowed.set(g.id);
    }
    cachedFilter = filter;
    cachedGeneration = generation;
    cachedAllowed = allowed;
    return allowed;
  }

  // ---------------------------------------------------------------- segments

  private Segment buildSegment() {
    int total = 0;
    for (SgfGameIndexer.IndexedGame g : pendingGames) total += g.size();
    long[] hi = new long[total];
    long[] lo = new long[total];
    int[] game = new int[total];
    short[] move = new short[total];
    byte[] flags = new byte[total];
    int n = 0;
    for (int k = 0; k < pendingGames.size(); k++) {
      SgfGameIndexer.IndexedGame g = pendingGames.get(k);
      int id = pendingIds.get(k);
      for (int i = 0; i < g.size(); i++, n++) {
        hi[n] = g.keyHi[i];
        lo[n] = g.keyLo[i];
        game[n] = id;
        move[n] = g.moves[i];
        flags[n] = g.flags[i];
      }
    }
    return sorted("seg-" + (nextFileNumber++) + ".bin", hi, lo, game, move, flags);
  }

  private Segment mergeSegments() {
    int total = 0;
    for (Segment s : segments) total += s.size();
    long[] hi = new long[total];
    long[] lo = new long[total];
    int[] game = new int[total];
    short[] move = new short[total];
    byte[] flags = new byte[total];
    int n = 0;
    for (Segment s : segments) {
      for (int i = 0; i < s.size(); i++) {
        if (!games.containsKey(s.game[i])) continue; // drop deleted games
        hi[n] = s.hi[i];
        lo[n] = s.lo[i];
        game[n] = s.game[i];
        move[n] = s.move[i];
        flags[n] = s.flags[i];
        n++;
      }
    }
    return sorted(
        "seg-" + (nextFileNumber++) + ".bin",
        java.util.Arrays.copyOf(hi, n),
        java.util.Arrays.copyOf(lo, n),
        java.util.Arrays.copyOf(game, n),
        java.util.Arrays.copyOf(move, n),
        java.util.Arrays.copyOf(flags, n));
  }

  private static Segment sorted(
      String name, long[] hi, long[] lo, int[] game, short[] move, byte[] flags) {
    int n = game.length;
    int[] order =
        IntStream.range(0, n)
            .boxed()
            .sorted(
                (a, b) -> {
                  int c = PositionKey.compare(hi[a], lo[a], hi[b], lo[b]);
                  return c != 0 ? c : Integer.compare(game[a], game[b]);
                })
            .mapToInt(Integer::intValue)
            .toArray();
    long[] h2 = new long[n];
    long[] l2 = new long[n];
    int[] g2 = new int[n];
    short[] m2 = new short[n];
    byte[] f2 = new byte[n];
    for (int i = 0; i < n; i++) {
      int o = order[i];
      h2[i] = hi[o];
      l2[i] = lo[o];
      g2[i] = game[o];
      m2[i] = move[o];
      f2[i] = flags[o];
    }
    return new Segment(name, h2, l2, g2, m2, f2);
  }

  private Segment writeSegment(Segment s) throws IOException {
    Path target = dir.resolve(s.name);
    Path tmp = dir.resolve(s.name + ".tmp");
    try (OutputStream raw = Files.newOutputStream(tmp);
        DataOutputStream out = new DataOutputStream(new BufferedOutputStream(raw, 1 << 16))) {
      out.writeInt(SEGMENT_MAGIC);
      out.writeInt(SCHEMA);
      out.writeInt(s.size());
      for (int i = 0; i < s.size(); i++) {
        out.writeLong(s.hi[i]);
        out.writeLong(s.lo[i]);
        out.writeInt(s.game[i]);
        out.writeShort(s.move[i]);
        out.writeByte(s.flags[i]);
      }
    }
    sync(tmp);
    move(tmp, target);
    return s;
  }

  private Segment readSegment(String name) throws IOException {
    Path file = dir.resolve(name);
    try (InputStream raw = Files.newInputStream(file);
        DataInputStream in = new DataInputStream(new BufferedInputStream(raw, 1 << 16))) {
      if (in.readInt() != SEGMENT_MAGIC) throw new IOException("Not an index segment: " + name);
      int schema = in.readInt();
      if (schema != SCHEMA) throw new IOException("Unsupported segment schema " + schema);
      int n = in.readInt();
      long expected = 12L + 23L * n;
      if (n < 0 || Files.size(file) != expected) throw new IOException("Truncated segment " + name);
      long[] hi = new long[n];
      long[] lo = new long[n];
      int[] game = new int[n];
      short[] move = new short[n];
      byte[] flags = new byte[n];
      for (int i = 0; i < n; i++) {
        hi[i] = in.readLong();
        lo[i] = in.readLong();
        game[i] = in.readInt();
        move[i] = in.readShort();
        flags[i] = in.readByte();
      }
      return new Segment(name, hi, lo, game, move, flags);
    }
  }

  // ---------------------------------------------------------------- library / games files

  private void load() throws IOException {
    Path library = dir.resolve(LIBRARY);
    knownFile = state(library);
    if (knownFile.isEmpty()) return;
    known = Files.readString(library, StandardCharsets.UTF_8);
    JSONObject o = new JSONObject(known);
    if (o.optInt("schema", 0) != SCHEMA) {
      throw new IOException("Unsupported opening database schema " + o.optInt("schema", 0));
    }
    nextGameId = o.optInt("nextGameId", 1);
    nextCollectionId = o.optInt("nextCollectionId", 1);
    nextFileNumber = o.optInt("nextFileNumber", 1);
    dedupVersion = o.optInt("dedupVersion", 0);
    datesVersion = o.optInt("datesVersion", 0);
    JSONArray colls = o.optJSONArray("collections");
    if (colls != null) {
      for (int i = 0; i < colls.length(); i++) {
        JSONObject c = colls.getJSONObject(i);
        collectionNames.put(c.getInt("id"), c.getString("name"));
      }
    }
    gamesFile = o.optString("games", null);
    if (gamesFile != null && !safeName(gamesFile)) throw new IOException("Bad games file name");
    if (gamesFile != null) readGames(dir.resolve(gamesFile));
    JSONArray segs = o.optJSONArray("segments");
    Set<String> keep = new HashSet<>();
    keep.add(LIBRARY);
    if (gamesFile != null) keep.add(gamesFile);
    if (segs != null) {
      for (int i = 0; i < segs.length(); i++) {
        String name = segs.getString(i);
        if (!safeName(name)) throw new IOException("Bad segment name " + name);
        segments.add(readSegment(name));
        keep.add(name);
      }
    }
    // Remove leftovers of an interrupted write (only files this class creates).
    try (var stream = Files.list(dir)) {
      for (Path p : (Iterable<Path>) stream::iterator) {
        String n = p.getFileName().toString();
        boolean ours =
            n.matches("seg-\\d+\\.bin(\\.tmp)?")
                || n.matches("games-\\d+\\.jsonl(\\.tmp)?")
                || n.equals("library.json.tmp");
        if (ours && !keep.contains(n)) {
          try {
            long age = System.currentTimeMillis() - Files.getLastModifiedTime(p).toMillis();
            if (age < LEFTOVER_MILLIS) continue;
            Files.deleteIfExists(p);
          } catch (IOException e) {
            LOGGER.warn("Could not remove stale opening index file {}", p, e);
          }
        }
      }
    }
  }

  private static boolean safeName(String name) {
    return name.matches("[A-Za-z0-9._-]{1,64}") && !name.contains("..");
  }

  private void readGames(Path file) throws IOException {
    try (BufferedReader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
      String line;
      while ((line = r.readLine()) != null) {
        if (line.isBlank()) continue;
        JSONObject o = new JSONObject(line);
        Set<Integer> colls = new LinkedHashSet<>();
        JSONArray a = o.getJSONArray("c");
        for (int i = 0; i < a.length(); i++) colls.add(a.getInt(i));
        GameEntry e =
            new GameEntry(
                o.getInt("id"),
                o.getString("fp"),
                colls,
                GameMetadata.fromJson(o.getJSONObject("m")),
                o.optInt("n", 0),
                o.optString("p", ""));
        e.recordOffset = o.optLong("ro", -1);
        e.recordLength = o.optInt("rl", 0);
        games.put(e.id, e);
        byFingerprint.put(e.fingerprint, e.id);
      }
    }
  }

  private void writeGames(Path file) throws IOException {
    Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
    try (BufferedWriter w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
      for (GameEntry e : games.values()) {
        JSONObject o = new JSONObject();
        o.put("id", e.id);
        o.put("fp", e.fingerprint);
        o.put("c", new JSONArray(e.collections));
        o.put("n", e.moves);
        if (!e.prefix.isEmpty()) o.put("p", e.prefix);
        if (e.recordOffset >= 0) {
          o.put("ro", e.recordOffset);
          o.put("rl", e.recordLength);
        }
        o.put("m", e.metadata.toJson());
        w.write(o.toString());
        w.write('\n');
      }
    }
    sync(tmp);
    move(tmp, file);
  }

  private void writeLibrary() throws IOException {
    JSONObject o = new JSONObject();
    o.put("schema", SCHEMA);
    o.put("nextGameId", nextGameId);
    o.put("nextCollectionId", nextCollectionId);
    o.put("nextFileNumber", nextFileNumber);
    o.put("dedupVersion", dedupVersion);
    o.put("datesVersion", datesVersion);
    JSONArray colls = new JSONArray();
    for (Map.Entry<Integer, String> e : collectionNames.entrySet()) {
      colls.put(new JSONObject().put("id", e.getKey()).put("name", e.getValue()));
    }
    o.put("collections", colls);
    if (gamesFile != null) o.put("games", gamesFile);
    JSONArray segs = new JSONArray();
    for (Segment s : segments) segs.put(s.name);
    o.put("segments", segs);
    Path tmp = dir.resolve("library.json.tmp");
    String text = o.toString(2);
    Files.writeString(tmp, text, StandardCharsets.UTF_8);
    sync(tmp);
    move(tmp, dir.resolve(LIBRARY));
    known = text;
    knownFile = state(dir.resolve(LIBRARY));
  }

  /**
   * Has the file on the disk before anything names it: after a power cut the new name can be there
   * with nothing behind it.
   */
  static void sync(Path file) {
    try (FileChannel channel = FileChannel.open(file, StandardOpenOption.WRITE)) {
      channel.force(true);
    } catch (IOException e) {
      LOGGER.debug("Could not flush {}", file, e); // some network drives cannot
    }
  }

  private static void move(Path from, Path to) throws IOException {
    try {
      Files.move(from, to, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    } catch (AtomicMoveNotSupportedException e) {
      Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
    }
  }
}
