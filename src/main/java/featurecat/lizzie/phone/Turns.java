package featurecat.lizzie.phone;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * Whose turn it is to answer the user's phone on this computer: Lizzie's while a window of it is
 * open, otherwise its helper's, which has no window. The phone's code, its port and everything it
 * reads and writes are there once, so it is never both. Each says what it is with a lock on a file
 * in one folder. The system lets go of a lock when a process ends, however it ends, so nobody waits
 * for one that crashed; Windows may take a moment for it, so whoever needs a turn asks again.
 */
public final class Turns implements AutoCloseable {
  /** The folder in Lizzie's working directory; the helper keeps its log there, too. */
  public static final String FOLDER = "phone-helper";

  private final Path folder;
  private FileLock window;
  private FileLock phone;
  private FileLock helper;

  /**
   * @param folder where the files are; it is made when somebody first says something
   */
  public Turns(Path folder) {
    this.folder = folder;
  }

  /** This process has a window of Lizzie from now on. Several may. */
  public synchronized boolean openWindow() throws IOException {
    if (window == null) window = lock("window", true);
    return window != null;
  }

  /** Whether Lizzie has a window open; for the helper, which has none itself. */
  public synchronized boolean isWindowOpen() throws IOException {
    FileLock alone = lock("window", false);
    if (alone == null) return true;
    release(alone);
    return false;
  }

  /** Becomes the one that answers the phone; false while another process still does. */
  public synchronized boolean takePhone() throws IOException {
    if (phone == null) phone = lock("phone", false);
    return phone != null;
  }

  public synchronized void leavePhone() throws IOException {
    release(phone);
    phone = null;
  }

  /** Becomes the only helper; false while there is one. */
  public synchronized boolean beHelper() throws IOException {
    if (helper == null) helper = lock("helper", false);
    return helper != null;
  }

  /** Makes room for the next helper. */
  public synchronized void leaveHelper() throws IOException {
    release(helper);
    helper = null;
  }

  /** Whether another process is the helper. */
  public synchronized boolean isHelperThere() throws IOException {
    if (helper != null) return false;
    FileLock free = lock("helper", false);
    if (free == null) return true;
    release(free);
    return false;
  }

  /** Has the helper end instead of waiting, as its files are about to be replaced. */
  public void endHelper() throws IOException {
    if (Files.isDirectory(folder)) Files.writeString(folder.resolve("end"), "");
  }

  /** The helper may be there again. */
  public void welcomeHelper() throws IOException {
    Files.deleteIfExists(folder.resolve("end"));
  }

  /** Whether the helper has to end. */
  public boolean isHelperUnwanted() {
    return Files.exists(folder.resolve("end"));
  }

  private FileLock lock(String name, boolean shared) throws IOException {
    Files.createDirectories(folder);
    FileChannel file =
        FileChannel.open(
            folder.resolve(name + ".lock"),
            StandardOpenOption.CREATE,
            StandardOpenOption.READ,
            StandardOpenOption.WRITE);
    FileLock lock = null;
    try {
      lock = file.tryLock(0, 1, shared);
    } catch (OverlappingFileLockException held) {
      // by this very process, as in tests; that is as good as by another
    } finally {
      if (lock == null) file.close();
    }
    return lock;
  }

  private static void release(FileLock lock) throws IOException {
    if (lock != null) lock.acquiredBy().close();
  }

  @Override
  public synchronized void close() throws IOException {
    release(window);
    window = null;
    leavePhone();
    leaveHelper();
  }
}
