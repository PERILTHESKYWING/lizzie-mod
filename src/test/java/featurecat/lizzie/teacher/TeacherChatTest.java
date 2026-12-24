package featurecat.lizzie.teacher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import featurecat.lizzie.analysis.remote.CredentialStore;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TeacherChatTest {
  @TempDir Path folder;

  private TeacherSettings settings() {
    return new TeacherSettings(folder.resolve("teacher.properties"), new NoStore());
  }

  @Test
  void withoutAModelThereIsNobodyToTalkTo() throws Exception {
    assertTrue(TeacherChat.connect(settings()).isEmpty());
  }

  @Test
  void theModelOfTheCommentaryAnswers() throws Exception {
    AtomicReference<String> asked = new AtomicReference<>("");
    HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/v1/chat/completions",
        exchange -> {
          asked.set(
              new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)
                  + exchange.getRequestHeaders().getFirst("Authorization"));
          byte[] body =
              ("data: {\"choices\":[{\"delta\":{\"content\":\"D4 \"}}]}\n\n"
                      + "data: {\"choices\":[{\"delta\":{\"content\":\"works\"}}]}\n\n"
                      + "data: [DONE]\n\n")
                  .getBytes(StandardCharsets.UTF_8);
          exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
          exchange.sendResponseHeaders(200, body.length);
          try (var output = exchange.getResponseBody()) {
            output.write(body);
          }
        });
    server.start();
    try {
      TeacherSettings settings = settings();
      settings.load();
      settings.selectProvider(TeacherSettings.Provider.API_KEY);
      settings.save(
          "http://127.0.0.1:" + server.getAddress().getPort() + "/v1",
          "model-a",
          "secret".toCharArray(),
          false);
      TeacherChat.Model model = TeacherChat.connect(settings).orElseThrow();
      assertEquals("model-a", model.name());
      assertEquals(
          "D4 works",
          model.reply(
              List.of(new TeacherLlmClient.Message("user", "Why not D4?")),
              new TeacherLlmClient.Cancellation()));
      assertTrue(asked.get().contains("Why not D4?"));
      assertTrue(asked.get().contains("Bearer secret"));
    } finally {
      server.stop(0);
    }
  }

  private static final class NoStore implements CredentialStore {
    @Override
    public String backendName() {
      return "none";
    }

    @Override
    public boolean isAvailable() {
      return false;
    }

    @Override
    public Optional<String> read(Kind kind, String account) {
      return Optional.empty();
    }

    @Override
    public void write(Kind kind, String account, String secret) {}

    @Override
    public void delete(Kind kind, String account) {}
  }
}
