package featurecat.lizzie.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class FoxRecordFetcherTest {
  private static final String SGF = "(;SZ[19]PB[a]PW[b];B[pd];W[dd])";

  /** Answers requests from a script, in order, and remembers what was asked. */
  private static final class ScriptedTransport implements FoxRecordFetcher.Transport {
    final Deque<Object> answers = new ArrayDeque<>();
    final List<String> requests = new ArrayList<>();

    ScriptedTransport then(int status, String body) {
      answers.add(new FoxRecordFetcher.Response(status, body));
      return this;
    }

    ScriptedTransport thenFail(String message) {
      answers.add(new IOException(message));
      return this;
    }

    @Override
    public FoxRecordFetcher.Response send(String url, String form, String userAgent)
        throws IOException {
      requests.add(form == null ? "GET " + url : "POST " + url + " " + form);
      Object answer = answers.poll();
      if (answer == null) throw new AssertionError("unexpected request " + url);
      if (answer instanceof IOException e) throw e;
      return (FoxRecordFetcher.Response) answer;
    }
  }

  private static String record(String sgf) {
    return new JSONObject().put("result", 0).put("chess", sgf).toString();
  }

  private static FoxRecordFetcher fetcher(ScriptedTransport transport) {
    return new FoxRecordFetcher(transport, Duration.ZERO);
  }

  @Test
  void asksTheH5ServiceFirstAndOnlyOnce() throws IOException {
    ScriptedTransport transport = new ScriptedTransport().then(200, record(SGF));
    assertEquals(SGF, fetcher(transport).download("1793590796010001997"));
    assertEquals(
        List.of("GET " + FoxRecordFetcher.H5_RECORD_URL + "1793590796010001997"),
        transport.requests);
  }

  @Test
  void fallsBackToTheMobileServicesForOldGames() throws IOException {
    ScriptedTransport transport =
        new ScriptedTransport()
            .then(200, "{\"result\":0,\"chess\":\"\"}")
            .then(200, "{\"result\":-3,\"resultstr\":\"FetchChessFromDB Failed!!\"}")
            .then(200, record(SGF));
    assertEquals(SGF, fetcher(transport).download("42"));
    assertEquals(3, transport.requests.size());
    assertEquals(
        "POST " + FoxRecordFetcher.CGI_RECORD_URLS.get(1) + " chessid=42",
        transport.requests.get(2));
  }

  @Test
  void retriesServerErrorsAndDroppedConnections() throws IOException {
    ScriptedTransport transport =
        new ScriptedTransport()
            .then(503, "busy")
            .thenFail("connection reset")
            .then(200, record(SGF));
    assertEquals(SGF, fetcher(transport).download("7"));
    assertEquals(3, transport.requests.size());
  }

  @Test
  void reportsWhyTheH5ServiceFailedWhenNoServiceHasTheGame() {
    ScriptedTransport transport =
        new ScriptedTransport()
            .then(200, "{\"result\":12,\"resultstr\":\"chess not found\"}")
            .then(200, "{\"result\":-3,\"resultstr\":\"FetchChessFromDB Failed!!\"}")
            .then(404, "<html>gone</html>");
    IOException e = assertThrows(IOException.class, () -> fetcher(transport).download("7"));
    assertEquals("chess not found", e.getMessage());
  }

  @Test
  void accountLookupsGoThroughTheSameConnections() {
    ScriptedTransport transport =
        new ScriptedTransport()
            .then(
                200,
                "{\"result\":0,\"chesslist\":[{\"chessid\":\"g1\","
                    + "\"starttime\":\"2025-01-02 03:04:05\"}]}");
    List<GetFoxRequest.ListedGame> games =
        fetcher(transport).accountClient().gameList("6757425", "0");
    assertEquals(List.of(new GetFoxRequest.ListedGame("g1", "2025-01-02 03:04:05")), games);
    assertTrue(transport.requests.get(0).contains("YHWQFetchChessList"), transport.requests.get(0));
  }

  @Test
  void cleaningKeepsOnlyTheMainLine() {
    String sgf = FoxRecordFetcher.clean("(;SZ[19]PB[a]PW[b];B[pd](;W[dd])(;W[pp]))");
    assertTrue(sgf.contains(";B[pd];W[dd]"), sgf);
    assertTrue(!sgf.contains("W[pp]"), sgf);
  }

  @Test
  void oversizedAnswersAreRefused() throws IOException {
    byte[] big = new byte[9 * 1024 * 1024];
    assertThrows(
        IOException.class, () -> FoxRecordFetcher.readLimited(new ByteArrayInputStream(big)));
    assertEquals(
        "ok",
        FoxRecordFetcher.readLimited(
            new ByteArrayInputStream("ok".getBytes(StandardCharsets.UTF_8))));
  }
}
