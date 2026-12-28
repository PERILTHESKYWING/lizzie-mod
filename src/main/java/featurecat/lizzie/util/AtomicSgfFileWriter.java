package featurecat.lizzie.util;

import featurecat.lizzie.logging.SgfObservation;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.UUID;

/** Writes a captured SGF without exposing a truncated destination, even when replacement fails. */
public final class AtomicSgfFileWriter {
  private AtomicSgfFileWriter() {}

  @FunctionalInterface
  interface Replacement {
    void replace(Path staged, Path target) throws IOException;
  }

  public static void write(Path target, String sgf) throws IOException {
    write(
        target,
        sgf,
        (staged, destination) ->
            Files.move(
                staged,
                destination,
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING));
  }

  static void write(Path target, String sgf, Replacement replacement) throws IOException {
    Path destination = target.toAbsolutePath().normalize();
    Path staged = null;
    try {
      // A link stays a link, and a file that may not be written is not replaced either.
      if (Files.exists(destination)) destination = destination.toRealPath();
      boolean replaces = Files.exists(destination);
      if (replaces && !Files.isWritable(destination)) {
        throw new AccessDeniedException(destination.toString());
      }
      // Not createTempFile: its files are for this user only, and so the saved game would be.
      staged = destination.resolveSibling(".lizzie-sgf-" + UUID.randomUUID() + ".tmp");
      try (FileChannel channel =
          FileChannel.open(staged, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
        ByteBuffer bytes = StandardCharsets.UTF_8.encode(sgf);
        while (bytes.hasRemaining()) channel.write(bytes);
        channel.force(true);
      }
      if (replaces && Files.getFileStore(destination).supportsFileAttributeView("posix")) {
        Files.setPosixFilePermissions(staged, Files.getPosixFilePermissions(destination));
      }
      // Do not fall back to a delete/copy or non-atomic replace: a failed save must retain
      // the original. Unsupported filesystems report a normal save failure instead.
      replacement.replace(staged, destination);
      SgfObservation.record("save", "ok", destination.toString(), null);
    } catch (IOException | RuntimeException failure) {
      SgfObservation.record("save", "failed", destination.toString(), failure);
      throw failure;
    } finally {
      if (staged != null) Files.deleteIfExists(staged);
    }
  }
}
