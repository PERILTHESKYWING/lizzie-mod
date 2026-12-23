package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.explorer.OpeningDatabase;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PlayerStrengthKifusTest {
  private static PlayerStrengthKifus kifus(Set<Integer> selected) {
    PlayerStrengthKifus kifus =
        new PlayerStrengthKifus(
            selected, key -> key.equals("rating.kifusOne") ? "{0} {1}" : key + " {0}", ids -> {});
    kifus.setCollections(
        List.of(
            new OpeningDatabase.Collection(1, "Club", 43),
            new OpeningDatabase.Collection(2, "Fox", 16)));
    return kifus;
  }

  @Test
  void aGameInTwoCollectionsIsCountedOnce() {
    PlayerStrengthKifus kifus = kifus(Set.of());
    kifus.setCounted(Set.of(), 58);
    assertTrue(kifus.getText().contains(" 58 "), kifus.getText());
    // another choice keeps its own number
    kifus.choose(Set.of(2));
    assertTrue(kifus.getText().contains("Fox 16"), kifus.getText());
  }

  @Test
  void aFreshImportForgetsTheOldNumbers() {
    PlayerStrengthKifus kifus = kifus(Set.of());
    kifus.setCounted(Set.of(), 58);
    kifus.setCollections(List.of(new OpeningDatabase.Collection(1, "Club", 60)));
    assertTrue(kifus.getText().contains(" 60 "), kifus.getText());
  }
}
