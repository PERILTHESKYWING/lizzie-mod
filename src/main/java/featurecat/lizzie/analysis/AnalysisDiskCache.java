package featurecat.lizzie.analysis;

import featurecat.lizzie.Config;
import featurecat.lizzie.logging.LogCategories;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryList;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.rules.Stone;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.zip.CRC32;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Analysis results kept on disk by position, so a game opened again shows its winrate graph and
 * candidates at once instead of being analysed again.
 *
 * <p>A position is the stones on the board, the side to move and the last {@link #HISTORY_MOVES}
 * moves (KataGo's network looks at them, and they cover ko), within a namespace of board size,
 * komi, rules and network: a result is only reused for the same komi, rules and network. The value
 * is the analysis text LizzieYzy saves in SGF files.
 *
 * <p>All results live in one append-only file of compressed records; an index from position to
 * record is read once. When the file grows past its limit the newest half is kept. Not thread-safe:
 * one owner thread calls it.
 */
public final class AnalysisDiskCache {
  private static final Logger LOG = LoggerFactory.getLogger(LogCategories.ENGINE);
  static final int HISTORY_MOVES = 8;
  static final byte[] MAGIC = "LZAC1\n".getBytes(StandardCharsets.US_ASCII);
  public static final long DEFAULT_MAX_BYTES = 128L * 1024 * 1024;
  private static final int MAX_RECORD_BYTES = 1 << 20;

  /** A position within its namespace, as 128 bits of a SHA-256. */
  public record Key(long high, long low) {}

  private record Entry(long offset, int length, int crc) {}

  private final Path file;
  private final long maxBytes;
  private Map<Key, Entry> index;

  public AnalysisDiskCache(Path file, long maxBytes) {
    this.file = file;
    this.maxBytes = maxBytes;
  }

  /** The namespace for results of {@code network} at this komi and these rules. */
  public static String namespace(double komi, String rulesSignature, String network) {
    return "v2|" + komi + "|" + rulesSignature + "|" + network;
  }

  /**
   * Where a game's results from one network are kept: the namespace of its positions, the name the
   * board's engine writes on its results, and its network, by which the results of the analysis
   * engine (lightning, whole-game and quick analysis) are known. Only those are stored there.
   */
  public record Scope(String namespace, String engineName, String network) {
    public Scope(String namespace, String engineName) {
      this(namespace, engineName, null);
    }

    public boolean covers(BoardData data) {
      return engineName.equals(data.engineName) || data.isFoundBy(network);
    }
  }

  /**
   * The scope of {@code history}'s results from {@code engine}, or null while no engine is loaded.
   * The rules are the game's own (from its file or chosen for it) and the rule settings; the rules
   * KataGo reports are left out because that report can come late or not at all when a game is
   * opened at start-up, which would make the same game look different on another day.
   */
  public static Scope scopeFor(BoardHistoryList history, Leelaz engine, Config config) {
    if (engine == null || !engine.isLoaded()) return null;
    String network = network(engine);
    if (history == null || history.getGameInfo() == null || network == null) return null;
    String engineName = engine.bestMovesEnginename == null ? "" : engine.bestMovesEnginename;
    String rules = gameRules(history) + "|" + ruleSettings(config);
    return new Scope(
        namespace(history.getGameInfo().getKomi(), rules, network + "|" + engineName),
        engineName,
        network);
  }

  static String gameRules(BoardHistoryList history) {
    BoardHistoryList.SessionRulesTarget rules = history.captureSessionRules();
    return rules.kind() + rules.parsedRules().map(r -> ":" + r.toGtpArgument()).orElse("");
  }

  static String ruleSettings(Config config) {
    if (config == null) return "";
    return config.analysisUseCurrentRules
        + ","
        + config.analysisSpecificRules
        + ","
        + config.autoLoadKataRules
        + ","
        + config.kataRules;
  }

  /** The network file named by the engine's command, or the command when it names none. */
  static String network(Leelaz engine) {
    return network(engine == null ? null : engine.engineCommand());
  }

  /** The network of an analysis engine that borrows {@code shared} or runs {@code command}. */
  static String network(Leelaz shared, boolean remote, String command) {
    if (shared != null) return network(shared);
    return remote ? null : network(command);
  }

  private static String network(String command) {
    if (command == null || command.isBlank()) return null;
    String weight = Leelaz.extractWeightShortName(command);
    return weight == null || weight.isBlank() ? command.trim() : weight;
  }

  /** The key of the position after {@code node}, or null when it has no board. */
  public static Key key(BoardHistoryNode node, String namespace) {
    BoardData data = node == null ? null : node.getData();
    if (data == null || data.stones == null) return null;
    MessageDigest sha = sha256();
    sha.update(namespace.getBytes(StandardCharsets.UTF_8));
    sha.update((byte) 0);
    sha.update(ByteBuffer.allocate(4).putInt(data.stones.length).array());
    byte[] board = new byte[data.stones.length + 1];
    for (int i = 0; i < data.stones.length; i++) board[i] = stoneByte(data.stones[i]);
    board[data.stones.length] = (byte) (data.blackToPlay ? 1 : 2);
    sha.update(board);
    BoardHistoryNode step = node;
    ByteBuffer moves = ByteBuffer.allocate(HISTORY_MOVES * 9);
    for (int i = 0; i < HISTORY_MOVES && step != null; i++) {
      BoardData move = step.getData();
      Optional<BoardHistoryNode> previous = step.previous();
      if (previous.isEmpty()) break;
      Optional<int[]> point = move.lastMove == null ? Optional.empty() : move.lastMove;
      moves.put(stoneByte(move.lastMoveColor));
      moves.putInt(point.map(p -> p[0]).orElse(-1));
      moves.putInt(point.map(p -> p[1]).orElse(-1));
      step = previous.get();
    }
    sha.update(moves.array(), 0, moves.position());
    ByteBuffer digest = ByteBuffer.wrap(sha.digest());
    return new Key(digest.getLong(), digest.getLong());
  }

  private static byte stoneByte(Stone stone) {
    if (stone == null) return 0;
    if (stone.isBlack()) return 1;
    if (stone.isWhite()) return 2;
    return 0;
  }

  private static MessageDigest sha256() {
    try {
      return MessageDigest.getInstance("SHA-256");
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  /** Whether the index has been read, so lookups do not touch more than their own records. */
  public boolean isOpen() {
    return index != null;
  }

  /** Reads the index; a damaged tail (a cut-off write) is dropped. */
  public void open() {
    if (index != null) return;
    index = new HashMap<>();
    if (!Files.isRegularFile(file)) return;
    long validEnd = MAGIC.length;
    try (DataInputStream in =
        new DataInputStream(new BufferedInputStream(Files.newInputStream(file), 1 << 16))) {
      byte[] magic = new byte[MAGIC.length];
      in.readFully(magic);
      if (!java.util.Arrays.equals(magic, MAGIC)) {
        LOG.info("analysis cache has an unknown format, starting a new one");
        Files.delete(file);
        return;
      }
      long offset = MAGIC.length;
      while (true) {
        Key key;
        int crc;
        int length;
        try {
          key = new Key(in.readLong(), in.readLong());
          crc = in.readInt();
          length = in.readInt();
        } catch (EOFException end) {
          break;
        }
        if (length < 0 || length > MAX_RECORD_BYTES) break;
        in.skipNBytes(length);
        long recordStart = offset;
        offset += 24 + length;
        index.put(key, new Entry(recordStart, length, crc));
        validEnd = offset;
      }
    } catch (EOFException cutOff) {
      // the last record was cut off; it is dropped below
    } catch (IOException e) {
      LOG.info("analysis cache could not be read", e);
      index = new HashMap<>();
      return;
    }
    long end = validEnd;
    try {
      if (Files.size(file) > end) {
        try (RandomAccessFile raf = new RandomAccessFile(file.toFile(), "rw")) {
          raf.setLength(end);
        }
        index.values().removeIf(e -> e.offset + 24 + e.length > end);
      }
    } catch (IOException e) {
      LOG.info("analysis cache tail could not be trimmed", e);
    }
  }

  public int size() {
    open();
    return index.size();
  }

  /** The stored analysis of each key that has one. */
  public Map<Key, String> getAll(Collection<Key> keys) {
    open();
    Map<Key, String> found = new LinkedHashMap<>();
    if (index.isEmpty() || keys.isEmpty()) return found;
    try (RandomAccessFile raf = new RandomAccessFile(file.toFile(), "r")) {
      for (Key key : keys) {
        Entry entry = index.get(key);
        if (entry == null || found.containsKey(key)) continue;
        byte[] packed = new byte[entry.length];
        raf.seek(entry.offset + 24);
        raf.readFully(packed);
        String payload = inflate(packed);
        if (payload != null && crc(payload) == entry.crc) found.put(key, payload);
      }
    } catch (IOException e) {
      LOG.info("analysis cache lookup failed", e);
    }
    return found;
  }

  /** The keys whose stored analysis is another one than in {@code analyses}. */
  private List<Key> differing(Map<Key, String> analyses) {
    List<Key> keys = new ArrayList<>();
    for (Map.Entry<Key, String> analysis : analyses.entrySet()) {
      Entry stored = index.get(analysis.getKey());
      if (stored != null && analysis.getValue() != null && stored.crc != crc(analysis.getValue()))
        keys.add(analysis.getKey());
    }
    return keys;
  }

  /** The playouts in a payload's first line, "engine winrate playouts ..."; 0 when it has none. */
  private static int playouts(String payload) {
    if (payload == null) return 0;
    String[] header = payload.split("\\s+", 4);
    try {
      return header.length < 3 ? 0 : Integer.parseInt(header[2]);
    } catch (NumberFormatException e) {
      return 0;
    }
  }

  /**
   * Stores the analyses; one that is already stored unchanged, or with more playouts, is not
   * written again.
   */
  public int putAll(Map<Key, String> analyses) {
    open();
    Map<Key, String> known = getAll(differing(analyses));
    ByteArrayOutputStream records = new ByteArrayOutputStream();
    DataOutputStream out = new DataOutputStream(records);
    List<Map.Entry<Key, Entry>> added = new ArrayList<>();
    try {
      long offset = Files.isRegularFile(file) ? Files.size(file) : 0;
      if (offset == 0) offset = MAGIC.length;
      for (Map.Entry<Key, String> analysis : analyses.entrySet()) {
        String payload = analysis.getValue();
        if (payload == null || payload.isEmpty()) continue;
        int crc = crc(payload);
        Entry existing = index.get(analysis.getKey());
        if (existing != null
            && (existing.crc == crc || playouts(known.get(analysis.getKey())) > playouts(payload)))
          continue;
        byte[] packed = deflate(payload);
        if (packed.length > MAX_RECORD_BYTES) continue;
        long start = offset + records.size();
        out.writeLong(analysis.getKey().high());
        out.writeLong(analysis.getKey().low());
        out.writeInt(crc);
        out.writeInt(packed.length);
        out.write(packed);
        added.add(Map.entry(analysis.getKey(), new Entry(start, packed.length, crc)));
      }
      if (added.isEmpty()) return 0;
      Files.createDirectories(file.toAbsolutePath().getParent());
      boolean fresh = !Files.isRegularFile(file) || Files.size(file) == 0;
      try (OutputStream stream =
          Files.newOutputStream(file, StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
        if (fresh) stream.write(MAGIC);
        records.writeTo(stream);
      }
      for (Map.Entry<Key, Entry> entry : added) index.put(entry.getKey(), entry.getValue());
      if (Files.size(file) > maxBytes) compact();
      return added.size();
    } catch (IOException e) {
      LOG.info("analysis cache could not be written", e);
      index = null;
      return 0;
    }
  }

  /** Rewrites the file with the newest records that fit in half the limit. */
  void compact() throws IOException {
    List<Map.Entry<Key, Entry>> newestFirst = new ArrayList<>(index.entrySet());
    newestFirst.sort((a, b) -> Long.compare(b.getValue().offset, a.getValue().offset));
    long budget = maxBytes / 2;
    List<Map.Entry<Key, Entry>> kept = new ArrayList<>();
    for (Map.Entry<Key, Entry> entry : newestFirst) {
      budget -= 24 + entry.getValue().length;
      if (budget < 0) break;
      kept.add(entry);
    }
    kept.sort((a, b) -> Long.compare(a.getValue().offset, b.getValue().offset));
    Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
    Map<Key, Entry> rewritten = new HashMap<>();
    try (RandomAccessFile in = new RandomAccessFile(file.toFile(), "r");
        DataOutputStream out =
            new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(tmp), 1 << 16))) {
      out.write(MAGIC);
      long offset = MAGIC.length;
      for (Map.Entry<Key, Entry> entry : kept) {
        Entry old = entry.getValue();
        byte[] record = new byte[24 + old.length];
        in.seek(old.offset);
        in.readFully(record);
        out.write(record);
        rewritten.put(entry.getKey(), new Entry(offset, old.length, old.crc));
        offset += record.length;
      }
    }
    Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
    index = rewritten;
    LOG.info("analysis cache compacted to {} positions", rewritten.size());
  }

  private static int crc(String payload) {
    CRC32 crc = new CRC32();
    crc.update(payload.getBytes(StandardCharsets.UTF_8));
    return (int) crc.getValue();
  }

  private static byte[] deflate(String payload) {
    Deflater deflater = new Deflater(Deflater.BEST_SPEED);
    try {
      deflater.setInput(payload.getBytes(StandardCharsets.UTF_8));
      deflater.finish();
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      byte[] buffer = new byte[4096];
      while (!deflater.finished()) out.write(buffer, 0, deflater.deflate(buffer));
      return out.toByteArray();
    } finally {
      deflater.end();
    }
  }

  private static String inflate(byte[] packed) {
    Inflater inflater = new Inflater();
    try {
      inflater.setInput(packed);
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      byte[] buffer = new byte[8192];
      while (!inflater.finished()) {
        int n = inflater.inflate(buffer);
        if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) return null;
        out.write(buffer, 0, n);
        if (out.size() > 8 * MAX_RECORD_BYTES) return null;
      }
      return out.toString(StandardCharsets.UTF_8);
    } catch (DataFormatException e) {
      return null;
    } finally {
      inflater.end();
    }
  }
}
