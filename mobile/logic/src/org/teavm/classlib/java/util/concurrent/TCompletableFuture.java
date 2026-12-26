package org.teavm.classlib.java.util.concurrent;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import org.teavm.jso.browser.Window;

/**
 * {@code java.util.concurrent.CompletableFuture} for the phone, which TeaVM does not have: the part
 * Lizzie's training logic uses, on the one thread a web page has. A failure is passed on wrapped in
 * a {@link TCompletionException}, as Java does.
 */
public class TCompletableFuture<T> implements TCompletionStage<T> {
  private boolean done;
  private T value;
  private Throwable failure;
  private List<Runnable> waiting = new ArrayList<>();

  public static <U> TCompletableFuture<U> completedFuture(U value) {
    TCompletableFuture<U> future = new TCompletableFuture<>();
    future.complete(value);
    return future;
  }

  public static <U> TCompletableFuture<U> failedFuture(Throwable failure) {
    TCompletableFuture<U> future = new TCompletableFuture<>();
    future.completeExceptionally(failure);
    return future;
  }

  /** What another thread would do waits until the page has painted. */
  private static final Executor SOON = task -> Window.setTimeout(task::run, 32);

  public static TCompletableFuture<Void> runAsync(Runnable task) {
    return runAsync(task, SOON);
  }

  public static TCompletableFuture<Void> runAsync(Runnable task, Executor executor) {
    return supplyAsync(
        () -> {
          task.run();
          return null;
        },
        executor);
  }

  public static Executor delayedExecutor(long time, TimeUnit unit) {
    return task -> Window.setTimeout(task::run, (int) unit.toMillis(time));
  }

  public static <U> TCompletableFuture<U> supplyAsync(Supplier<U> task) {
    return supplyAsync(task, SOON);
  }

  public static <U> TCompletableFuture<U> supplyAsync(Supplier<U> task, Executor executor) {
    TCompletableFuture<U> future = new TCompletableFuture<>();
    executor.execute(
        () -> {
          try {
            future.complete(task.get());
          } catch (Throwable e) {
            future.completeExceptionally(wrapped(e));
          }
        });
    return future;
  }

  public static TCompletableFuture<Void> allOf(TCompletableFuture<?>... futures) {
    TCompletableFuture<Void> all = new TCompletableFuture<>();
    int[] left = {futures.length};
    Throwable[] first = {null};
    if (left[0] == 0) all.complete(null);
    for (TCompletableFuture<?> future : futures) {
      future.whenDone(
          () -> {
            if (future.failure != null && first[0] == null) first[0] = future.failure;
            if (--left[0] > 0) return;
            if (first[0] == null) all.complete(null);
            else all.completeExceptionally(wrapped(first[0]));
          });
    }
    return all;
  }

  private static Throwable wrapped(Throwable failure) {
    return failure instanceof TCompletionException ? failure : new TCompletionException(failure);
  }

  private void whenDone(Runnable then) {
    if (done) then.run();
    else waiting.add(then);
  }

  private boolean settle(T result, Throwable problem) {
    if (done) return false;
    done = true;
    value = result;
    failure = problem;
    List<Runnable> all = waiting;
    waiting = null;
    for (Runnable then : all) then.run();
    return true;
  }

  public boolean complete(T result) {
    return settle(result, null);
  }

  public boolean completeExceptionally(Throwable problem) {
    return settle(null, problem);
  }

  public boolean cancel(boolean interrupt) {
    return settle(null, new CancellationException()) || isCancelled();
  }

  public boolean isDone() {
    return done;
  }

  public boolean isCancelled() {
    return failure instanceof CancellationException;
  }

  public boolean isCompletedExceptionally() {
    return failure != null;
  }

  public T getNow(T missing) {
    return done ? join() : missing;
  }

  /** The result of a future that is done; nobody can wait on the page's only thread. */
  public T join() {
    if (!done) throw new IllegalStateException("not there yet");
    if (failure == null) return value;
    if (failure instanceof CancellationException c) throw c;
    throw (TCompletionException) wrapped(failure);
  }

  public T get() {
    return join();
  }

  /** Nothing waits for ever on one thread, so there is nothing to give up on. */
  public TCompletableFuture<T> orTimeout(long time, TimeUnit unit) {
    Window.setTimeout(
        () -> completeExceptionally(new TimeoutException()), (int) unit.toMillis(time));
    return this;
  }

  private interface Step<U> {
    void run(TCompletableFuture<U> next) throws Throwable;
  }

  private <U> TCompletableFuture<U> then(Step<U> step) {
    TCompletableFuture<U> next = new TCompletableFuture<>();
    whenDone(
        () -> {
          try {
            step.run(next);
          } catch (Throwable e) {
            next.completeExceptionally(wrapped(e));
          }
        });
    return next;
  }

  private <U> TCompletableFuture<U> onSuccess(Step<U> step) {
    return then(
        next -> {
          if (failure != null) next.completeExceptionally(wrapped(failure));
          else step.run(next);
        });
  }

  public <U> TCompletableFuture<U> thenApply(Function<? super T, ? extends U> change) {
    return onSuccess(next -> next.complete(change.apply(value)));
  }

  public <U> TCompletableFuture<U> thenApplyAsync(Function<? super T, ? extends U> change) {
    return thenApply(change);
  }

  public <U> TCompletableFuture<U> thenApplyAsync(
      Function<? super T, ? extends U> change, Executor executor) {
    return thenCompose(result -> supplyAsync(() -> change.apply(result), executor));
  }

  public <U> TCompletableFuture<U> thenComposeAsync(
      Function<? super T, ? extends TCompletableFuture<U>> change, Executor executor) {
    return this.<TCompletableFuture<U>>thenApplyAsync(change, executor).thenCompose(inner -> inner);
  }

  public TCompletableFuture<Void> thenAccept(Consumer<? super T> use) {
    return onSuccess(
        next -> {
          use.accept(value);
          next.complete(null);
        });
  }

  public TCompletableFuture<Void> thenRun(Runnable run) {
    return thenAccept(value -> run.run());
  }

  public <U> TCompletableFuture<U> thenCompose(
      Function<? super T, ? extends TCompletableFuture<U>> change) {
    return onSuccess(
        next -> {
          TCompletableFuture<U> inner = change.apply(value);
          inner.whenDone(
              () -> {
                if (inner.failure == null) next.complete(inner.value);
                else next.completeExceptionally(wrapped(inner.failure));
              });
        });
  }

  public <U, V> TCompletableFuture<V> thenCombine(
      TCompletionStage<? extends U> other, BiFunction<? super T, ? super U, ? extends V> both) {
    return thenCompose(
        mine -> other.toCompletableFuture().<V>thenApply(theirs -> both.apply(mine, theirs)));
  }

  @Override
  public TCompletableFuture<T> toCompletableFuture() {
    return this;
  }

  public TCompletableFuture<T> whenComplete(BiConsumer<? super T, ? super Throwable> use) {
    return then(
        next -> {
          use.accept(value, failure);
          if (failure == null) next.complete(value);
          else next.completeExceptionally(wrapped(failure));
        });
  }

  public <U> TCompletableFuture<U> handle(BiFunction<? super T, Throwable, ? extends U> change) {
    return then(next -> next.complete(change.apply(value, failure)));
  }

  public TCompletableFuture<T> exceptionally(Function<Throwable, ? extends T> change) {
    return then(next -> next.complete(failure == null ? value : change.apply(failure)));
  }
}
