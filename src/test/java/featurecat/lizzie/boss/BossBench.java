package featurecat.lizzie.boss;

import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyQuery;
import featurecat.lizzie.study.StudyRank;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;

/**
 * Puts the human network of the rank in the player's chair and counts how often it wins. A program,
 * not a test: {@code BossBench IN OUT GAMES VISITS} plays each start of the file IN that is not in
 * OUT yet, and appends it there with its {@link Challenge#chance}; a start one
 * side always wins is of little use, but a few games do not prove that: the chance never says 0 or
 * 100.
 */
final class BossBench {
  /** How a fight went. */
  record Played(boolean won, Event.Why why, int moves, double bar) {}

  private final StudyEngine engine;
  private final int visits;

  BossBench(StudyEngine engine, int visits) {
    this.engine = engine;
    this.visits = visits;
  }

  Played play(Challenge start, long seed) throws Exception {
    BlockingQueue<Runnable> hands = new LinkedBlockingQueue<>();
    Random random = new Random(seed);
    BoardFight fight = new BoardFight(start, engine, hands::add, random::nextDouble, visits);
    Replies player = Replies.ofPlayer(start, random::nextDouble);
    String profile = new StudyRank(start.level()).profile();
    List<Integer> moves = new ArrayList<>();
    Event.End[] end = {null};
    boolean[] looked = {false};
    StudyEngine.Job job = new StudyEngine.Job();
    fight.listen(
        event -> {
          if (event instanceof Event.Look) looked[0] = true;
          else if (event instanceof Event.Reply reply) moves.add(reply.point());
          else if (event instanceof Event.Blow) hands.add(fight::go);
          else if (event instanceof Event.End over) end[0] = over;
          else if (event instanceof Event.Failed failed) throw new RuntimeException(failed.why());
        });
    fight.start();
    while (end[0] == null) {
      if (fight.state() == Fight.State.YOURS && looked[0]) {
        looked[0] = false;
        // The question the fight just asked itself: the answer is known.
        StudyQuery query = start.query().ownership().human(profile);
        for (int move : moves) query = query.play(StudyQuery.name(move, 19, 19));
        int point =
            player.choose(
                fight.position(),
                engine.compare(query, visits, job).get(),
                start.game().length() + moves.size());
        moves.add(point);
        if (!fight.play(point)) throw new IllegalStateException("not allowed: " + point);
      } else {
        Runnable next = hands.poll(20, TimeUnit.MINUTES);
        if (next == null) throw new IllegalStateException("nothing happens any more");
        next.run();
      }
    }
    return new Played(end[0].won(), end[0].why(), fight.turns().size(), fight.bar());
  }

  public static void main(String[] args) throws Exception {
    Path in = Path.of(args[0]);
    Path out = Path.of(args[1]);
    int games = Integer.parseInt(args[2]);
    RealKataGo kataGo = new RealKataGo();
    BossBench bench = new BossBench(new StudyEngine(() -> kataGo), Integer.parseInt(args[3]));
    ExecutorService tables = Executors.newFixedThreadPool(4);
    boolean waits = Boolean.getBoolean("wait");
    while (true) {
      Set<String> done = new HashSet<>();
      if (Files.exists(out)) for (Challenge start : read(out)) done.add(key(start));
      List<Challenge> open = read(in).stream().filter(start -> !done.contains(key(start))).toList();
      if (open.isEmpty() && !waits) break;
      if (open.isEmpty()) Thread.sleep(20_000);
      else bench.test(open.get(0), games, tables, out);
    }
    System.exit(0);
  }

  private static String key(Challenge start) {
    return start.id() + ":" + start.level();
  }

  private static List<Challenge> read(Path file) throws Exception {
    List<Challenge> all = new ArrayList<>();
    if (!Files.exists(file)) return all;
    for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
      if (!line.isBlank()) all.add(Challenge.read(new JSONObject(line)));
    }
    return all;
  }

  private void test(Challenge start, int games, ExecutorService tables, Path out) throws Exception {
    long begun = System.currentTimeMillis();
    List<Future<Played>> all = new ArrayList<>();
    for (int i = 0; i < games; i++) {
      long seed = i;
      all.add(tables.submit(() -> play(start, 1000 * seed + 7)));
    }
    int won = 0;
    StringBuilder log = new StringBuilder();
    for (Future<Played> one : all) {
      Played played = one.get();
      if (played.won()) won++;
      log.append(
          String.format(
              " %s%d%s(%.2f)",
              played.won() ? "+" : "-",
              played.moves(),
              played.why() == Event.Why.REACHED ? "" : played.why().name().substring(0, 1),
              played.bar()));
    }
    int chance = (int) Math.round(100.0 * (won + 1) / (games + 2));
    System.out.printf(
        "%s %s: %d of %d,%s in %d s%n",
        start.id(),
        new StudyRank(start.level()).label(),
        won,
        games,
        log,
        (System.currentTimeMillis() - begun) / 1000);
    JSONObject json = start.json().put("chance", chance);
    Files.writeString(
        out,
        json + "\n",
        StandardCharsets.UTF_8,
        StandardOpenOption.CREATE,
        StandardOpenOption.APPEND);
  }
}
