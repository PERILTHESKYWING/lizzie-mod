package featurecat.lizzie.gui;

import featurecat.lizzie.util.ModUpdateManifest;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Help → Update mod without the questions, for {@link PhoneHelper}: while Lizzie is closed the
 * newest build is fetched, checked as {@link ModUpdater} checks it, and put into the launcher's
 * config, so Lizzie's next start is that build. A build the user went back from is left alone.
 */
final class QuietModUpdate {
  /** The build the user went back from. */
  static final String SKIP = "mod-update-skip.txt";

  /** Fetches a build and checks it. */
  @FunctionalInterface
  interface Download {
    void to(Path target) throws Exception;
  }

  private final Path work;
  private final Path running;

  /**
   * @param work Lizzie's working directory
   * @param running this process's jar, or null when it is not the packaged app
   */
  QuietModUpdate(Path work, Path running) {
    this.work = work;
    this.running = running;
  }

  /** Looks for a newer build and installs it. Returns whether the next start is another build. */
  boolean run() throws Exception {
    ModUpdateManifest.Build build = ModUpdateManifest.currentBuild();
    if (!build.isPublished()) return false; // somebody's own build stays
    byte[] manifest = ModUpdater.fetchManifest(build);
    ModUpdateManifest.Offer offer =
        ModUpdateManifest.parse(new String(manifest, StandardCharsets.UTF_8));
    if (!ModUpdateManifest.isNewer(build, offer)) return false;
    return install(
        offer, target -> ModUpdater.download(ModUpdateManifest.jarUrl(build), offer, target));
  }

  boolean install(ModUpdateManifest.Offer offer, Download download) throws Exception {
    if (running == null || isSkipped(offer.commit())) return false;
    Path config = ModUpdater.launcherConfig(running);
    if (config == null) return false;
    Path target = running.resolveSibling(ModUpdater.versionedJarName(offer.commit()));
    boolean there = Files.isRegularFile(target) && Files.size(target) == offer.jarSize();
    boolean named = target.getFileName().toString().equals(ModUpdater.configuredJar(config));
    if (there && named) return !target.equals(running);
    download.to(target);
    ModUpdater.repointLauncher(config, running, target);
    ModUpdateNotice.clear();
    ModUpdater.removeOldVersionedJars(running, target);
    return true;
  }

  /** Whether Lizzie's next start is another build than this process. */
  boolean isReplaced() throws IOException {
    Path config = running == null ? null : ModUpdater.launcherConfig(running);
    String named = config == null ? null : ModUpdater.configuredJar(config);
    return named != null
        && !named.equals(running.getFileName().toString())
        && Files.isRegularFile(running.resolveSibling(named));
  }

  /** The build that was put in place does not start: Lizzie's next start is this one again. */
  void undo() throws IOException {
    Path config = running == null ? null : ModUpdater.launcherConfig(running);
    String named = config == null ? null : ModUpdater.configuredJar(config);
    if (named == null || named.equals(running.getFileName().toString())) return;
    ModUpdater.repointLauncher(config, running, running); // and nothing to go back to
    skip(work, named.replaceAll("^lizzie-mod-|\\.jar$", ""));
  }

  /** The user went back from this build, so it does not come by itself again. */
  static void skip(Path work, String commit) throws IOException {
    Files.writeString(work.resolve(SKIP), commit, StandardCharsets.UTF_8);
  }

  private boolean isSkipped(String commit) throws IOException {
    Path file = work.resolve(SKIP);
    if (!Files.exists(file)) return false;
    String skipped = Files.readString(file, StandardCharsets.UTF_8).trim();
    return !skipped.isEmpty() && commit.startsWith(skipped);
  }
}
