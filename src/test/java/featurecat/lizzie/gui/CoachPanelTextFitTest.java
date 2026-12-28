package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.text.MessageFormat;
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
    return new CoachPanelState(
        "Fox 1D AI",
        "Plays White",
        "Game over",
        CoachPanelState.Tone.DONE,
        false,
        "You · Black",
        captured,
        "AI · White",
        captured,
        "Time: you 00:22 · AI 00:18 · komi 0.5",
        chance,
        null,
        null,
        summary,
        null);
  }
}
