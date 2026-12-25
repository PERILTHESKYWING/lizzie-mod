package featurecat.lizzie.gui;

import featurecat.lizzie.progress.MyGame;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The records of the last games a page showed, such as the best one of a month, so the page shows
 * them without the computer, too.
 */
final class PhoneRecords {
  private static final Logger LOG = LoggerFactory.getLogger(PhoneRecords.class);
  private static final int MOST = 24;

  private final Path file;
  private JSONArray kept = new JSONArray();

  PhoneRecords(Path file) {
    this.file = file;
    if (!Files.exists(file)) return;
    try {
      kept = new JSONArray(Files.readString(file));
    } catch (IOException | JSONException e) {
      LOG.warn("The kept records cannot be read", e);
    }
  }

  /** The numbers of games are the computer's own, and another computer has others. */
  private static String name(MyGame game) {
    return game.id() + "|" + game.day() + "|" + game.opponent();
  }

  /** The game as SGF, or null. */
  String get(MyGame game) {
    String name = name(game);
    for (int i = 0; i < kept.length(); i++) {
      JSONObject one = kept.getJSONObject(i);
      if (name.equals(one.getString("game"))) return one.getString("sgf");
    }
    return null;
  }

  void put(MyGame game, String sgf) {
    if (get(game) != null) return;
    JSONArray now = new JSONArray();
    for (int i = Math.max(0, kept.length() - MOST + 1); i < kept.length(); i++) {
      now.put(kept.getJSONObject(i));
    }
    now.put(new JSONObject().put("game", name(game)).put("sgf", sgf));
    kept = now;
    try {
      Files.write(file, kept.toString().getBytes(StandardCharsets.UTF_8));
    } catch (IOException e) {
      LOG.warn("A record cannot be kept", e);
    }
  }
}
