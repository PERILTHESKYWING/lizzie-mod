package featurecat.lizzie.teacher;

import java.awt.Component;
import java.io.IOException;
import java.util.List;
import java.util.Optional;

/**
 * The language model chosen in the AI commentary settings, for other features to talk to. They
 * share its address, account and key, which stay in here.
 */
public final class TeacherChat {
  /** A model that can be talked to. */
  public static final class Model {
    private final CommentaryClient client;
    private final String name;

    private Model(CommentaryClient client, String name) {
      this.client = client;
      this.name = name;
    }

    public String name() {
      return name;
    }

    /** Sends the talk so far and waits for the whole reply. */
    public String reply(
        List<TeacherLlmClient.Message> talk, TeacherLlmClient.Cancellation cancellation)
        throws IOException, InterruptedException {
      return client.stream(talk, cancellation, text -> {});
    }
  }

  /** Has the key when it was only given for this session. */
  private volatile TeacherSettings given;

  /**
   * The model as it is set up now, or empty when there is none yet. Reads the key from the system's
   * store, so it is not for the event thread.
   */
  public Optional<Model> connect() throws IOException {
    Optional<Model> saved = connect(TeacherSettings.createDefault());
    return saved.isPresent() || given == null ? saved : connect(given);
  }

  /** Opens the AI commentary settings; true when they were saved. */
  public boolean setUp(Component parent) {
    TeacherSettings settings = TeacherSettings.createDefault();
    boolean saved = TeacherSettingsDialog.show(parent, settings);
    if (saved) given = settings;
    return saved;
  }

  static Optional<Model> connect(TeacherSettings settings) throws IOException {
    TeacherSettings.Snapshot now = settings.load();
    if (now.provider == TeacherSettings.Provider.CHATGPT) {
      settings.refreshChatGptAccount();
      ChatGptSessions.Account account = settings.chatGptAccount();
      if (account == null || !account.signedIn || !account.authorized || account.model.isBlank()) {
        return Optional.empty();
      }
      return Optional.of(
          new Model(
              new ChatGptCommentaryClient(settings.chatGpt(), account.id, account.model),
              account.model));
    }
    Optional<String> key = settings.apiKey();
    boolean chosen =
        now.provider == TeacherSettings.Provider.API_KEY
            && key.isPresent()
            && !now.baseUrl.isBlank()
            && !now.model.isBlank();
    return chosen
        ? Optional.of(new Model(new TeacherLlmClient(now.baseUrl, key.get(), now.model), now.model))
        : Optional.empty();
  }
}
