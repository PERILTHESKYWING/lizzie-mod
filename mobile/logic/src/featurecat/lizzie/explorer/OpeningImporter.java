package featurecat.lizzie.explorer;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;

/** The phone's stand-in: where Fox games come from, as the desktop's importer names it. */
public final class OpeningImporter {
  private OpeningImporter() {}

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

  public interface FoxSource {
    String findUid(String accountName) throws IOException;

    String nick(String wanted, String uid) throws IOException;

    List<FoxGame> games(String uid, String after) throws IOException;

    String download(String gameId) throws IOException;

    String toSgf(String record) throws IOException;
  }
}
