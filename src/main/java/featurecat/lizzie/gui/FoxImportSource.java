package featurecat.lizzie.gui;

import featurecat.lizzie.analysis.FoxRecordFetcher;
import featurecat.lizzie.analysis.GetFoxRequest;
import featurecat.lizzie.explorer.FoxPlayerLookup;
import featurecat.lizzie.explorer.OpeningImporter;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The application's Fox clients behind the opening explorer's {@link OpeningImporter.FoxSource}:
 * {@link GetFoxRequest} for accounts and game lists, {@link FoxRecordFetcher} for the records.
 */
final class FoxImportSource implements OpeningImporter.FoxSource {
  private GetFoxRequest client;
  private FoxRecordFetcher records;
  private final Map<String, FoxPlayerLookup.Account> accounts = new ConcurrentHashMap<>();

  /** What Fox calls the accounts, by their UIDs. */
  private final Map<String, String> names = new ConcurrentHashMap<>();

  FoxImportSource() {}

  /** For tests: asks {@code client} about accounts and lists. */
  FoxImportSource(GetFoxRequest client) {
    this.client = client;
  }

  private synchronized GetFoxRequest client() throws IOException {
    if (client == null) client = records().accountClient();
    return client;
  }

  private synchronized FoxRecordFetcher records() throws IOException {
    if (records == null) records = new FoxRecordFetcher();
    return records;
  }

  /** Prefers a professional's account, also for names in traditional characters. */
  @Override
  public String findUid(String accountName) throws IOException {
    FoxPlayerLookup.Account account = account(accountName);
    return account == null ? "" : account.uid();
  }

  /** Fox may have found the account under the name in simplified characters. */
  @Override
  public String nick(String wanted, String uid) {
    return names.getOrDefault(uid, wanted);
  }

  @Override
  public List<String> linkedAccounts(String accountName) throws IOException {
    String linked = FoxPlayerLookup.linkedAccount(account(accountName), this::lookUp);
    return linked.isEmpty() ? List.of() : List.of(linked);
  }

  private FoxPlayerLookup.Account account(String accountName) throws IOException {
    String key = accountName == null ? "" : accountName.trim();
    FoxPlayerLookup.Account known = accounts.get(key);
    if (known != null) return known;
    FoxPlayerLookup.Account account = FoxPlayerLookup.find(key, this::lookUp);
    if (account != null) accounts.put(key, account);
    return account;
  }

  /** One exact-name lookup on Fox. */
  private FoxPlayerLookup.Account lookUp(String name) throws IOException {
    try {
      GetFoxRequest.FoxUser user = client().findUser(name);
      if (user != null && user.uid() != null && !user.username().isBlank()) {
        names.put(user.uid(), user.username().trim());
      }
      return user == null
          ? null
          : new FoxPlayerLookup.Account(
              user.uid(), user.pro(), user.guarantor(), user.guarantorUid());
    } catch (RuntimeException e) {
      throw new IOException(e.getMessage(), e);
    }
  }

  @Override
  public List<OpeningImporter.FoxGame> games(String uid, String after) throws IOException {
    try {
      List<OpeningImporter.FoxGame> games = new ArrayList<>();
      for (GetFoxRequest.ListedGame game : client().gameList(uid, after)) {
        games.add(new OpeningImporter.FoxGame(game.chessId(), date(game.startTime())));
      }
      return games;
    } catch (RuntimeException e) {
      throw new IOException(e.getMessage(), e);
    }
  }

  @Override
  public String download(String gameId) throws IOException {
    return records().download(gameId);
  }

  @Override
  public String toSgf(String record) throws IOException {
    try {
      String sgf = FoxRecordFetcher.clean(record);
      if (sgf == null || sgf.isBlank()) throw new IOException("Fox returned no game record");
      return sgf;
    } catch (RuntimeException e) {
      throw new IOException(e.getMessage(), e);
    }
  }

  /** The day of Fox's "2026-11-02 11:39:56", or null. */
  static LocalDate date(String startTime) {
    if (startTime == null || startTime.length() < 10) return null;
    try {
      return LocalDate.parse(startTime.substring(0, 10));
    } catch (DateTimeParseException e) {
      return null;
    }
  }
}
