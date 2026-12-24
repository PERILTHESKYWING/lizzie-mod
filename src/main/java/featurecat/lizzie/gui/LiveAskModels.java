package featurecat.lizzie.gui;

import featurecat.lizzie.ask.AskAi;
import featurecat.lizzie.teacher.TeacherChat;
import featurecat.lizzie.teacher.TeacherLlmClient;
import java.awt.Component;
import java.io.IOException;
import java.util.List;
import java.util.Optional;

/** The model of the AI commentary settings. */
final class LiveAskModels implements AskModels {
  private final TeacherChat chat = new TeacherChat();

  @Override
  public Optional<Talk> connect() throws IOException {
    return chat.connect().map(LiveAskModels::talk);
  }

  private static Talk talk(TeacherChat.Model model) {
    return new Talk() {
      private volatile TeacherLlmClient.Cancellation running;

      @Override
      public String reply(List<AskAi.Turn> talk) throws IOException, InterruptedException {
        TeacherLlmClient.Cancellation cancellation = new TeacherLlmClient.Cancellation();
        running = cancellation;
        return model.reply(
            talk.stream().map(t -> new TeacherLlmClient.Message(t.role(), t.text())).toList(),
            cancellation);
      }

      @Override
      public void stop() {
        TeacherLlmClient.Cancellation now = running;
        if (now != null) now.cancel();
      }
    };
  }

  @Override
  public boolean setUp(Component parent) {
    return chat.setUp(parent);
  }
}
