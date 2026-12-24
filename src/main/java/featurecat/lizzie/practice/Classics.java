package featurecat.lizzie.practice;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * The games that come with the app, for players who have no kifus of their own yet: sixty-one of
 * Shusaku's, from 1846 to 1859. One line each in {@code practice/classics.txt}: date, Black, rank,
 * White, rank, result and the moves as pairs of SGF letters.
 */
public final class Classics {
  private static List<PlayedGame> games;

  private Classics() {}

  public static synchronized List<PlayedGame> games() {
    if (games == null) games = read();
    return games;
  }

  private static List<PlayedGame> read() {
    List<PlayedGame> read = new ArrayList<>();
    try (InputStream in = Classics.class.getResourceAsStream("/practice/classics.txt");
        BufferedReader lines =
            new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
      String line;
      while ((line = lines.readLine()) != null) {
        if (!line.isBlank()) read.add(game("classic-" + (read.size() + 1), line));
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return List.copyOf(read);
  }

  private static PlayedGame game(String id, String line) {
    String[] parts = line.split("\\|", -1);
    GameMetadata info =
        new GameMetadata(
            parts[1],
            parts[3],
            parts[2],
            parts[4],
            parts[0],
            "",
            "",
            "",
            parts[5],
            19,
            19,
            "Japanese",
            0,
            0,
            "classics");
    String text = parts[6];
    int[] moves = new int[text.length() / 2];
    boolean[] black = new boolean[moves.length];
    for (int i = 0; i < moves.length; i++) {
      moves[i] = text.charAt(2 * i) - 'a' + 19 * (text.charAt(2 * i + 1) - 'a');
      black[i] = i % 2 == 0;
    }
    return new PlayedGame(id, info, new GoPosition(19, 19), moves, black);
  }
}
