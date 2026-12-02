package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.GoRatings;
import featurecat.lizzie.util.NetworkProxy;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

/** Downloads goratings.org's ranking pages (through the app's proxy setting) and reads them. */
final class GoRatingsSource implements TopPlayersDialog.Source {
  @Override
  public List<GoRatings.Player> load() throws IOException {
    HttpClient client =
        NetworkProxy.configure(HttpClient.newBuilder())
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    List<GoRatings.Player> players =
        GoRatings.parse(get(client, GoRatings.CHINESE_PAGE), get(client, GoRatings.ENGLISH_PAGE));
    if (players.isEmpty()) throw new IOException("no players found on " + GoRatings.CHINESE_PAGE);
    return players;
  }

  private static String get(HttpClient client, String url) throws IOException {
    HttpRequest request =
        HttpRequest.newBuilder(URI.create(url))
            .timeout(Duration.ofSeconds(30))
            .header("User-Agent", "LizzieYzy")
            .GET()
            .build();
    try {
      HttpResponse<String> response =
          client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
      if (response.statusCode() != 200) {
        throw new IOException("HTTP " + response.statusCode() + " from " + url);
      }
      return response.body();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IOException("interrupted", e);
    }
  }
}
