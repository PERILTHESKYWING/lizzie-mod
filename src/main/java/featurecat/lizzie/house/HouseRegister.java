package featurecat.lizzie.house;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Which house the player belongs to. Somebody between two houses would change with every few games
 * that come in, so the first one stays until the games clearly speak against it, and as long as two
 * of them fit, the player may choose.
 */
public final class HouseRegister {
  private static final Logger LOG = LoggerFactory.getLogger(HouseRegister.class);
  static final String FILE = "houses.txt";

  private final Path file;

  /** The house of every id the player went by. */
  private final Map<String, House> homes = new LinkedHashMap<>();

  private HouseRegister(Path file) {
    this.file = file;
  }

  public static HouseRegister open(Path folder) {
    HouseRegister r = new HouseRegister(folder.resolve(FILE));
    if (!Files.isRegularFile(r.file)) return r;
    try {
      for (String line : Files.readString(r.file, StandardCharsets.UTF_8).split("[\\r\\n]+")) {
        String[] parts = line.split(" ", 2);
        for (House house : House.values()) {
          if (parts.length == 2 && house.name().equals(parts[0])) r.homes.put(parts[1], house);
        }
      }
    } catch (IOException e) {
      LOG.warn("Could not read {}", r.file, e);
    }
    return r;
  }

  /**
   * The same with the player in the house they belong to.
   *
   * @param others the names the player went by before they were joined to this one
   */
  public Houses settle(Houses found, List<String> others) {
    Houses.Member me = found.member(found.me());
    if (me == null) return found;
    House kept = homes.get(me.id());
    for (String other : others) if (kept == null) kept = homes.get(other);
    boolean stays = kept != null && me.sorting().fits(kept);
    House home = stays ? kept : me.sorting().house();
    if (home != homes.get(me.id())) join(me.id(), home);
    return found.with(home);
  }

  /** The player goes to a house. */
  public void join(String player, House house) {
    homes.put(player, house);
    StringBuilder all = new StringBuilder();
    homes.forEach((id, home) -> all.append(home.name()).append(' ').append(id).append('\n'));
    try {
      Files.createDirectories(file.getParent());
      Path tmp = file.resolveSibling(FILE + ".tmp");
      Files.writeString(tmp, all, StandardCharsets.UTF_8);
      Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
    } catch (IOException e) {
      LOG.warn("Could not save {}", file, e);
    }
  }
}
