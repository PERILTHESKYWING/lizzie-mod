package featurecat.lizzie.boss;

import featurecat.lizzie.study.StudyEngine;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;

/**
 * KataGo for the programs that fill {@code /boss/challenges.jsonl}; no test starts it. The folder
 * in {@code -Dkata} holds {@code katago}, {@code net}, {@code human} and {@code cfg}. The same
 * question is answered once.
 */
final class RealKataGo implements StudyEngine.Link {
  private final Process process;
  private final BufferedWriter out;
  private final Map<String, CompletableFuture<JSONObject>> waiting = new ConcurrentHashMap<>();
  private final Map<String, CompletableFuture<JSONObject>> known = new ConcurrentHashMap<>();

  RealKataGo() throws IOException {
    String kata = System.getProperty("kata", "/home/user/kata") + "/";
    List<String> command =
        new ArrayList<>(List.of("nice", "-n", "10", kata + "katago", "analysis"));
    command.addAll(List.of("-model", kata + System.getProperty("net", "b10.txt.gz")));
    command.addAll(
        List.of("-human-model", kata + System.getProperty("human", "b18c384nbt-humanv0.bin.gz")));
    command.addAll(List.of("-config", kata + System.getProperty("cfg", "an.cfg")));
    command.addAll(
        List.of(
            "-override-config",
            "numAnalysisThreads=6,numSearchThreadsPerAnalysisThread=1,nnMaxBatchSize=8,"
                + "nnCacheSizePowerOfTwo=19"));
    process =
        new ProcessBuilder(command)
            .redirectError(new File(System.getProperty("err", "/dev/null")))
            .start();
    out =
        new BufferedWriter(
            new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8));
    Thread reader = new Thread(this::read, "katago");
    reader.setDaemon(true);
    reader.start();
    Runtime.getRuntime().addShutdownHook(new Thread(this::close));
  }

  private void read() {
    try (BufferedReader in = process.inputReader(StandardCharsets.UTF_8)) {
      String line;
      while ((line = in.readLine()) != null) {
        if (!line.startsWith("{")) continue;
        JSONObject answer = new JSONObject(line);
        CompletableFuture<JSONObject> asked = waiting.remove(answer.optString("id"));
        if (asked != null) asked.complete(answer);
      }
    } catch (IOException e) {
      waiting.values().forEach(asked -> asked.completeExceptionally(e));
    }
  }

  @Override
  public JSONObject request(JSONObject query, Duration timeout) throws Exception {
    String id = query.getString("id");
    query.remove("id");
    if (known.size() > 20_000) known.clear();
    CompletableFuture<JSONObject> mine = new CompletableFuture<>();
    CompletableFuture<JSONObject> before = known.putIfAbsent(query.toString(), mine);
    if (before == null) {
      waiting.put(id, mine);
      synchronized (out) {
        out.write(query.put("id", id) + "\n");
        out.flush();
      }
      before = mine;
    }
    return before.get(20, TimeUnit.MINUTES);
  }

  @Override
  public void close() {
    process.descendants().forEach(ProcessHandle::destroy);
    process.destroy();
  }
}
