package featurecat.lizzie.phone;

import featurecat.lizzie.logging.LogCategories;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BiConsumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The numbers of Fox's players by their names, which a page on the phone cannot ask Fox for. */
public final class PhonePlayers implements AutoCloseable {
  private static final Logger LOG = LoggerFactory.getLogger(LogCategories.REMOTE);
  private static final int LONGEST_NAME = 60;

  /** Where the numbers come from: "" for a name nobody has. */
  @FunctionalInterface
  public interface Fox {
    String uid(String name) throws IOException;
  }

  private final Fox fox;
  private final ExecutorService asker =
      Executors.newSingleThreadExecutor(
          r -> {
            Thread thread = new Thread(r, "phone-players");
            thread.setDaemon(true);
            return thread;
          });

  public PhonePlayers(Fox fox) {
    this.fox = fox;
  }

  /** {@code done} hears the number, "" when nobody has the name, or null and what went wrong. */
  void find(String name, BiConsumer<String, String> done) {
    String wanted = name.strip();
    if (wanted.isEmpty() || wanted.length() > LONGEST_NAME) {
      throw new IllegalArgumentException("name");
    }
    asker.execute(
        () -> {
          String uid = null;
          String problem = null;
          try {
            uid = fox.uid(wanted);
          } catch (IOException | RuntimeException e) {
            LOG.info("Fox did not say who the phone's player is: {}", e.toString());
            problem = String.valueOf(e.getMessage());
          }
          done.accept(problem != null ? null : uid == null ? "" : uid, problem);
        });
  }

  @Override
  public void close() {
    asker.shutdownNow();
  }
}
