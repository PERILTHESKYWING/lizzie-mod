package featurecat.lizzie.gui;

import featurecat.lizzie.progress.Ledger;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Looks after every answer in training whether it earned something, away from the event thread. */
final class Earnings {
  private static final Logger LOG = LoggerFactory.getLogger(Earnings.class);

  private final Supplier<List<Ledger.News>> look;
  private final Executor worker;
  private final Executor post;
  private final Consumer<List<Ledger.News>> tell;
  private final AtomicBoolean asked = new AtomicBoolean();

  /**
   * @param look works out what is new and notes it, on {@code worker}
   * @param post brings {@code tell} to the event thread
   */
  Earnings(
      Supplier<List<Ledger.News>> look,
      Executor worker,
      Executor post,
      Consumer<List<Ledger.News>> tell) {
    this.look = look;
    this.worker = worker;
    this.post = post;
    this.tell = tell;
  }

  /** Something was trained; answers that come while a look is waiting are part of that look. */
  void trained() {
    if (!asked.compareAndSet(false, true)) return;
    worker.execute(
        () -> {
          asked.set(false);
          try {
            List<Ledger.News> news = look.get();
            if (!news.isEmpty()) post.execute(() -> tell.accept(news));
          } catch (RuntimeException e) {
            LOG.warn("Could not work out what the training earned", e);
          }
        });
  }
}
