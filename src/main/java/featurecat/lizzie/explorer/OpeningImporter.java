package featurecat.lizzie.explorer;

import featurecat.lizzie.util.EncodingDetector;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.ToIntFunction;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Imports SGF files and ZIP archives of SGF files into an {@link OpeningDatabase}. ZIP entries are
 * read in memory and never extracted to disk, so archive paths cannot write anywhere. Work is
 * committed every {@link #BATCH_GAMES} games, so a cancelled import keeps what it finished.
 */
public final class OpeningImporter {
  private static final Logger LOGGER = LoggerFactory.getLogger(OpeningImporter.class);
  static final int BATCH_GAMES = 500;
  static final long MAX_SGF_BYTES = 8L * 1024 * 1024;
  static final int MAX_ZIP_ENTRIES = 200_000;
  private static final int MAX_REPORTED_FAILURES = 50;

  /** Files that begin with a dot, as folders are searched as well; see {@link KifuFiles}. */
  private static final Pattern HIDDEN = Pattern.compile("(?:^|[/\\\\])\\.(?!\\.?[/\\\\])");

  /** Progress callback; called on the importing thread. */
  public interface Progress {
    void update(int filesDone, int filesTotal, int gamesAdded, String current);
  }

  /**
   * Outcome of one import.
   *
   * @param ids the games that were not in the library before
   */
  public record Report(
      int filesRead,
      int gamesAdded,
      int duplicates,
      int failedGames,
      boolean cancelled,
      List<String> failures,
      List<Integer> ids) {
    public Report(
        int filesRead,
        int gamesAdded,
        int duplicates,
        int failedGames,
        boolean cancelled,
        List<String> failures) {
      this(filesRead, gamesAdded, duplicates, failedGames, cancelled, failures, List.of());
    }

    /** Whether Fox answered that it knows nobody of a name; else a failure may be the network's. */
    public boolean nobody() {
      return failures.stream().anyMatch(why -> why.endsWith(FoxImport.NO_ACCOUNT));
    }
  }

  /** The library could not be written: going on would only try the same again with every game. */
  static final class NotSaved extends IOException {
    NotSaved(IOException cause) {
      super(cause.getMessage(), cause);
    }
  }

  private final OpeningDatabase db;
  private final int collectionId;
  private final boolean includeVariations;
  private final BooleanSupplier cancelled;
  private final int maxMoves;
  private int added;
  private int duplicates;
  private int failed;
  private int sinceCommit;
  private final List<String> failures = new ArrayList<>();
  private final java.util.Set<Integer> addedIds = new java.util.LinkedHashSet<>();
  private final LocalDate today = LocalDate.now();

  /** How the files at hand write a date. */
  private GameDates.Order order = GameDates.Order.YMD;

  private OpeningImporter(
      OpeningDatabase db,
      int collectionId,
      boolean includeVariations,
      BooleanSupplier cancelled,
      int maxMoves) {
    this.db = db;
    this.collectionId = collectionId;
    this.includeVariations = includeVariations;
    this.cancelled = cancelled;
    this.maxMoves = maxMoves;
  }

  public static Report importFiles(
      OpeningDatabase db,
      List<Path> files,
      int collectionId,
      boolean includeVariations,
      Progress progress,
      BooleanSupplier cancelled)
      throws IOException {
    Map<Path, String> named = KifuFiles.named(files); // folders bring every kifu file under them
    files = List.copyOf(named.keySet());
    OpeningImporter importer =
        new OpeningImporter(db, collectionId, includeVariations, cancelled, 0);
    importer.order = GameDates.order(names(named), importer.today, GameDates.country());
    int done = 0;
    boolean stopped = false;
    try {
      for (Path file : files) {
        if (cancelled.getAsBoolean()) {
          stopped = true;
          break;
        }
        progress.update(done, files.size(), importer.added, file.getFileName().toString());
        String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
        try {
          if (name.endsWith(".zip")) {
            stopped = importer.importZip(file, progress, done, files.size());
          } else {
            if (Files.size(file) > MAX_SGF_BYTES) throw new IOException("file too large");
            importer.importText(
                EncodingDetector.decode(Files.readAllBytes(file)),
                file.getFileName().toString(),
                named.get(file),
                day(Files.getLastModifiedTime(file)));
          }
        } catch (NotSaved e) {
          throw e;
        } catch (IOException | RuntimeException e) {
          importer.fail(file.getFileName().toString(), e);
        }
        done++;
        if (stopped) break;
      }
      importer.finish();
    } catch (IOException | RuntimeException e) {
      db.rollback();
      throw e;
    }
    progress.update(done, files.size(), importer.added, "");
    return importer.report(done, stopped);
  }

  /** Imports records that lie in no file: one that was copied, or the game on the board. */
  public static Report importRecords(
      OpeningDatabase db, List<String> records, String label, int collectionId) throws IOException {
    OpeningImporter importer = new OpeningImporter(db, collectionId, false, () -> false, 0);
    importer.order = GameDates.order(List.of(), importer.today, GameDates.country());
    try {
      for (String record : records) {
        try {
          importer.importText(record, label, "", null);
        } catch (IllegalArgumentException e) {
          importer.fail(label, e);
        }
      }
      importer.finish();
    } catch (IOException | RuntimeException e) {
      db.rollback();
      throw e;
    }
    return importer.report(records.size(), false);
  }

  private static LocalDate day(FileTime time) {
    return LocalDate.ofInstant(time.toInstant(), ZoneId.systemDefault());
  }

  /** The names of all files, those inside archives as well. */
  private static List<String> names(Map<Path, String> files) {
    List<String> names = new ArrayList<>();
    files.forEach(
        (file, name) -> {
          if (!name.toLowerCase(Locale.ROOT).endsWith(".zip")) {
            names.add(name);
            return;
          }
          try (ZipFile zip = new ZipFile(file.toFile(), charset(file))) {
            zip.stream().map(ZipEntry::getName).forEach(names::add);
          } catch (IOException | RuntimeException e) {
            // reading it reports what is wrong
          }
        });
    return names;
  }

  /** Archives made in China often name their files in the encoding of the computer there. */
  private static Charset charset(Path zip) {
    try (ZipFile z = new ZipFile(zip.toFile(), StandardCharsets.UTF_8)) {
      z.stream().forEach(ZipEntry::getName);
      return StandardCharsets.UTF_8;
    } catch (IOException | RuntimeException e) {
      return Charset.forName("GB18030");
    }
  }

  /** One game of a Fox account's list; {@code date} is null when Fox gave none. */
  public record FoxGame(String id, LocalDate date) {}

  /**
   * The answer is on its way, from a source that cannot be waited for, such as the phone's: asking
   * again after {@link #then} gets it.
   */
  public abstract static class Later extends IOException {
    /** Runs {@code again} when the answer is there, or is known not to come. */
    public abstract void then(Runnable again);
  }

  /** Where Fox games come from; the application implements it with its Fox client. */
  public interface FoxSource {
    /** Fox UID of an account name, or "" when no account has that name. */
    String findUid(String accountName) throws IOException;

    /** The name in the records of the account that was looked for as {@code wanted}. */
    default String nick(String wanted, String uid) throws IOException {
      return wanted;
    }

    /** Games of one page, newest first; {@code after} is "0" or the previous page's last id. */
    List<FoxGame> games(String uid, String after) throws IOException;

    /**
     * The record of one game as Fox sends it. Called from several download threads at once, so it
     * must not touch shared state.
     */
    String download(String gameId) throws IOException;

    /** SGF text of a downloaded record; called on the importing thread. */
    String toSgf(String record) throws IOException;

    /**
     * Names of the same player's other accounts that Fox links to this one (see {@link
     * FoxPlayerLookup#linkedAccount}); none by default.
     */
    default List<String> linkedAccounts(String accountName) throws IOException {
      return List.of();
    }
  }

  /**
   * How a Fox import picks and stores games.
   *
   * @param gamesPerAccount newest games taken from each account, counting only games in the dates
   * @param from first day included, or null
   * @param to last day included, or null
   * @param maxMoves moves kept of each game, 0 for whole games
   * @param collectionPerYear store games in "name 2025", "name 2026", … instead of "name"
   * @param downloads records downloaded at the same time
   * @param linkedAccounts also import each account's linked account (the player's other account)
   */
  public record FoxOptions(
      int gamesPerAccount,
      LocalDate from,
      LocalDate to,
      int maxMoves,
      boolean collectionPerYear,
      int downloads,
      boolean linkedAccounts) {
    public FoxOptions {
      gamesPerAccount = Math.max(1, gamesPerAccount);
      maxMoves = Math.max(0, maxMoves);
      downloads = Math.max(1, Math.min(16, downloads));
    }

    public FoxOptions(
        int gamesPerAccount,
        LocalDate from,
        LocalDate to,
        int maxMoves,
        boolean collectionPerYear,
        int downloads) {
      this(gamesPerAccount, from, to, maxMoves, collectionPerYear, downloads, false);
    }
  }

  /**
   * Imports up to {@code options.gamesPerAccount()} of the newest games of each Fox account into
   * the collection {@code collectionName} (or one collection per year). Accounts that do not exist
   * and games that fail to download are reported, never fatal.
   */
  public static Report importFox(
      OpeningDatabase db,
      List<String> accounts,
      String collectionName,
      FoxOptions options,
      FoxSource source,
      Progress progress,
      BooleanSupplier cancelled)
      throws IOException {
    OpeningImporter importer = new OpeningImporter(db, -1, false, cancelled, options.maxMoves());
    return new FoxImport(importer, db, collectionName, options, source, progress, cancelled)
        .run(accounts);
  }

  /** Saves the batch, then removes games whose moves repeat an earlier game. */
  void finish() throws IOException {
    db.commit();
    for (Map.Entry<Integer, Integer> copy :
        db.removeDuplicateGames(OpeningDatabase.MIN_DUPLICATE_MOVES).entrySet()) {
      duplicates++;
      // a fuller record of a game that was here before: that game is not new, and stays
      boolean before = !addedIds.contains(copy.getKey());
      if (addedIds.remove(before ? copy.getValue() : copy.getKey())) added--;
    }
  }

  int added() {
    return added;
  }

  /** Counts a game that was not imported because the same game is already part of the import. */
  void skippedDuplicate() {
    duplicates++;
  }

  Report report(int done, boolean stopped) {
    return new Report(
        done, added, duplicates, failed, stopped, List.copyOf(failures), List.copyOf(addedIds));
  }

  /**
   * @return true when cancelled part-way
   */
  private boolean importZip(Path zip, Progress progress, int done, int total) throws IOException {
    int entries = 0;
    try (ZipInputStream in = new ZipInputStream(Files.newInputStream(zip), charset(zip))) {
      ZipEntry entry;
      while ((entry = in.getNextEntry()) != null) {
        if (cancelled.getAsBoolean()) return true;
        if (++entries > MAX_ZIP_ENTRIES) throw new IOException("too many ZIP entries");
        String entryName = entry.getName();
        if (entry.isDirectory() || !entryName.toLowerCase(Locale.ROOT).endsWith(".sgf")) continue;
        if (HIDDEN.matcher(entryName).find()) continue; // "__MACOSX/._game.sgf" is no kifu
        String label = zip.getFileName() + "!" + entryName;
        try {
          FileTime time = entry.getLastModifiedTime();
          importText(
              EncodingDetector.decode(readLimited(in)),
              label,
              entryName,
              time == null ? null : day(time));
        } catch (NotSaved e) {
          throw e;
        } catch (IOException | RuntimeException e) {
          fail(label, e);
        }
        if (entries % 50 == 0) progress.update(done, total, added, label);
      }
    }
    return false;
  }

  private static byte[] readLimited(InputStream in) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    byte[] buf = new byte[8192];
    long total = 0;
    int n;
    while ((n = in.read(buf)) > 0) {
      total += n;
      if (total > MAX_SGF_BYTES) throw new IOException("entry too large");
      out.write(buf, 0, n);
    }
    return out.toByteArray();
  }

  /**
   * @param path the file's name with its folders, for what the record itself leaves out
   * @param touched the day the file was written, or null
   */
  private void importText(String text, String label, String path, LocalDate touched)
      throws IOException {
    importText(
        text,
        label,
        m -> {
          String date = GameDates.of(m.date(), path, order, today, touched);
          return GameNames.fill(m.withDate(date), path, order, today);
        },
        m -> collectionId);
  }

  /** Indexes every game in {@code text} into the collection {@code collection} picks for it. */
  void importText(String text, String label, ToIntFunction<GameMetadata> collection)
      throws IOException {
    importText(text, label, m -> m, collection);
  }

  private void importText(
      String text,
      String label,
      UnaryOperator<GameMetadata> better,
      ToIntFunction<GameMetadata> collection)
      throws IOException {
    int unread = failed;
    List<SgfReader.Node> roots = SgfReader.parseEach(text, e -> fail(label, e));
    if (roots.isEmpty() && failed == unread) {
      throw new IllegalArgumentException("no SGF game found");
    }
    for (int i = 0; i < roots.size(); i++) {
      String source = roots.size() == 1 ? label : label + "#" + (i + 1);
      try {
        SgfGameIndexer.IndexedGame game =
            SgfGameIndexer.index(roots.get(i), source, includeVariations, maxMoves);
        game = game.describedAs(better.apply(game.metadata));
        switch (db.addGame(game, collection.applyAsInt(game.metadata))) {
          case ADDED:
            added++;
            addedIds.add(db.lastAddedId());
            if (++sinceCommit >= BATCH_GAMES) {
              try {
                db.commit();
              } catch (IOException e) {
                throw new NotSaved(e);
              }
              sinceCommit = 0;
            }
            break;
          default:
            duplicates++;
        }
      } catch (RuntimeException e) {
        fail(source, e);
      }
    }
  }

  void fail(String label, Exception e) {
    failed++;
    LOGGER.info("Opening import skipped {}: {}", label, e.getMessage());
    if (failures.size() < MAX_REPORTED_FAILURES) failures.add(label + ": " + e.getMessage());
  }
}
