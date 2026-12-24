package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.FoxNicknames;
import featurecat.lizzie.explorer.OpeningExplorerSettings;
import featurecat.lizzie.explorer.OpeningImporter;
import java.awt.Component;
import java.awt.FlowLayout;
import java.text.MessageFormat;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;

/** The opening explorer's "Fox accounts…" form: accounts, how many games, dates, options. */
final class FoxImportDialog {
  /** Moves kept per game when "only the first moves" is ticked. */
  static final int FIRST_MOVES = 100;

  /** Records downloaded at the same time, like a browser's connections to one site. */
  static final int DOWNLOADS = 6;

  static final int MAX_GAMES_PER_ACCOUNT = 5000;

  /** What the user chose. */
  record Choice(List<String> accounts, String collection, OpeningImporter.FoxOptions options) {}

  private final Function<String, String> text;
  private final TopPlayersDialog.Source topPlayers;

  /**
   * @param text looks up {@code OpeningExplorer.*} strings by their short key
   */
  FoxImportDialog(Function<String, String> text) {
    this(text, new GoRatingsSource());
  }

  FoxImportDialog(Function<String, String> text, TopPlayersDialog.Source topPlayers) {
    this.text = text;
    this.topPlayers = topPlayers;
  }

  /**
   * Shows the form until it is cancelled or filled in correctly, and remembers the answers in
   * {@code settings} (the caller saves them).
   *
   * @return the choice, or null when cancelled or no account was named
   */
  Choice show(
      Component parent,
      OpeningExplorerSettings settings,
      List<String> collectionNames,
      String suggestedCollection) {
    JTextField accounts = new JTextField(settings.lastFoxAccounts, 22);
    String[] nicknames = {settings.foxNicknames};
    JButton editNicknames = new JFontButton(text.apply("foxNicknames"));
    editNicknames.addActionListener(
        e -> {
          String edited = editNicknames(editNicknames, nicknames[0]);
          if (edited != null) nicknames[0] = edited;
        });
    JButton pickTopPlayers = new JFontButton(text.apply("foxTopPlayers"));
    pickTopPlayers.addActionListener(
        e -> {
          List<String> picked = new TopPlayersDialog(text, topPlayers).show(pickTopPlayers);
          if (!picked.isEmpty()) accounts.setText(withAccounts(accounts.getText(), picked));
        });
    JPanel nicknameRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
    nicknameRow.add(pickTopPlayers);
    nicknameRow.add(editNicknames);
    JSpinner games =
        new JSpinner(
            new SpinnerNumberModel(
                Math.max(1, Math.min(MAX_GAMES_PER_ACCOUNT, settings.foxGamesPerAccount)),
                1,
                MAX_GAMES_PER_ACCOUNT,
                50));
    JPanel gamesRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
    gamesRow.add(games);
    JTextField from = new JTextField(settings.foxFrom, 10);
    JTextField to = new JTextField(settings.foxTo, 10);
    JPanel dates = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
    dates.add(from);
    dates.add(new JLabel("–"));
    dates.add(to);
    JCheckBox firstMoves =
        new JFontCheckBox(format("foxFirstMoves", FIRST_MOVES), settings.foxFirstMovesOnly);
    JCheckBox perYear = new JFontCheckBox(text.apply("foxPerYear"), settings.foxCollectionPerYear);
    JCheckBox linked = new JFontCheckBox(text.apply("foxLinked"), settings.foxLinkedAccounts);
    JComboBox<String> collection = new JComboBox<>();
    collection.setEditable(true);
    for (String name : collectionNames) collection.addItem(name);
    collection.setSelectedItem(suggestedCollection);
    Object[] form = {
      text.apply("foxAccounts"),
      accounts,
      nicknameRow,
      linked,
      text.apply("foxGames"),
      gamesRow,
      text.apply("foxDates"),
      dates,
      firstMoves,
      perYear,
      text.apply("collectionPrompt"),
      collection
    };
    while (true) {
      int answer =
          JOptionPane.showConfirmDialog(
              parent,
              form,
              text.apply("importFox"),
              JOptionPane.OK_CANCEL_OPTION,
              JOptionPane.PLAIN_MESSAGE);
      if (answer != JOptionPane.OK_OPTION) return null;
      List<String> names = accountNames(accounts.getText());
      Object selected = collection.getEditor().getItem();
      String collectionName = selected == null ? "" : selected.toString().trim();
      if (names.isEmpty() || collectionName.isEmpty()) {
        warn(parent, text.apply("foxMissing"));
        continue;
      }
      LocalDate first;
      LocalDate last;
      try {
        first = parseDate(from.getText());
        last = parseDate(to.getText());
      } catch (DateTimeParseException e) {
        warn(parent, format("foxBadDate", e.getParsedString()));
        continue;
      }
      if (first != null && last != null && first.isAfter(last)) {
        LocalDate swap = first;
        first = last;
        last = swap;
      }
      settings.lastFoxAccounts = String.join(", ", names);
      settings.foxNicknames = nicknames[0];
      settings.foxGamesPerAccount = (Integer) games.getValue();
      settings.foxFrom = first == null ? "" : first.toString();
      settings.foxTo = last == null ? "" : last.toString();
      settings.foxFirstMovesOnly = firstMoves.isSelected();
      settings.foxCollectionPerYear = perYear.isSelected();
      settings.foxLinkedAccounts = linked.isSelected();
      return new Choice(
          FoxNicknames.expand(names, settings.foxNicknames), collectionName, options(settings));
    }
  }

  private void warn(Component parent, String message) {
    JOptionPane.showMessageDialog(
        parent, message, text.apply("importFox"), JOptionPane.WARNING_MESSAGE);
  }

  /** Edits the nickname list; null when cancelled. */
  private String editNicknames(Component parent, String current) {
    JTextArea area = new JTextArea(current, 10, 32);
    area.setLineWrap(false);
    JLabel help =
        new JLabel(
            "<html><body style='width:280px'>" + escape(format("foxNicknamesHelp", "古力 = 星宿老仙")));
    int answer =
        JOptionPane.showConfirmDialog(
            parent,
            new Object[] {help, new JScrollPane(area)},
            text.apply("foxNicknames"),
            JOptionPane.OK_CANCEL_OPTION,
            JOptionPane.PLAIN_MESSAGE);
    return answer == JOptionPane.OK_OPTION ? area.getText().strip() : null;
  }

  private static String escape(String s) {
    return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
  }

  /** The import options the remembered answers stand for. */
  static OpeningImporter.FoxOptions options(OpeningExplorerSettings settings) {
    return new OpeningImporter.FoxOptions(
        Math.min(MAX_GAMES_PER_ACCOUNT, settings.foxGamesPerAccount),
        settings.foxFrom.isBlank() ? null : LocalDate.parse(settings.foxFrom),
        settings.foxTo.isBlank() ? null : LocalDate.parse(settings.foxTo),
        settings.foxFirstMovesOnly ? FIRST_MOVES : 0,
        settings.foxCollectionPerYear,
        DOWNLOADS,
        settings.foxLinkedAccounts);
  }

  /** The accounts typed followed by {@code added} ones not typed yet, as the field shows them. */
  static String withAccounts(String typed, List<String> added) {
    List<String> names = accountNames(typed == null ? "" : typed);
    for (String name : added) if (!names.contains(name)) names.add(name);
    return String.join(", ", names);
  }

  /** Account names separated by commas, semicolons, spaces or Chinese list marks. */
  static List<String> accountNames(String text) {
    List<String> names = new ArrayList<>();
    for (String part : text.split("[,;，、\\s]+")) {
      if (!part.isBlank()) names.add(part.trim());
    }
    return names;
  }

  /** A yyyy-mm-dd date (single-digit months and days, and / or . separators, are fine) or null. */
  static LocalDate parseDate(String value) {
    String v = value == null ? "" : value.trim();
    if (v.isEmpty()) return null;
    String[] parts = v.split("[-/.]");
    if (parts.length != 3) throw new DateTimeParseException("not a date", v, 0);
    try {
      return LocalDate.of(
          Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
    } catch (RuntimeException e) {
      throw new DateTimeParseException("not a date", v, 0, e);
    }
  }

  private String format(String key, Object... args) {
    return MessageFormat.format(text.apply(key), args);
  }
}
