package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.OpeningImporter;
import java.util.List;

/** A server nobody plays on. */
final class NoFox implements OpeningImporter.FoxSource {
  @Override
  public String findUid(String accountName) {
    return "";
  }

  @Override
  public List<OpeningImporter.FoxGame> games(String uid, String after) {
    return List.of();
  }

  @Override
  public String download(String gameId) {
    return "";
  }

  @Override
  public String toSgf(String record) {
    return record;
  }
}
