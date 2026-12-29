package featurecat.lizzie.gui;

import featurecat.lizzie.logging.LogCategories;
import featurecat.lizzie.phone.PhoneHost;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Desktop;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.datatransfer.StringSelection;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The window that connects a phone: the code to scan, and whether the phone is there. */
final class PhoneDialog extends JDialog {
  private static final Logger LOG = LoggerFactory.getLogger(LogCategories.REMOTE);

  /** The phone's app; the code comes after it. */
  static final String APP = "https://periltheskywing.github.io/lizzie-mod/#pc=";

  private static final int CODE = 300;
  private static final int WORDS = 330;

  /** Where the words of a tick box begin. */
  private static final int INDENT = 24;

  private final PhoneHome home;
  private final JPanel body = new JPanel(new BorderLayout());
  private final JComponent off;
  private final JComponent on;
  private final QrCode code = new QrCode(CODE);
  private final JFontButton copy = new JFontButton(StudyTexts.get("Phone.copy"));
  private final JFontButton renew = new JFontButton(StudyTexts.get("Phone.renew"));
  private final JFontLabel phone = heading(" ");
  private final JFontLabel note = new JFontLabel(" ");
  private final JFontCheckBox away = new JFontCheckBox(StudyTexts.get("Phone.away"));
  private final JFontLabel road = new JFontLabel(" ");
  private final JFontCheckBox always = new JFontCheckBox(StudyTexts.get("Phone.always"));
  private final JFontLabel works = new JFontLabel(" ");
  private final JFontButton power = new JFontButton(StudyTexts.get("Phone.turnOff"));

  PhoneDialog(Window over, PhoneHome home) {
    super(over, StudyTexts.get("Phone.title"), ModalityType.MODELESS);
    this.home = home;
    setDefaultCloseOperation(HIDE_ON_CLOSE);
    body.setBorder(BorderFactory.createEmptyBorder(20, 22, 12, 22));
    off = off();
    on = on();
    JFontButton games = new JFontButton(StudyTexts.get("Phone.games"));
    games.addActionListener(event -> openGames());
    power.addActionListener(event -> home.turn(!home.isOn()));
    JFontButton close = new JFontButton(StudyTexts.get("TsumegoSolve.close"));
    close.addActionListener(event -> setVisible(false));
    JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
    right.add(power);
    right.add(close);
    JPanel buttons = new JPanel(new BorderLayout());
    buttons.setBorder(BorderFactory.createEmptyBorder(8, 22, 16, 14));
    buttons.add(games, BorderLayout.WEST);
    buttons.add(right, BorderLayout.EAST);
    getContentPane().add(body, BorderLayout.CENTER);
    getContentPane().add(buttons, BorderLayout.SOUTH);
    AccessibilitySupport.installEscapeToClose(getRootPane(), this);
    setResizable(false);
    look();
    setLocationRelativeTo(over);
  }

  /** Before the phone may connect: what it is good for, and one button. */
  private JComponent off() {
    JPanel page = column();
    page.add(left(heading(StudyTexts.get("Phone.offHead"))));
    page.add(Box.createVerticalStrut(12));
    page.add(left(words(StudyTexts.get("Phone.offText"), CODE + WORDS)));
    page.add(Box.createVerticalStrut(12));
    page.add(left(works));
    page.add(Box.createVerticalStrut(12));
    page.add(left(words(StudyTexts.get("Phone.firewall"), CODE + WORDS)));
    page.add(Box.createVerticalStrut(20));
    JFontButton start = new JFontButton(StudyTexts.get("Phone.turnOn"));
    AppleStyleSupport.markPrimary(start);
    start.addActionListener(event -> home.turn(true));
    page.add(left(start));
    page.add(Box.createVerticalGlue());
    return page;
  }

  private JComponent on() {
    copy.addActionListener(event -> copy());
    renew.addActionListener(event -> renew());
    away.addActionListener(event -> home.setAway(away.isSelected()));
    always.addActionListener(event -> home.setAlways(always.isSelected()));
    JPanel under = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
    under.add(copy);
    under.add(Box.createHorizontalStrut(8));
    under.add(renew);
    JPanel picture = column();
    picture.add(left(code));
    picture.add(Box.createVerticalStrut(10));
    picture.add(left(under));
    JPanel text = column();
    text.setBorder(BorderFactory.createEmptyBorder(0, 24, 0, 0));
    text.add(left(heading(StudyTexts.get("Phone.onHead"))));
    text.add(Box.createVerticalStrut(10));
    text.add(left(words(StudyTexts.get("Phone.onText"), WORDS)));
    text.add(Box.createVerticalStrut(24));
    text.add(left(phone));
    text.add(Box.createVerticalStrut(6));
    text.add(left(note));
    text.add(Box.createVerticalStrut(24));
    text.add(left(away));
    text.add(Box.createVerticalStrut(2));
    road.setBorder(BorderFactory.createEmptyBorder(0, INDENT, 0, 0));
    text.add(left(road));
    if (home.mayAlways()) {
      text.add(Box.createVerticalStrut(16));
      text.add(left(always));
      text.add(Box.createVerticalStrut(2));
      JFontLabel helper = words(StudyTexts.get("Phone.always.note"), WORDS - INDENT);
      helper.setBorder(BorderFactory.createEmptyBorder(0, INDENT, 0, 0));
      text.add(left(helper));
    }
    text.add(Box.createVerticalGlue());
    JPanel page = new JPanel(new BorderLayout());
    page.add(picture, BorderLayout.WEST);
    page.add(text, BorderLayout.CENTER);
    return page;
  }

  /** Shows how things stand. */
  void look() {
    PhoneHost.State state = home.state();
    boolean on = home.isOn();
    power.setVisible(on);
    boolean open = state.code() != null;
    code.show(open ? APP + state.code() : "");
    copy.setEnabled(open);
    renew.setEnabled(open);
    phone.setText(standing(state));
    note.setText(html(note(state), WORDS));
    away.setSelected(home.isAway());
    road.setText(html(road(state.away()), WORDS - INDENT));
    always.setSelected(home.isAlways());
    boolean closed = home.mayAlways() && home.isAlways();
    String when = StudyTexts.get(closed ? "Phone.works.always" : "Phone.works.open");
    works.setText(html(when, CODE + WORDS));
    show(on ? this.on : off);
  }

  private void show(JComponent page) {
    if (page.getParent() != body) {
      body.removeAll();
      body.add(page);
    }
    pack();
  }

  static String standing(PhoneHost.State state) {
    return switch (state.phones()) {
      case 0 -> StudyTexts.get("Phone.waiting");
      case 1 -> StudyTexts.get("Phone.one");
      default -> StudyTexts.get("Phone.more", state.phones());
    };
  }

  static String note(PhoneHost.State state) {
    if (state.taken()) return StudyTexts.get("Phone.taken");
    if (state.failure() != null) return StudyTexts.get("Phone.failed", state.failure());
    return state.lasting() ? StudyTexts.get("Phone.open") : StudyTexts.get("Phone.notKept");
  }

  static String road(PhoneHost.Away away) {
    return switch (away) {
      case OFF -> "";
      case LOOKING -> StudyTexts.get("Phone.away.looking");
      case WORKS -> StudyTexts.get("Phone.away.works");
      case TAILNET -> StudyTexts.get("Phone.away.tailnet");
      case CALLS -> StudyTexts.get("Phone.away.calls");
      case NO_DOOR -> StudyTexts.get("Phone.away.noDoor");
      case SHARED -> StudyTexts.get("Phone.away.shared");
    };
  }

  private void copy() {
    String code = home.state().code();
    if (code == null) return;
    Toolkit.getDefaultToolkit()
        .getSystemClipboard()
        .setContents(new StringSelection(APP + code), null);
    copy.setText(StudyTexts.get("Phone.copied"));
    javax.swing.Timer back =
        new javax.swing.Timer(1600, event -> copy.setText(StudyTexts.get("Phone.copy")));
    back.setRepeats(false);
    back.start();
  }

  private void renew() {
    int answer =
        JOptionPane.showConfirmDialog(
            this,
            StudyTexts.get("Phone.renewAsk"),
            StudyTexts.get("Phone.renew"),
            JOptionPane.OK_CANCEL_OPTION,
            JOptionPane.QUESTION_MESSAGE);
    if (answer == JOptionPane.OK_OPTION) home.renew();
  }

  private void openGames() {
    Path folder = home.games();
    try {
      Files.createDirectories(folder);
      Desktop.getDesktop().open(folder.toFile());
    } catch (IOException | RuntimeException e) {
      LOG.warn("The folder with the phone's games does not open", e);
      JOptionPane.showMessageDialog(this, folder.toString());
    }
  }

  private static JPanel column() {
    JPanel page = new JPanel();
    page.setLayout(new BoxLayout(page, BoxLayout.Y_AXIS));
    return page;
  }

  private static <T extends JComponent> T left(T part) {
    part.setAlignmentX(Component.LEFT_ALIGNMENT);
    return part;
  }

  private static JFontLabel heading(String text) {
    JFontLabel label = new JFontLabel(text);
    label.setFont(label.getFont().deriveFont(Font.BOLD, label.getFont().getSize2D() + 5));
    return label;
  }

  private static JFontLabel words(String text, int width) {
    return new JFontLabel(html(text, width));
  }

  private static String html(String text, int width) {
    String safe = text.replace("&", "&amp;").replace("<", "&lt;");
    return "<html><body style='width:" + width + "px'>" + safe + "</body></html>";
  }
}
