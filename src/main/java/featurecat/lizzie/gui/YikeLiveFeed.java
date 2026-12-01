package featurecat.lizzie.gui;

import featurecat.lizzie.gui.YikeApiClient.YikeLiveGame;
import featurecat.lizzie.gui.YikeApiClient.YikeLivePage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The games of one Yike category as its pages arrive, and the one request whose reply is still
 * wanted. Used on the event thread only.
 */
final class YikeLiveFeed {
  /** Yike sends up to this many games per page; a full page means there may be more. */
  static final int PAGE_SIZE = 20;

  /** One page asked of Yike. */
  record Request(String category, int page, long since, boolean reset) {}

  private final List<YikeLiveGame> games = new ArrayList<>();
  private final Set<Integer> ids = new HashSet<>();
  private String category;
  private int page;
  private long since;
  private boolean hasMore;
  private Request pending;

  /**
   * Asks for the first page of {@code category} ({@code reset}) or the next one, replacing any
   * request still in flight. A different category drops the games of the previous one at once.
   */
  Request start(String category, boolean reset) {
    if (!Objects.equals(category, this.category)) {
      this.category = category;
      clear();
    }
    if (page == 0) reset = true;
    pending = new Request(category, reset ? 1 : page + 1, reset ? 0 : since, reset);
    return pending;
  }

  /** Whether a reply is still awaited (until it has been applied or has failed). */
  boolean isLoading() {
    return pending != null;
  }

  /** Whether the next page may be asked for now. */
  boolean canLoadMore() {
    return hasMore && pending == null;
  }

  /**
   * Adds the games of a reply: the first page replaces the list, later ones extend it without
   * repeating games already listed (the list is reordered while it is paged through). Returns false
   * when the reply is no longer wanted because a newer request replaced it.
   */
  boolean apply(Request request, YikeLivePage result) {
    if (request != pending) return false;
    pending = null;
    if (request.reset()) clear();
    for (YikeLiveGame game : result.getGames()) {
      if (game.getId() == 0 || ids.add(game.getId())) games.add(game);
    }
    page = request.page();
    since = result.getSince();
    hasMore = result.getGames().size() >= PAGE_SIZE;
    return true;
  }

  /** Ends a request that failed; false when it is no longer wanted. */
  boolean fail(Request request) {
    if (request != pending) return false;
    pending = null;
    return true;
  }

  List<YikeLiveGame> games() {
    return Collections.unmodifiableList(games);
  }

  private void clear() {
    games.clear();
    ids.clear();
    page = 0;
    since = 0;
    hasMore = false;
  }
}
