package featurecat.lizzie.phone;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PhoneGamesTest {
  @TempDir Path folder;

  private String save(PhoneGames games, String id, String title, String sgf) throws Exception {
    CompletableFuture<String> done = new CompletableFuture<>();
    JSONObject question =
        new JSONObject().put("game", id).put("day", "2026-12-25").put("title", title);
    games.save(question.put("sgf", sgf), done::complete);
    return done.get(20, TimeUnit.SECONDS);
  }

  private List<String> files(Path in) throws Exception {
    try (Stream<Path> files = Files.list(in)) {
      return files.map(f -> f.getFileName().toString()).sorted().toList();
    }
  }

  @Test
  void aGameKeepsOneFileWhileItGoesOn() throws Exception {
    Path in = folder.resolve("phone-games");
    try (PhoneGames games = new PhoneGames(in)) {
      assertNull(save(games, "abcd1", "\u9ed1 vs \u767d", "(;GM[1];B[pd])"));
      assertNull(save(games, "abcd2", "", "(;GM[1])"));
      assertNull(save(games, "abcd1", "Me vs HumanSL 3k", "(;GM[1]C[\u597d];B[pd];W[dp])"));
      assertEquals(
          List.of("2026-12-25 (abcd2).sgf", "2026-12-25 Me vs HumanSL 3k (abcd1).sgf"), files(in));
      byte[] bytes = Files.readAllBytes(in.resolve("2026-12-25 Me vs HumanSL 3k (abcd1).sgf"));
      assertEquals("(;GM[1]C[\u597d];B[pd];W[dp])", new String(bytes, StandardCharsets.UTF_8));
    }
  }

  @Test
  void aNameNeverLeavesTheFolder() {
    assertEquals(
        "2026-12-25 .. .. evil name (abcd1).sgf",
        PhoneGames.fileName("abcd1", "2026-12-25", "../../evil:\nname"));
    assertEquals("x (abcd1).sgf", PhoneGames.fileName("abcd1", "../x", "x"));
    assertTrue(PhoneGames.fileName("abcd1", "", "\u56f2".repeat(300)).length() < 100);
    try (PhoneGames games = new PhoneGames(folder)) {
      for (String id : List.of("", "../a", "ABCDE", "a b c")) {
        assertThrows(IllegalArgumentException.class, () -> save(games, id, "x", "(;GM[1])"), id);
      }
      assertThrows(IllegalArgumentException.class, () -> save(games, "abcd1", "x", "MZ"));
    }
  }

  @Test
  void aFullDiskIsReported() throws Exception {
    Path file = Files.createFile(folder.resolve("in the way"));
    try (PhoneGames games = new PhoneGames(file.resolve("games"))) {
      assertNotNull(save(games, "abcd1", "x", "(;GM[1])"));
    }
  }
}
