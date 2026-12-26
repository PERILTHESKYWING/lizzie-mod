package org.teavm.classlib.java.util.concurrent;

import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;

public interface TExecutorService extends Executor, AutoCloseable {
  void shutdown();

  List<Runnable> shutdownNow();

  boolean isShutdown();

  boolean awaitTermination(long time, TimeUnit unit) throws InterruptedException;

  @Override
  default void close() {
    shutdown();
  }
}
