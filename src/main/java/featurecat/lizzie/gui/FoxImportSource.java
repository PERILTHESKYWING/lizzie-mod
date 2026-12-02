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

/**
 * The application's Fox clients behind the opening explorer's {@link OpeningImporter.FoxSource}:
 * {@link GetFoxRequest} for accounts and game lists, {@link FoxRecordFetcher} for the records.
 */
final class FoxImportSource implements OpeningImporter.FoxSource {
  private GetFoxRequest client;
  private FoxRecordFetcher records;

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
    try {
      return FoxPlayerLookup.uid(
          accountName,
          name -> {
            GetFoxRequest.FoxUser user = client().findUser(name);
            return user == null ? null : new FoxPlayerLookup.Account(user.uid(), user.pro());
          });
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
