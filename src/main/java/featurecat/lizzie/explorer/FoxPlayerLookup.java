package featurecat.lizzie.explorer;

import java.io.IOException;
import java.text.Normalizer;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Finds the Fox account for a player's name. Fox looks names up exactly, and the same name can
 * belong to an amateur's account as well as the professional's: 申眞諝 (as goratings.org writes it) is
 * a small amateur account, while the professional's account is found as 申真谞. So the name is tried
 * as typed and in simplified characters, and an account Fox marks as a professional's wins;
 * otherwise the account found for the name as typed, as before.
 */
public final class FoxPlayerLookup {
  /** A Fox account: its UID, and whether Fox marks it as a professional's. */
  public record Account(String uid, boolean pro) {}

  /** Looks one exact name up on Fox. */
  @FunctionalInterface
  public interface Finder {
    /**
     * @return the account, or null when Fox has none with this name
     */
    Account find(String name) throws IOException;
  }

  private FoxPlayerLookup() {}

  /**
   * The names to ask Fox for: as typed (with look-alike compatibility characters made the usual
   * ones), then in simplified characters when that differs.
   */
  public static List<String> candidates(String name) {
    Set<String> names = new LinkedHashSet<>();
    String typed = name == null ? "" : Normalizer.normalize(name, Normalizer.Form.NFKC).trim();
    if (typed.isEmpty()) return List.of();
    names.add(typed);
    names.add(TraditionalChinese.simplified(typed));
    return List.copyOf(names);
  }

  /**
   * @return the UID of the professional's account for {@code name}, else of the first account
   *     found, else ""
   */
  public static String uid(String name, Finder finder) throws IOException {
    Account first = null;
    for (String candidate : candidates(name)) {
      Account account = finder.find(candidate);
      if (account == null || account.uid() == null || account.uid().isEmpty()) continue;
      if (account.pro()) return account.uid();
      if (first == null) first = account;
    }
    return first == null ? "" : first.uid();
  }
}
