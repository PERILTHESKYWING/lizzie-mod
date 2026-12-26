package org.teavm.classlib.java.util.concurrent;

import java.util.concurrent.TimeUnit;

public interface TScheduledExecutorService extends TExecutorService {
  TScheduledFuture<?> schedule(Runnable task, long time, TimeUnit unit);

  TScheduledFuture<?> scheduleWithFixedDelay(Runnable task, long first, long gap, TimeUnit unit);
}
