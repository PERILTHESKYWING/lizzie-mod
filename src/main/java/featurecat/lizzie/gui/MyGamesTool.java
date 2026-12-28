package featurecat.lizzie.gui;

import featurecat.lizzie.mygames.MyGame;
import featurecat.lizzie.mygames.MyGames;
import java.awt.BorderLayout;
import java.time.LocalDate;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JPanel;

/**
 * "My Fox games": the player's name, once, and then their finished games, analysed. A click puts a
 * game on the board, where its biggest mistakes can be played again.
 */
final class MyGamesTool implements StudyTool {
  /** What the list does with a game. */
  interface Opener {
    void open(MyGame game);

    /** Starts a round of Grill Me on the biggest mistakes of the game on the board. */
    void grill(MyGame game);

    /** Follows the player of this name from now on. */
    void follow(String name);
  }

  private final MyGames games;
  private final Opener opener;
  private final JPanel view = new JPanel(new BorderLayout());
  private final StudyColumn head = new StudyColumn(StudyUi.PAD);
  private final StudyColumn list = new StudyColumn();
  private final StudyText about = StudyText.body(StudyTexts.get("Study.fox.about"));
  private final StudyField name;
  private final StudyButton find;
  private final StudyText who = new StudyText("", StudyUi.LARGE, true, StudyUi.TEXT);
  private final StudyButton change;
  private final StudyText notice = StudyText.muted("");
  private final StudyButton again;
  private final StudyButton grill;

  /** The player writes a name, although there is one. */
  private boolean changing;

  private String chosen;

  MyGamesTool(MyGames games, Opener opener, String guess) {
    this.games = games;
    this.opener = opener;
    name = new StudyField(guess, this::follow);
    find = StudyButton.main(StudyTexts.get("Study.fox.find"), this::follow);
    change = StudyButton.words(StudyTexts.get("Study.fox.change"), this::change);
    again = StudyButton.plain(StudyTexts.get("Study.retry"), games::look);
    grill = StudyButton.main("", this::grill);
    view.setOpaque(false);
    head.setBorder(BorderFactory.createEmptyBorder(0, 0, 10, 0));
    view.add(head, BorderLayout.NORTH);
    StudyColumn inset = new StudyColumn(StudyUi.PAD - 8);
    inset.put(list, 0);
    view.add(inset.scrolling(), BorderLayout.CENTER);
    StudyColumn foot = new StudyColumn(StudyUi.PAD);
    foot.put(grill, 12);
    foot.setBorder(BorderFactory.createEmptyBorder(0, 0, 16, 0));
    view.add(foot, BorderLayout.SOUTH);
  }

  @Override
  public String title() {
    return StudyTexts.get("Study.fox");
  }

  @Override
  public JComponent view() {
    return view;
  }

  @Override
  public void opened() {
    changing = false;
    show();
  }

  @Override
  public void closed() {}

  /** Marks the game that is on the board, or none. */
  void choose(MyGame game) {
    chosen = game == null ? null : game.id();
    show();
  }

  StudyField nameField() {
    return name;
  }

  StudyButton grillButton() {
    return grill;
  }

  String notice() {
    return notice.isVisible() ? notice.text() : "";
  }

  List<MyGameRow> rows() {
    return java.util.Arrays.stream(list.getComponents())
        .filter(MyGameRow.class::isInstance)
        .map(MyGameRow.class::cast)
        .toList();
  }

  void follow() {
    String wanted = name.getText().trim();
    if (wanted.isEmpty()) return;
    changing = false;
    if (!wanted.equals(games.account())) opener.follow(wanted);
    show();
  }

  private void change() {
    changing = true;
    name.setText(games.account());
    show();
    name.requestFocusInWindow();
    name.selectAll();
  }

  private void grill() {
    for (MyGame game : games.games()) if (game.id().equals(chosen)) opener.grill(game);
  }

  /** Shows the games as they are now. */
  void show() {
    String account = games.account();
    boolean asks = account.isEmpty() || changing;
    // Games come in while the name is written, and a field that is put in anew loses the cursor.
    if (asks && name.getParent() == head) return;
    head.clear();
    list.clear();
    grill.setVisible(false);
    notice.setVisible(false);
    if (asks) {
      head.put(about, 4);
      head.put(name, 18);
      head.put(find, 10);
      StudyPanel.refresh(view);
      return;
    }
    who.setText(account);
    JPanel line = new JPanel(new BorderLayout(12, 0));
    line.setOpaque(false);
    line.add(who, BorderLayout.CENTER);
    line.add(change, BorderLayout.EAST);
    head.put(line, 0);
    List<MyGame> known = games.games();
    Throwable problem = games.problem();
    if (problem != null) say(why(problem, account), true);
    else if (known.isEmpty()) {
      say(StudyTexts.get(games.isLooking() ? "Study.fox.looking" : "Study.fox.none"), false);
    }
    LocalDate today = LocalDate.now();
    for (MyGame game : known) {
      boolean here = game.id().equals(chosen);
      list.put(new MyGameRow(game, games.progress(game), here, today, () -> opener.open(game)), 2);
      if (here && !game.biggest().isEmpty()) {
        grill.setText(MyGameRow.replay(game));
        grill.setVisible(true);
      }
    }
    StudyPanel.refresh(view);
  }

  private void say(String text, boolean retry) {
    notice.setText(text);
    notice.setVisible(true);
    head.put(notice, 14);
    if (retry) head.put(again, 12);
  }

  private static String why(Throwable problem, String account) {
    if (problem instanceof MyGames.NoSuchPlayer) {
      return StudyTexts.get("Study.fox.unknown", account);
    }
    Throwable cause = problem;
    while (cause instanceof java.util.concurrent.CompletionException && cause.getCause() != null) {
      cause = cause.getCause();
    }
    String reason = cause.getLocalizedMessage();
    return StudyTexts.get(
        "Study.fox.failed", reason == null || reason.isBlank() ? cause.toString() : reason);
  }
}
