package featurecat.lizzie.study;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;

/** Sees positions through the eyes of a rank or an era, with KataGo's human network. */
public final class HumanLens {
  private final StudyEngine engine;
  private final HumanViewStore store;

  /** Done once the store has read its file, which happens off the asking thread. */
  private CompletableFuture<Void> loaded;

  /**
   * @param file where views are kept between runs, or null to keep them only while the app runs
   */
  public HumanLens(StudyEngine engine, Path file) {
    this.engine = engine;
    this.store = new HumanViewStore(file);
  }

  /** What players of {@code profile} (such as "rank_3d" or "proyear_1990") play here. */
  public CompletableFuture<HumanView> view(
      StudyQuery position, String profile, StudyEngine.Job job) {
    return loaded().thenCompose(ready -> ask(position, profile, job));
  }

  private synchronized CompletableFuture<Void> loaded() {
    if (loaded == null) loaded = CompletableFuture.runAsync(store::load);
    return loaded;
  }

  private CompletableFuture<HumanView> ask(
      StudyQuery position, String profile, StudyEngine.Job job) {
    String key = key(position, profile);
    HumanView known = store.get(key);
    if (known != null) return CompletableFuture.completedFuture(known);
    StudyQuery query =
        position
            .visits(1)
            .human(profile)
            .setting("ignorePreRootHistory", false)
            .setting("rootNumSymmetriesToSample", 2);
    return engine
        .ask(query, job)
        .thenApply(
            answer -> {
              if (answer.human().length == 0) throw new NoHumanNetwork();
              HumanView view =
                  HumanView.of(answer.human(), position.width(), position.height());
              store.put(key, view);
              return view;
            });
  }

  /** The engine runs without the human network, so there is nothing to compare with. */
  public static final class NoHumanNetwork extends IllegalStateException {
    public NoHumanNetwork() {
      super("KataGo runs without its human network");
    }
  }

  static String key(StudyQuery position, String profile) {
    try {
      String text = profile + new TreeMap<>(position.json().toMap());
      byte[] hash =
          MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(hash, 0, 12);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
