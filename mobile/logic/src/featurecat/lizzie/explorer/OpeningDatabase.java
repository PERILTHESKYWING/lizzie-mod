package featurecat.lizzie.explorer;

/** The phone's stand-in: it has no library of games yet, only the names of its parts. */
public final class OpeningDatabase {
  private OpeningDatabase() {}

  public record GameRef(int id, GameMetadata metadata, boolean hasRecord) {}
}
