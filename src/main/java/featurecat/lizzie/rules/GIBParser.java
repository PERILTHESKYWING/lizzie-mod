package featurecat.lizzie.rules;

import featurecat.lizzie.Lizzie;
import featurecat.lizzie.analysis.EngineManager;
import featurecat.lizzie.analysis.GameInfo;
import featurecat.lizzie.logging.SgfObservation;
import featurecat.lizzie.util.EncodingDetector;
import java.io.File;
import java.io.IOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class GIBParser {
  /** The line that starts the moves, or a move: without one the file is something else. */
  private static final Pattern GAME = Pattern.compile("(?m)^(?:INI|STO|SKI) ");

  private static final Pattern DAY =
      Pattern.compile("\\b(\\d{4})-\\s*(\\d{1,2})-\\s*(\\d{1,2})\\b");

  private static int[][] handicapPlacement = {
    {3, 15}, {15, 3}, {15, 15}, {3, 3}, {3, 9}, {15, 9}, {9, 3}, {9, 15}, {9, 9}
  };

  public static boolean load(String filename) throws IOException {
    if (featurecat.lizzie.fox.FoxLiveSession.rejectOrdinaryMutation()) return false;
    File file = new File(filename);
    if (!file.exists() || !file.canRead()) {
      return false;
    }

    String value = EncodingDetector.readText(file);
    if (!GAME.matcher(value).find()) {
      return false;
    }

    boolean oriEmpty = EngineManager.isEmpty;
    boolean oriPlaySound = Lizzie.config.playSound;
    Board.ClearStateSnapshot before = Lizzie.board.captureClearState();
    boolean loaded = false;
    Lizzie.board.clear(false);
    try {
      Lizzie.board.reopen(19, 19); // the only size there is
      EngineManager.isEmpty = true;
      Lizzie.config.playSound = false;
      loaded = parse(value);
    } catch (RuntimeException broken) {
      SgfObservation.record("open", "failed", filename, broken);
    } finally {
      EngineManager.isEmpty = oriEmpty;
      Lizzie.config.playSound = oriPlaySound;
      if (!loaded) {
        Lizzie.board.restoreClearState(before);
        SGFParser.syncPrimaryEngineAfterSgfLoad();
      }
    }
    return loaded;
  }

  private static String text(String line) {
    int end = line.lastIndexOf("\\]");
    return line.substring(line.indexOf('=') + 1, end < 0 ? line.length() : end).strip();
  }

  private static int number(String line, String name, int missing) {
    Matcher value = Pattern.compile("\\b" + name + ":(-?\\d+)").matcher(line);
    return value.find() ? Integer.parseInt(value.group(1)) : missing;
  }

  private static String result(int kind, int points) {
    return switch (kind) {
      case 0 -> "B+" + points / 10.0;
      case 1 -> "W+" + points / 10.0;
      case 3 -> "B+R";
      case 4 -> "W+R";
      case 7 -> "B+T";
      case 8 -> "W+T";
      default -> "";
    };
  }

  private static void placeHandicap(int handi) {
    if (handi > 9) {
      System.out.println("More than 9 in handicap not supported!");
      handi = 9;
    }
    if (handi == 5 || handi == 7) {
      Lizzie.board.place(9, 9, Stone.BLACK);
      handi--;
    }
    for (int i = 0; i < handi; i++) {
      Lizzie.board.place(handicapPlacement[i][0], handicapPlacement[i][1], Stone.BLACK);
    }
  }

  private static boolean parse(String value) {
    String[] lines = value.trim().split("\n");
    String whitePlayer = "Player 1";
    String blackPlayer = "Player 2";
    double komi = 7.5;
    int handicap = 0;
    String result = "";
    String date = null;

    for (String rawLine : lines) {
      String line = rawLine.stripTrailing();
      if (line.startsWith("\\[GAMEINFOMAIN=")) {
        komi = number(line, "GONGJE", 75) / 10.0;
        result = result(number(line, "GRLT", -1), number(line, "ZIPSU", 0));
      }
      if (line.startsWith("\\[GAMEDATE=")) {
        Matcher day = DAY.matcher(line);
        if (day.find()) {
          date = day.group(1);
          for (int i = 2; i <= 3; i++)
            date += (day.group(i).length() < 2 ? "-0" : "-") + day.group(i);
        }
      }
      // Players names
      if (line.startsWith("\\[GAMEBLACKNAME=")) {
        blackPlayer = text(line);
      }
      if (line.startsWith("\\[GAMEWHITENAME=")) {
        whitePlayer = text(line);
      }
      // Handicap info
      if (line.startsWith("INI")) {
        String[] fields = line.split("\\s+");
        handicap = Integer.parseInt(fields[3]);
        if (handicap >= 2) {
          placeHandicap(handicap);
        }
      }
      // Actual moves
      if (line.startsWith("STO")) {
        String[] fields = line.split("\\s+");
        int x = Integer.parseInt(fields[4]);
        int y = Integer.parseInt(fields[5]);
        Stone s = fields[3].equals("1") ? Stone.BLACK : Stone.WHITE;
        Lizzie.board.place(x, y, s);
      }
      // Pass
      if (line.startsWith("SKI")) {
        Lizzie.board.pass();
      }
    }
    if (Lizzie.config.readKomi) {
      Lizzie.board.getHistory().getGameInfo().setKomi(komi);
    }
    Lizzie.frame.setPlayers(whitePlayer, blackPlayer);
    GameInfo gameInfo = Lizzie.board.getHistory().getGameInfo();
    gameInfo.setPlayerBlack(blackPlayer);
    gameInfo.setPlayerWhite(whitePlayer);
    gameInfo.setResult(result);
    gameInfo.setDate(date);
    // Rewind to game start
    while (Lizzie.board.previousMove(false))
      ;
    if (Lizzie.config.loadSgfLast)
      while (Lizzie.board.nextMove(false))
        ;
    Lizzie.board.clearAfterMove();
    Lizzie.frame.refresh();
    return true;
  }
}
