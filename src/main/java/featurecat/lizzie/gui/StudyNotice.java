package featurecat.lizzie.gui;

import featurecat.lizzie.study.GameStudy;
import featurecat.lizzie.study.HumanLens;

/**
 * What a study view shows instead of its result: a sentence, and the one button that helps. It
 * knows the two things that can keep the engine from answering: no human network on this computer,
 * which it offers to download, and everything else, which it says as the engine said it.
 */
final class StudyNotice {
  private final HumanNetworkSource desk;
  private final StudyText text = StudyText.muted("");
  private final StudyColumn view = new StudyColumn();
  private StudyButton button;

  /** What the button does now: one with the same words may do something else later. */
  private Runnable pressed;

  private boolean downloading;

  StudyNotice(HumanNetworkSource desk) {
    this.desk = desk;
    view.put(text, 0);
    view.setVisible(false);
  }

  StudyColumn view() {
    return view;
  }

  boolean isShown() {
    return view.isVisible();
  }

  String text() {
    return text.text();
  }

  StudyButton button() {
    return button;
  }

  void hide() {
    if (!view.isVisible()) return;
    view.setVisible(false);
    StudyPanel.refresh(view);
  }

  void show(String message) {
    show(message, null, null);
  }

  void show(String message, String label, Runnable action) {
    text.setText(message);
    pressed = action;
    boolean same = button != null && label != null && button.getText().equals(label);
    if (!same) {
      if (button != null) view.remove(button);
      button = label == null ? null : StudyButton.plain(label, () -> pressed.run());
      if (button != null) view.put(button, 14);
    }
    view.setVisible(true);
    StudyPanel.refresh(view);
  }

  /**
   * Shows why the engine did not answer; {@code again} asks once more. Dropped questions are no
   * failure.
   */
  void failed(Throwable failure, Runnable again) {
    if (GameStudy.isCancelled(failure) || downloading) return;
    Throwable cause = failure;
    while (cause instanceof java.util.concurrent.CompletionException && cause.getCause() != null) {
      cause = cause.getCause();
    }
    if (cause instanceof HumanLens.NoHumanNetwork) {
      show(
          StudyTexts.get("Study.network"), StudyTexts.get("Study.download"), () -> download(again));
      return;
    }
    String reason = cause.getLocalizedMessage();
    show(
        StudyTexts.get("Study.failed", reason == null || reason.isBlank() ? cause : reason),
        StudyTexts.get("Study.retry"),
        again);
  }

  private void download(Runnable again) {
    if (downloading) return;
    downloading = true;
    show(StudyTexts.get("Study.downloading", 0));
    desk.downloadHumanNetwork(
        share -> {
          if (downloading) {
            show(StudyTexts.get("Study.downloading", (int) Math.floor(100 * share)));
          }
        },
        problem -> {
          downloading = false;
          if (problem == null) {
            hide();
            again.run();
          } else {
            show(problem, StudyTexts.get("Study.retry"), () -> download(again));
          }
        });
  }
}
