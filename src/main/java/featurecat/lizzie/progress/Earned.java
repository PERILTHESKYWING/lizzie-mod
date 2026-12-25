package featurecat.lizzie.progress;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

/** What training earns at the moment it is done, without the games being looked at again. */
public final class Earned {
  private Earned() {}

  /**
   * Enters what is new into the book of whoever trains here; their first training opens it.
   *
   * @param folder where the books are kept
   * @return the achievements and the title reached since the book was last opened
   */
  public static List<Ledger.News> by(Path folder, Training.Log training, LocalDate today) {
    synchronized (Book.LOCK) {
      Book book = Book.mine(folder, today);
      List<Ledger.News> news =
          Bookkeeper.account(
                  book, training.answers(), PlayDays.open(folder).days(), training.zone())
              .news();
      if (!news.isEmpty() || !Files.isRegularFile(book.file())) book.save();
      return news;
    }
  }
}
