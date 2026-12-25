package featurecat.lizzie.gui;

import featurecat.lizzie.progress.Progress;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.List;

/** The wall with the name plates; players are added to it on the computer. */
final class PhoneWallPage extends ProgressWallPage {
  private boolean painting;

  PhoneWallPage(Host host) {
    super(host);
  }

  @Override
  void paint(Graphics2D g, int width, int height) {
    painting = true;
    super.paint(g, width, height);
    painting = false;
  }

  /** While it is painted the plaster belongs to the whole wall and rolls with it. */
  @Override
  public Rectangle getVisibleRect() {
    return painting ? new Rectangle(0, 0, 0, 0) : super.getVisibleRect();
  }

  @Override
  void heading(Graphics2D g, int width) {
    List<Progress.Plate> wall = data.wall();
    // the shadows of the leaves would run through the words
    ProgressStyle.card(g, PAD, 8, width - 2.0 * PAD, 80, ProgressStyle.CARD);
    double x = PAD + 16;
    double room = width - 2 * x;
    int players = (int) wall.stream().filter(p -> p.then() == null).count();
    ProgressStyle.fitted(
        g,
        texts.format("of", texts.place(place(wall)), texts.count(players)),
        true,
        28,
        ProgressStyle.TEXT,
        x,
        42,
        room);
    Progress.Plate above = next(wall);
    String next =
        above == null
            ? texts.get("wall.top")
            : texts.format("wall.next", who(above), texts.level(above.level()));
    ProgressStyle.fitted(g, next, false, ProgressStyle.BODY, ProgressStyle.TEXT, x, 71, room);
  }
}
