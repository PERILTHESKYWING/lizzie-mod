package page.awt;

import org.teavm.jso.browser.Window;
import org.teavm.jso.canvas.CanvasRenderingContext2D;
import org.teavm.jso.dom.html.HTMLCanvasElement;
import org.teavm.jso.dom.html.HTMLDocument;

/**
 * The canvases of a component that is many screens high, one below the other. A phone has no canvas
 * that large, so only those near the screen are there.
 */
final class Tiles {
  /** The height of one, in the desktop's pixels. */
  private static final int TALL = 480;

  /** How far beyond the screen they are painted ahead. */
  private static final int AHEAD = 240;

  private final Component of;
  private Tile[] tiles = new Tile[0];
  private double pixels;

  private static final class Tile {
    final HTMLCanvasElement canvas = HTMLDocument.current().createElement("canvas").cast();
    boolean stale = true;
  }

  Tiles(Component of) {
    this.of = of;
    // the page rolls without telling anybody: another part has to be painted
    Window.current().getDocument().addEventListener("scroll", e -> Screen.paint(), true);
  }

  /** A stretch of the component looks different now. */
  void spoil(int y, int height) {
    for (int i = 0; i < tiles.length; i++) {
      if (tiles[i] != null && i * TALL < y + height && (i + 1) * TALL > y) tiles[i].stale = true;
    }
  }

  void paint() {
    int count = (of.getHeight() + TALL - 1) / TALL;
    if (count != tiles.length || pixels != Screen.pixels()) lay(count);
    Rectangle seen = of.onScreen();
    if (seen.height == 0) return;
    for (int i = 0; i < tiles.length; i++) {
      boolean near = i * TALL < seen.y + seen.height + AHEAD && (i + 1) * TALL > seen.y - AHEAD;
      if (!near) {
        drop(i);
        continue;
      }
      if (tiles[i] == null) tiles[i] = tile(i);
      if (tiles[i].stale) paint(i);
    }
  }

  /** The page has another height or its points another size. */
  private void lay(int count) {
    for (int i = 0; i < tiles.length; i++) drop(i);
    tiles = new Tile[count];
    pixels = Screen.pixels();
  }

  private void drop(int i) {
    if (tiles[i] == null) return;
    // a canvas gives its memory back at once only when it is made small
    tiles[i].canvas.setWidth(0);
    tiles[i].canvas.setHeight(0);
    of.element().removeChild(tiles[i].canvas);
    tiles[i] = null;
  }

  private Tile tile(int i) {
    Tile tile = new Tile();
    int across = (int) Math.ceil(of.getWidth() * pixels);
    int down = (int) Math.ceil(TALL * pixels);
    tile.canvas.setWidth(across);
    tile.canvas.setHeight(down);
    double ratio = pixels / Screen.scale();
    tile.canvas.getStyle().setProperty("position", "absolute");
    tile.canvas.getStyle().setProperty("left", "0");
    tile.canvas.getStyle().setProperty("top", Screen.css(i * TALL));
    tile.canvas.getStyle().setProperty("width", across / ratio + "px");
    tile.canvas.getStyle().setProperty("height", down / ratio + "px");
    tile.canvas.getStyle().setProperty("pointer-events", "none");
    of.element().appendChild(tile.canvas);
    return tile;
  }

  private void paint(int i) {
    Tile tile = tiles[i];
    tile.stale = false;
    CanvasRenderingContext2D context = (CanvasRenderingContext2D) tile.canvas.getContext("2d");
    context.setTransform(1, 0, 0, 1, 0, 0);
    context.clearRect(0, 0, tile.canvas.getWidth(), tile.canvas.getHeight());
    Graphics2D g = new Graphics2D(() -> context, pixels);
    g.translate(0, -i * TALL);
    Rectangle part = new Rectangle(0, i * TALL, of.getWidth(), TALL + 1);
    g.clip(part);
    of.paintPart(g, part);
    g.dispose();
  }
}
