package featurecat.lizzie.rating;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class GameStoryTest {
  private static GameRating rating(GameStory story) {
    GameRating.Side side = new GameRating.Side(5, 30, 0.4, 0.5, 2, 0.1);
    return new GameRating("d", 4, 4, 64, "net", side, side, story);
  }

  @Test
  void survivesTheFile() {
    GameStory story =
        GameStory.of(
            new double[] {0.47, 0.5, 0.02, Double.NaN, 1}, new double[] {0, 1.4, Double.NaN, 80});
    GameRating back = GameRating.fromJson(new JSONObject(rating(story).toJson().toString()));
    assertEquals(story, back.story());
    assertEquals(4, back.story().moves());
    assertEquals(0.47, back.story().winrate(true, 0), 1e-9);
    assertEquals(0.98, back.story().winrate(false, 2), 1e-9);
    assertTrue(Double.isNaN(back.story().winrate(true, 3)));
    assertEquals(1.4, back.story().loss(2), 1e-9);
    assertTrue(Double.isNaN(back.story().loss(3)));
    assertEquals(50, back.story().loss(4), 1e-9);
    assertEquals(0.02, back.story().lowest(true), 1e-9);
    assertEquals(0, back.story().lowest(false), 1e-9);
  }

  @Test
  void gamesRatedBeforeHaveNoStory() {
    assertNull(GameRating.fromJson(rating(null).toJson()).story());
  }

  @Test
  void averagesOneSidesMovesInAStretch() {
    double[] losses = new double[60];
    for (int i = 0; i < losses.length; i++) losses[i] = i % 2 == 0 ? 1 : 3;
    GameStory story = GameStory.of(new double[61], losses);
    assertEquals(1, story.averageLoss(true, true, 1, 50), 1e-9);
    assertEquals(3, story.averageLoss(false, true, 1, 50), 1e-9);
    assertEquals(3, story.averageLoss(true, false, 1, 50), 1e-9);
    assertTrue(Double.isNaN(story.averageLoss(true, true, 51, 60)));
  }
}
