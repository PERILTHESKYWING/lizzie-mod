package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class StudyNoticeTest {
  @Test
  void aButtonWithTheSameWordsDoesWhatTheLastMessageSaid() throws Exception {
    List<String> done = new ArrayList<>();
    StudyEdt.run(
        () -> {
          StudyNotice notice = new StudyNotice((progress, end) -> {});
          notice.show("No network.", "Try again", () -> done.add("download"));
          notice.show("No engine.", "Try again", () -> done.add("ask"));
          notice.button().doClick(0);
        });
    assertEquals(List.of("ask"), done);
  }
}
