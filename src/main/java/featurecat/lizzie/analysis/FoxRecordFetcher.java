package featurecat.lizzie.analysis;

import featurecat.lizzie.util.NetworkProxy;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.zip.GZIPInputStream;
import org.json.JSONObject;

/**
 * Downloads Fox game records for bulk imports (the opening explorer). Safe to call from several
 * threads at once.
 *
 * <p>It is much faster per game than {@link GetFoxRequest#gameSgf}, which suits single games:
 *
 * <ul>
 *   <li>It asks the H5 record service first. The two mobile CGI services that {@code gameSgf} tries
 *       first now answer only for old games, so every recent game cost two wasted round trips. They
 *       remain the fallback.
 *   <li>Connections stay open between games. A new TLS handshake for every game took longer than
 *       the download itself.
 *   <li>Records arrive gzip-compressed (commented broadcast games shrink about four times).
 * </ul>
 *
 * <p>It returns the record as Fox sends it; {@link #clean} turns it into the SGF that {@code
 * gameSgf} returns. Cleaning can touch board globals, so callers run it on their own thread.
 */
public final class FoxRecordFetcher {
  static final String H5_RECORD_URL =
      "https://h5.foxwq.com/yehuDiamond/chessbook_local/YHWQFetchChess?chessid=";
  static final List<String> CGI_RECORD_URLS =
      List.of(
          "http://happyapp.huanle.qq.com/cgi-bin/CommonMobileCGI/TXWQFetchChess",
          "http://cgi.foxwq.com/cgi-bin/CommonMobileCGI/TXWQFetchChess");
  private static final String CGI_USER_AGENT = "okhttp/3.12.12";
  private static final int MAX_ATTEMPTS = 3;
  private static final long MAX_BODY_BYTES = 8L * 1024 * 1024;

  /** One HTTP exchange; replaced in tests. */
  interface Transport {
    /**
     * @param form URL-encoded POST body, or null for a GET
     * @return status code and decoded body
     */
    Response send(String url, String form, String userAgent) throws IOException;
  }

  record Response(int status, String body) {}

  private final Transport transport;
  private final Duration retryDelay;

  /** Uses the application's proxy settings. */
  public FoxRecordFetcher() throws IOException {
    this(httpTransport(), Duration.ofMillis(400));
  }

  FoxRecordFetcher(Transport transport, Duration retryDelay) {
    this.transport = transport;
    this.retryDelay = retryDelay;
  }

  /**
   * The record of one game as Fox sends it (SGF text before {@link #clean}). Blocking.
   *
   * @throws IOException when no Fox service returned the game
   */
  public String download(String chessId) throws IOException {
    String id = chessId == null ? "" : chessId.trim();
    if (id.isEmpty()) throw new IOException("empty Fox game id");
    IOException h5Failure;
    try {
      String sgf =
          chess(withRetries(H5_RECORD_URL + url(id), null, GetFoxRequest.MOBILE_USER_AGENT));
      if (!sgf.isBlank()) return sgf;
      h5Failure = new IOException("Fox returned no game record");
    } catch (IOException e) {
      h5Failure = e;
    }
    for (String endpoint : CGI_RECORD_URLS) {
      try {
        String sgf = chess(transport.send(endpoint, "chessid=" + url(id), CGI_USER_AGENT));
        if (!sgf.isBlank()) return sgf;
      } catch (IOException | RuntimeException e) {
        // Old-game fallback only: the H5 failure is the one worth reporting.
      }
    }
    throw h5Failure;
  }

  /**
   * A {@link GetFoxRequest} for account and game-list lookups that reuses this fetcher's open
   * connections (each lookup otherwise paid for a new TLS handshake too).
   */
  public GetFoxRequest accountClient() {
    return new GetFoxRequest(null) {
      @Override
      String httpGet(String url) {
        try {
          return withRetries(url, null, GetFoxRequest.MOBILE_USER_AGENT).body();
        } catch (IOException e) {
          throw new RuntimeException(e.getMessage(), e);
        }
      }
    };
  }

  /** The SGF that {@link GetFoxRequest#gameSgf} would return for a downloaded record. */
  public static String clean(String record) {
    return GetFoxRequest.cleanSgf(record);
  }

  private Response withRetries(String url, String form, String userAgent) throws IOException {
    IOException last = null;
    for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
      try {
        Response response = transport.send(url, form, userAgent);
        if (response.status() != 429 && response.status() < 500) return response;
        last = new IOException("HTTP " + response.status() + " from Fox");
      } catch (IOException e) {
        last = e;
      }
      if (attempt < MAX_ATTEMPTS) pause(attempt);
    }
    throw last;
  }

  private void pause(int attempt) throws IOException {
    try {
      Thread.sleep(retryDelay.toMillis() * attempt);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IOException("interrupted", e);
    }
  }

  /** The "chess" SGF of a record answer, or "" when Fox answered without one. */
  private static String chess(Response response) throws IOException {
    if (response.status() < 200 || response.status() >= 300) {
      throw new IOException("HTTP " + response.status() + " from Fox");
    }
    try {
      JSONObject json = new JSONObject(response.body());
      if (json.optInt("result", -1) != 0) {
        String reason = json.optString("resultstr", "").trim();
        throw new IOException(
            reason.isEmpty() ? "Fox answered with result " + json.optInt("result", -1) : reason);
      }
      return json.optString("chess", "");
    } catch (RuntimeException e) {
      throw new IOException("Fox answered with something other than a game record", e);
    }
  }

  private static String url(String text) {
    return URLEncoder.encode(text, StandardCharsets.UTF_8);
  }

  private static Transport httpTransport() throws IOException {
    HttpClient client =
        NetworkProxy.configure(HttpClient.newBuilder())
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(20))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    return (url, form, userAgent) -> {
      HttpRequest.Builder request =
          HttpRequest.newBuilder(URI.create(url))
              .timeout(Duration.ofSeconds(25))
              .header("Accept", "application/json,text/plain,*/*")
              .header("Accept-Encoding", "gzip")
              .header("User-Agent", userAgent);
      if (form == null) {
        request.GET();
      } else {
        request
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(form, StandardCharsets.UTF_8));
      }
      try {
        HttpResponse<InputStream> response =
            client.send(request.build(), HttpResponse.BodyHandlers.ofInputStream());
        boolean gzip =
            response
                .headers()
                .firstValue("Content-Encoding")
                .map(v -> v.trim().equalsIgnoreCase("gzip"))
                .orElse(false);
        try (InputStream raw = response.body();
            InputStream body = gzip ? new GZIPInputStream(raw) : raw) {
          return new Response(response.statusCode(), readLimited(body));
        }
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw new IOException("interrupted", e);
      }
    };
  }

  static String readLimited(InputStream in) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    byte[] buffer = new byte[16384];
    long total = 0;
    int n;
    while ((n = in.read(buffer)) > 0) {
      total += n;
      if (total > MAX_BODY_BYTES) throw new IOException("Fox answer too large");
      out.write(buffer, 0, n);
    }
    return out.toString(StandardCharsets.UTF_8);
  }
}
