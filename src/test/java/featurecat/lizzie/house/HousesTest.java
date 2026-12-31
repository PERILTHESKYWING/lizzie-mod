package featurecat.lizzie.house;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class HousesTest {
  private static final List<Sorting.Stand> WAY = List.of(new Sorting.Stand(-1, 0.5, 20000));

  private static Houses.Member member(String id, double reach, double height) {
    return new Houses.Member(
        id,
        id.toUpperCase(),
        new Sorting(reach, height, 0.25, 180, WAY, List.of(new Sorting.Stand(0.1, 0, 1))));
  }

  @Test
  void thePhoneSeesWhatTheComputerSees() {
    Houses all =
        new Houses("me", 180, List.of(member("me", 0.2, 1.5), member("ann", -2.25, 0.125)));
    Houses there = Houses.open(new JSONObject(all.pack().toString()));
    assertEquals(all.member("me"), there.member("me"));
    assertEquals(180, there.games());
    Houses.Member ann = there.member("ann");
    assertEquals(House.FIRE, ann.house());
    assertTrue(ann.sorting().way().isEmpty(), "only the player's own way is sent");
  }

  @Test
  void aHouseHasItsMembers() {
    Houses all =
        new Houses("", 0, List.of(member("a", 0, 2), member("b", 0, -2), member("c", 1, 3)));
    assertEquals(List.of("a", "c"), all.of(House.FOREST).stream().map(Houses.Member::id).toList());
    assertTrue(all.of(House.WIND).isEmpty());
  }
}
