package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.training.MoveVerdict;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import javax.swing.JComponent;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The coach panel's texts are read in full at the width the panel has. */
class CoachPanelTextFitTest {
  private static final int WIDTH = 322;

  private final ResourceBundle strings = ResourceBundle.getBundle("l10n.DisplayStrings", Locale.US);

  @ParameterizedTest
  @ValueSource(
      strings = {
        "HumanSlGame.result.whiteByResignation",
        "HumanSlGame.result.blackByResignation",
        "B+2.5"
      })
  void theResultOfTheGameIsNotCutOff(String key) throws Exception {
    String result = key.contains(".result.") ? strings.getString(key) : key;
    CoachPanelState.Summary summary =
        new CoachPanelState.Summary(
            "Game over",
            strings.getString("CoachPanel.youLost"),
            false,
            result,
            "31 moves",
            "Start review returns to the usual analysis.",
            List.of());
    CoachPanelState state = state(null, summary);
    CoachMoveCard card = new CoachMoveCard(() -> state, action -> {});

    TextProbe probe = paint(card, () -> card.heightFor());

    assertTrue(words(probe).contains(result), () -> words(probe).toString());
    assertEquals(List.of(), probe.clashes());
  }

  @ParameterizedTest
  @ValueSource(ints = {0, 12, 123})
  void whoPlaysAndWhereTheWinChanceComesFromAreNotCutOff(int captured) throws Exception {
    for (String caption :
        List.of(
            strings.getString("CoachPanel.winChanceLive"),
            MessageFormat.format(strings.getString("CoachPanel.winChanceRank"), "Fox 10D"),
            "b18")) {
      CoachPanelState state =
          state(
              new CoachPanelState.WinChance(caption, new double[] {50.0, 100.0}, Double.NaN),
              null,
              MessageFormat.format(strings.getString("CoachPanel.captures"), captured));
      CoachSummaryView view = new CoachSummaryView(() -> state);

      TextProbe probe = paint(view, () -> view.heightFor(WIDTH));

      assertTrue(words(probe).contains(caption), () -> words(probe).toString());
      assertTrue(
          words(probe).stream().noneMatch(text -> text.contains("…")), () -> "" + words(probe));
      assertEquals(List.of(), probe.clashes());
    }
  }

  @Test
  void aSingleMistakeIsNotCalledMistakes() {
    var english = ResourceBundle.getBundle("l10n.DisplayStrings", new Locale("en", "US"));
    for (String count : List.of("moves", "mistakes", "hints", "takeBacks")) {
      String one = MessageFormat.format(english.getString("CoachPanel.stat." + count), 1);
      assertFalse(one.matches("1 .*s"), one);
    }
  }

  @Test
  void aHintSaysInFullWhereToLook() throws Exception {
    for (String area : List.of("topLeft", "bottomRight", "center", "right")) {
      String title =
          MessageFormat.format(
              strings.getString("CoachPanel.hint.area"),
              strings.getString("CoachPanel.area." + area));
      CoachPanelState.Prompt prompt =
          new CoachPanelState.Prompt(
              false,
              MessageFormat.format(strings.getString("CoachPanel.hint.step"), 1),
              null,
              title,
              null,
              null,
              strings.getString("CoachPanel.hint.areaBody"),
              List.of());
      CoachPanelState state = state(null, null, prompt, null);
      CoachMoveCard card = new CoachMoveCard(() -> state, action -> {});

      TextProbe probe = paint(card, card::heightFor);

      assertTrue(String.join(" ", words(probe)).contains(title), () -> "" + words(probe));
      assertEquals(List.of(), probe.clashes());
    }
  }

  @Test
  void theNamesOfTheRatingsAreNotCutOff() throws Exception {
    List<String> names = new ArrayList<>();
    List<CoachPanelState.Tally> tallies = new ArrayList<>();
    for (String key : List.of("brilliant", "good", "slow", "problem", "blunder")) {
      names.add(strings.getString("CoachPanel.verdict." + key));
      tallies.add(new CoachPanelState.Tally(MoveVerdict.GOOD, names.get(names.size() - 1), 1));
    }
    CoachPanelState state =
        state(
            null,
            null,
            null,
            new CoachPanelState.History("Recent moves", tallies, List.of(), false));
    CoachHistoryView view = new CoachHistoryView(() -> state, move -> {});

    TextProbe probe = paint(view, () -> CoachHistoryView.TALLY_HEIGHT);

    assertTrue(words(probe).containsAll(names), () -> "" + words(probe));
    assertEquals(List.of(), probe.clashes());
  }

  @Test
  void theOpponentsCharacterIsReadInFull() throws Exception {
    String imitates = MessageFormat.format(strings.getString("CoachPanel.imitates"), "Fox 10D");
    CoachPanelState state = state(null, null);
    CoachSummaryView view = new CoachSummaryView(() -> state);

    TextProbe probe = paint(view, () -> view.heightFor(WIDTH));

    assertTrue(words(probe).contains(imitates), () -> "" + words(probe));
  }

  @Test
  void aShortCaptionStaysBesideItsLabel() throws Exception {
    double[] values = {50.0};
    int[] heights = new int[2];
    SwingUtilities.invokeAndWait(
        () -> {
          CoachPanelState shortOne =
              state(new CoachPanelState.WinChance("b18", values, Double.NaN), null);
          CoachPanelState longOne =
              state(new CoachPanelState.WinChance("b".repeat(30), values, Double.NaN), null);
          heights[0] = new CoachSummaryView(() -> shortOne).heightFor(WIDTH);
          heights[1] = new CoachSummaryView(() -> longOne).heightFor(WIDTH);
        });
    assertEquals(16, heights[1] - heights[0]);
  }

  private static TextProbe paint(JComponent view, java.util.function.IntSupplier height)
      throws Exception {
    TextProbe probe = new TextProbe();
    SwingUtilities.invokeAndWait(
        () -> {
          view.setSize(WIDTH, 1);
          view.setSize(WIDTH, height.getAsInt());
          if (view instanceof CoachMoveCard card) card.paintComponent(probe);
          else if (view instanceof CoachHistoryView history) history.paintComponent(probe);
          else ((CoachSummaryView) view).paintComponent(probe);
        });
    return probe;
  }

  private static List<String> words(TextProbe probe) {
    return probe.texts.stream().map(TextProbe.Text::words).toList();
  }

  private static CoachPanelState state(
      CoachPanelState.WinChance chance, CoachPanelState.Summary summary) {
    return state(chance, summary, "0 captured");
  }

  private static CoachPanelState state(
      CoachPanelState.WinChance chance, CoachPanelState.Summary summary, String captured) {
    return state(chance, summary, captured, null, null);
  }

  private static CoachPanelState state(
      CoachPanelState.WinChance chance,
      CoachPanelState.Summary summary,
      CoachPanelState.Prompt prompt,
      CoachPanelState.History history) {
    return state(chance, summary, "0 captured", prompt, history);
  }

  private static CoachPanelState state(
      CoachPanelState.WinChance chance,
      CoachPanelState.Summary summary,
      String captured,
      CoachPanelState.Prompt prompt,
      CoachPanelState.History history) {
    return new CoachPanelState(
        "Fox 10D AI",
        "Plays White · Plays like a Fox 10D player",
        "AI thinking",
        CoachPanelState.Tone.DONE,
        false,
        "You · Black",
        captured,
        "AI · White",
        captured,
        "Time: you 00:22 · AI 00:18 · komi 0.5",
        chance,
        null,
        prompt,
        summary,
        history);
  }
}
