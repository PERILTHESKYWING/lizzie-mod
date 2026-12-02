package featurecat.lizzie.explorer;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

/** goratings.org's ranking pages, recorded 2026-12-02 (a few rows kept). */
class GoRatingsTest {
  private static String page(String name) throws IOException {
    try (InputStream in = GoRatingsTest.class.getResourceAsStream("/goratings/" + name)) {
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  @Test
  void readsRankNamesCountryAndEloFromBothPages() throws IOException {
    List<GoRatings.Player> players = GoRatings.parse(page("zh-top.html"), page("en-top.html"));
    assertEquals(5, players.size());
    assertEquals(new GoRatings.Player(1, "1313", "申眞諝", "Shin Jinseo", "kr", 3906), players.get(0));
    assertEquals(new GoRatings.Player(2, "1399", "许嘉阳", "Xu Jiayang", "cn", 3752), players.get(1));
    assertEquals("tw", players.get(2).country());
    // Missing from the English page: no English name, the rest still read.
    assertEquals(new GoRatings.Player(50, "1197", "羅 玄", "", "kr", 3512), players.get(4));
  }

  @Test
  void accountNamesDropNotesAndSpaces() throws IOException {
    List<GoRatings.Player> players = GoRatings.parse(page("zh-top.html"), page("en-top.html"));
    assertEquals("李志賢", players.get(3).accountName());
    assertEquals("Lee Jihyun (m)", players.get(3).englishName());
    assertEquals("羅玄", players.get(4).accountName());
    assertEquals("申眞諝", players.get(0).accountName());
  }

  @Test
  void aPageWithoutTheTableHasNoPlayers() {
    assertEquals(List.of(), GoRatings.parse("<html>maintenance</html>", null));
  }
}
