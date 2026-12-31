package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.ghost.Ghost;
import featurecat.lizzie.ghost.GhostMaker;
import featurecat.lizzie.ghost.GhostMatch;
import featurecat.lizzie.ghost.GhostMatch.Part;
import featurecat.lizzie.ghost.GhostStyle;
import featurecat.lizzie.training.Reading;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import javax.swing.JScrollPane;

/**
 * What a ghost is made of and how it plays: how strong it is, held against its player, the games it
 * learns from, and whose openings it plays.
 */
final class GhostSheet {
  /** Of fewer moves than this, who guessed more of them is luck. */
  private static final int GUESSES = 400;

  private static final String ABOVE_KEY = "ghost-above";
  private static final String MINE_KEY = "ghost-as-me";
  private static final String GAMES_KEY = "ghost-games";
  private static final String OPENINGS_KEY = "ghost-openings";

  /** How many of the newest games it may learn from. */
  private static final int[] GAMES = {100, 500, GhostMaker.ALL};

  private static final Part[] PARTS = Part.values();

  /** With fewer moves of a part of the game one mistake decides what it says. */
  private static final int SHOWN = 30;

  private final StudySettings settings;
  private final boolean measures;
  private final Runnable strengthPicked;
  private final StudyColumn view = new StudyColumn(StudyUi.PAD);
  private final StudyText headline = new StudyText("", StudyUi.LARGE, true, StudyUi.TEXT);
  private final StudyChoice above;
  private final StudyChoice whose;
  private final StudyText measuring = StudyText.body("");
  private final Bar bar = new Bar();
  private final GhostNumbers losses;
  private final StudyText counted = StudyText.muted("");
  private final StudyChoice games;
  private final StudyText learnt = StudyText.muted("");
  private final StudyChoice openings;
  private final StudyChoice hisOpenings;
  private final GhostNumbers guesses =
      new GhostNumbers(StudyTexts.get("Study.ghost.guesses"), GhostNumbers::percent);
  private Ghost ghost;

  /** The user's own ghost, for one that should be as strong as they are; null while unknown. */
  private Ghost me;

  /**
   * @param measures whether moves are counted here; without KataGo at work a rank has to do
   * @param strengthPicked runs when the ghost should be as strong as somebody else
   * @param gamesPicked runs when it should learn from more games, or fewer
   */
  GhostSheet(
      StudySettings settings, boolean measures, Runnable strengthPicked, Runnable gamesPicked) {
    this.settings = settings;
    this.measures = measures;
    this.strengthPicked = strengthPicked;
    above =
        new StudyChoice(
            place -> put(ABOVE_KEY, place), StudyTexts.get("Study.ghost.equal"), "+1", "+2", "+3");
    whose =
        new StudyChoice(
            place -> put(MINE_KEY, place == 1),
            StudyTexts.get("Study.ghost.theirs"),
            StudyTexts.get("Study.ghost.yours"));
    losses =
        new GhostNumbers(
            StudyTexts.get("Study.ghost.lost"),
            GhostNumbers::points,
            StudyTexts.get("Study.puzzle.opening"),
            StudyTexts.get("Study.ghost.middle"),
            StudyTexts.get("Study.puzzle.end"));
    games =
        new StudyChoice(
            place -> {
              settings.put(GAMES_KEY, place);
              gamesPicked.run();
            },
            StudyTexts.get("Study.ghost.newest", GAMES[0]),
            StudyTexts.get("Study.ghost.newest", GAMES[1]),
            StudyTexts.get("Study.ghost.all"));
    openings = openings("Study.ghost.yours");
    hisOpenings = openings("Study.ghost.theirs");
    view.put(label("Study.ghost.strength"), 4);
    view.put(above.view(), 8);
    view.put(whose.view(), 8);
    view.put(headline, 14);
    view.put(measuring, 16);
    view.put(bar, 10);
    view.put(losses, 14);
    view.put(counted, 8);
    view.put(label("Study.ghost.learns"), 24);
    view.put(games.view(), 8);
    view.put(learnt, 8);
    view.put(label("Study.ghost.openings"), 24);
    view.put(openings.view(), 8);
    view.put(hisOpenings.view(), 8);
    view.put(guesses, 24);
    view.setBorder(javax.swing.BorderFactory.createEmptyBorder(0, 0, 12, 0));
  }

  private StudyChoice openings(String own) {
    return new StudyChoice(
        place -> put(OPENINGS_KEY, place == 0),
        StudyTexts.get(own),
        StudyTexts.get("Study.ghost.any"));
  }

  private static StudyText label(String key) {
    return new StudyText(StudyTexts.get(key), StudyUi.BODY, true, StudyUi.TEXT);
  }

  private void put(String key, Object value) {
    settings.put(key, value);
    show();
    if (key.equals(MINE_KEY)) strengthPicked.run();
  }

  JScrollPane scrolling() {
    return view.scrolling();
  }

  /** So many of the newest games the ghost learns from. */
  int most() {
    return GAMES[Math.max(0, Math.min(GAMES.length - 1, settings.number(GAMES_KEY, 2)))];
  }

  private int above() {
    return Math.max(0, Math.min(3, settings.number(ABOVE_KEY, 0)));
  }

  /** Whether somebody else's ghost should be as strong as the user. */
  boolean isAsStrongAsMe() {
    return ghost != null && !ghost.own() && settings.on(MINE_KEY, false);
  }

  private boolean playsOpenings() {
    return settings.on(OPENINGS_KEY, true);
  }

  /** The ghost as the AI Coach's opponent. */
  GhostStyle style() {
    if (ghost.own()) return new GhostStyle(ghost, ghost, above(), playsOpenings());
    return new GhostStyle(ghost, isAsStrongAsMe() ? me() : ghost, 0, playsOpenings());
  }

  private Ghost me() {
    return me != null ? me : new Ghost("", settings.rank(), false, null);
  }

  void show(Ghost value) {
    ghost = value;
    show();
  }

  /** The user's own ghost, once it is there. */
  void showMe(Ghost value) {
    me = value;
    show();
  }

  private void show() {
    if (ghost == null) return;
    boolean own = ghost.own();
    boolean asMe = isAsStrongAsMe();
    above.show(above());
    above.view().setVisible(own);
    whose.show(asMe ? 1 : 0);
    whose.view().setVisible(!own);
    games.show(Math.max(0, Math.min(GAMES.length - 1, settings.number(GAMES_KEY, 2))));
    openings.show(playsOpenings() ? 0 : 1);
    openings.view().setVisible(own);
    hisOpenings.show(playsOpenings() ? 0 : 1);
    hisOpenings.view().setVisible(!own);
    GhostStyle style = style();
    headline.setText(headline(style));
    showMatch(style);
    learnt.setText(learnt(ghost));
    GhostMatch match = ghost.match();
    guesses.setVisible(match.moves() >= GUESSES);
    guesses.show(
        ghost.professional() ? StudyTexts.get("Study.ghost.pro") : ghost.level().label(),
        new double[] {match.usual()},
        new double[] {match.guessed()});
    StudyPanel.refresh(view);
  }

  /** How strong the ghost is, in words. */
  static String headline(GhostStyle style) {
    if (style.above() == 1) return StudyTexts.get("Study.ghost.above.one");
    if (style.above() > 1) return StudyTexts.get("Study.ghost.above", style.above());
    Ghost like = style.like();
    if (like.match().isKnown()) {
      return like.own()
          ? StudyTexts.get("Study.ghost.exactly")
          : StudyTexts.get("Study.ghost.exactly.other", like.name());
    }
    return like.professional()
        ? StudyTexts.get("Study.ghost.about.pro")
        : StudyTexts.get("Study.ghost.about", like.level().label());
  }

  /** What was found out about that strength, in a sentence. */
  static String found(GhostStyle style) {
    Ghost like = style.like();
    GhostMatch match = like.match();
    if (!match.isKnown()) return StudyTexts.get("Study.ghost.guessed", GhostMatch.ENOUGH);
    String his = GhostNumbers.points(match.player());
    String its = GhostNumbers.points(match.ghost(style.strength().reading()));
    if (his.equals(its)) {
      return like.own()
          ? StudyTexts.get("Study.ghost.found.even", his)
          : StudyTexts.get("Study.ghost.found.even.other", like.name(), his);
    }
    return like.own()
        ? StudyTexts.get("Study.ghost.found", his, its)
        : StudyTexts.get("Study.ghost.found.other", like.name(), his, its);
  }

  /** How strong the ghost is next to the one it is made as strong as, or how far that has come. */
  private void showMatch(GhostStyle style) {
    Ghost like = style.like();
    GhostMatch match = like.match();
    boolean known = match.isKnown();
    boolean counts = !known && measures && !like.games().isEmpty();
    measuring.setVisible(counts);
    bar.setVisible(counts);
    losses.setVisible(known);
    counted.setVisible(known);
    if (counts) {
      measuring.setText(
          StudyTexts.get(
              like.own() ? "Study.ghost.measuring" : "Study.ghost.measuring.other",
              match.moves(),
              GhostMatch.ENOUGH));
      bar.show(match.moves() / (double) GhostMatch.ENOUGH);
    }
    if (!known) return;
    double[] his = new double[PARTS.length + 1];
    double[] ghosts = new double[PARTS.length + 1];
    Reading reading = style.strength().reading();
    his[0] = match.player();
    ghosts[0] = match.ghost(reading);
    for (int i = 0; i < PARTS.length; i++) {
      boolean few = match.moves(PARTS[i]) < SHOWN;
      his[i + 1] = few ? Double.NaN : match.player(PARTS[i]);
      ghosts[i + 1] = few ? Double.NaN : match.ghost(PARTS[i], reading);
    }
    losses.show(like.own() ? StudyTexts.get("Study.ghost.me") : like.name(), his, ghosts);
    counted.setText(
        StudyTexts.get(
            like.own() ? "Study.ghost.counted" : "Study.ghost.counted.other", match.moves()));
  }

  /** How many games it comes from, and since when. */
  static String learnt(Ghost ghost) {
    String oldest = "";
    for (int i = ghost.games().size() - 1; i >= 0 && oldest.isBlank(); i--) {
      GameMetadata info = ghost.games().get(i).game().info();
      oldest = info == null ? "" : info.date();
    }
    int count = ghost.habits().games();
    return oldest.isBlank()
        ? StudyTexts.get("Study.proverbs.games", count)
        : StudyTexts.get("Study.ghost.since", count, oldest);
  }

  /** How far something has come. */
  private static final class Bar extends StudyPart {
    private double share;

    void show(double value) {
      share = Math.max(0, Math.min(1, value));
      repaint();
    }

    @Override
    public Dimension getPreferredSize() {
      return new Dimension(300, 8);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
      Graphics2D g = (Graphics2D) graphics.create();
      try {
        StudyUi.smooth(g);
        g.setColor(StudyUi.RAISED);
        g.fillRoundRect(0, 0, getWidth(), getHeight(), 4, 4);
        g.setColor(StudyUi.MUTED);
        g.fillRoundRect(0, 0, (int) Math.round(share * getWidth()), getHeight(), 4, 4);
      } finally {
        g.dispose();
      }
    }
  }

  // For tests

  String headline() {
    return headline.text();
  }

  StudyChoice aboveChoice() {
    return above;
  }

  StudyChoice whoseChoice() {
    return whose;
  }

  StudyChoice gamesChoice() {
    return games;
  }

  StudyChoice openingsChoice() {
    return ghost.own() ? openings : hisOpenings;
  }

  /** Everything it says about the strength now. */
  String said() {
    StringBuilder said = new StringBuilder();
    for (StudyText part : new StudyText[] {measuring, counted, learnt}) {
      if (part.isVisible() && !part.text().isEmpty()) said.append(part.text()).append('\n');
    }
    for (GhostNumbers part : new GhostNumbers[] {losses, guesses}) {
      if (part.isVisible()) {
        said.append(part.getAccessibleContext().getAccessibleName()).append('\n');
      }
    }
    return said.toString();
  }
}
