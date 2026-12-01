package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.gui.YikeApiClient.YikeLiveGame;
import featurecat.lizzie.gui.YikeApiClient.YikeLivePage;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class YikeLiveFeedTest {
  private static YikeLivePage page(long since, int firstId, int count) {
    List<YikeLiveGame> games = new ArrayList<>();
    for (int i = 0; i < count; i++) {
      games.add(YikeLiveGame.fromJson(new JSONObject().put("Id", firstId - i).put("Status", 3)));
    }
    return new YikeLivePage(since, games);
  }

  private static List<Integer> ids(YikeLiveFeed feed) {
    List<Integer> ids = new ArrayList<>();
    for (YikeLiveGame game : feed.games()) ids.add(game.getId());
    return ids;
  }

  @Test
  void pagesFollowEachOtherWithTheSinceOfTheFirstPage() {
    YikeLiveFeed feed = new YikeLiveFeed();
    YikeLiveFeed.Request first = feed.start("1", true);
    assertEquals(new YikeLiveFeed.Request("1", 1, 0, true), first);
    assertTrue(feed.apply(first, page(199500, 199500, 20)));
    assertTrue(feed.canLoadMore());

    YikeLiveFeed.Request second = feed.start("1", false);
    assertEquals(new YikeLiveFeed.Request("1", 2, 199500, false), second);
    assertTrue(feed.apply(second, page(199500, 199480, 7)));
    assertEquals(27, feed.games().size());
    assertFalse(feed.canLoadMore(), "a short page is the last one");
  }

  @Test
  void theNextPageIsNotAskedForAgainBeforeTheReplyHasBeenApplied() {
    YikeLiveFeed feed = new YikeLiveFeed();
    YikeLiveFeed.Request first = feed.start("1", true);
    feed.apply(first, page(199500, 199500, 20));
    YikeLiveFeed.Request second = feed.start("1", false);

    // The worker has finished but its done() has not run on the event thread yet.
    assertTrue(feed.isLoading());
    assertFalse(feed.canLoadMore(), "scrolling now would ask for page 2 a second time");

    feed.apply(second, page(199500, 199480, 20));
    assertTrue(feed.canLoadMore());
    assertEquals(3, feed.start("1", false).page());
  }

  @Test
  void aReplyReplacedByANewerRequestIsIgnored() {
    YikeLiveFeed feed = new YikeLiveFeed();
    YikeLiveFeed.Request first = feed.start("1", true);
    feed.apply(first, page(199500, 199500, 20));
    YikeLiveFeed.Request more = feed.start("1", false);
    YikeLiveFeed.Request refresh = feed.start("1", true);

    assertFalse(feed.apply(more, page(199500, 199480, 20)));
    assertTrue(feed.apply(refresh, page(199510, 199510, 20)));
    assertEquals(20, feed.games().size());
    assertEquals(199510, feed.games().get(0).getId());
    assertEquals(2, feed.start("1", false).page());
  }

  @Test
  void switchingCategoryDropsTheOldGamesEvenWhenTheNewOnesFailToLoad() {
    YikeLiveFeed feed = new YikeLiveFeed();
    YikeLiveFeed.Request recommend = feed.start("1", true);
    feed.apply(recommend, page(199500, 199500, 20));
    feed.apply(feed.start("1", false), page(199500, 199480, 20));

    YikeLiveFeed.Request local = feed.start("0", true);
    assertTrue(feed.games().isEmpty(), "Recommend games must not show under Local");
    assertTrue(feed.fail(local));
    assertFalse(feed.canLoadMore(), "no page 3 of Local after pages 1-2 of Recommend");
    assertEquals(new YikeLiveFeed.Request("0", 1, 0, true), feed.start("0", false));
  }

  @Test
  void aFailedReplyThatWasReplacedChangesNothing() {
    YikeLiveFeed feed = new YikeLiveFeed();
    YikeLiveFeed.Request first = feed.start("1", true);
    YikeLiveFeed.Request second = feed.start("1", true);
    assertFalse(feed.fail(first));
    assertTrue(feed.isLoading());
    assertTrue(feed.apply(second, page(199500, 199500, 20)));
  }

  @Test
  void gamesThatMovedToALaterPageAreNotListedTwice() {
    YikeLiveFeed feed = new YikeLiveFeed();
    feed.apply(feed.start("1", true), page(199500, 199500, 20));
    // A live game on page 1 finished and moved down to page 2 in Yike's ordering.
    List<YikeLiveGame> second = new ArrayList<>(page(199500, 199470, 19).getGames());
    second.add(0, YikeLiveGame.fromJson(new JSONObject().put("Id", 199500).put("Status", 3)));
    feed.apply(feed.start("1", false), new YikeLivePage(199500, second));

    assertEquals(39, feed.games().size());
    assertEquals(39, ids(feed).stream().distinct().count());
    assertTrue(feed.canLoadMore(), "the page was full even if one game was a repeat");
  }
}
