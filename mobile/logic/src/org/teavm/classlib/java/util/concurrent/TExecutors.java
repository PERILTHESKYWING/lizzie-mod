package org.teavm.classlib.java.util.concurrent;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.teavm.jso.browser.Window;

/** A page has one thread, so work for another one waits until this one has a moment. */
public final class TExecutors {
  private TExecutors() {}

  public static TExecutorService newSingleThreadExecutor(TThreadFactory threads) {
    return new Later();
  }

  public static TExecutorService newFixedThreadPool(int size, TThreadFactory threads) {
    return new Later();
  }

  public static TScheduledExecutorService newSingleThreadScheduledExecutor(TThreadFactory threads) {
    return new Later();
  }

  static final class Later implements TScheduledExecutorService {
    private final Deque<Runnable> tasks = new ArrayDeque<>();
    private boolean waiting;
    private boolean closed;

    @Override
    public void execute(Runnable task) {
      if (closed) return;
      tasks.add(task);
      if (waiting) return;
      waiting = true;
      Window.setTimeout(this::next, 0);
    }

    private void next() {
      Runnable task = tasks.poll();
      waiting = !tasks.isEmpty();
      if (waiting) Window.setTimeout(this::next, 0);
      if (task != null) task.run();
    }

    @Override
    public TScheduledFuture<?> schedule(Runnable task, long time, TimeUnit unit) {
      int id = Window.setTimeout(() -> execute(task), (int) unit.toMillis(time));
      return interrupt -> {
        Window.clearTimeout(id);
        return true;
      };
    }

    @Override
    public TScheduledFuture<?> scheduleWithFixedDelay(
        Runnable task, long first, long gap, TimeUnit unit) {
      int[] id = new int[1];
      Runnable[] again = new Runnable[1];
      again[0] =
          () -> {
            execute(task);
            id[0] = Window.setTimeout(again[0]::run, (int) unit.toMillis(gap));
          };
      id[0] = Window.setTimeout(again[0]::run, (int) unit.toMillis(first));
      return interrupt -> {
        Window.clearTimeout(id[0]);
        return true;
      };
    }

    @Override
    public void shutdown() {
      closed = true;
    }

    @Override
    public List<Runnable> shutdownNow() {
      closed = true;
      List<Runnable> left = List.copyOf(tasks);
      tasks.clear();
      return left;
    }

    @Override
    public boolean isShutdown() {
      return closed;
    }

    @Override
    public boolean awaitTermination(long time, TimeUnit unit) {
      return true;
    }
  }
}
