package featurecat.lizzie.phoneapp;

import org.teavm.jso.JSBody;
import org.teavm.jso.JSObject;
import org.teavm.jso.JSProperty;
import org.teavm.jso.core.JSArrayReader;
import org.teavm.jso.typedarrays.Uint8Array;

/** A node of the page's game record, see {@code kifu.js}. */
public abstract class JsNode implements JSObject {
  @JSProperty
  public abstract JsNode getParent();

  @JSProperty("next")
  public abstract JSArrayReader<JsNode> getBranches();

  @JSProperty
  public abstract int getNumber();

  @JSProperty
  public abstract int getToMove();

  @JSProperty
  public abstract JsMove getMove();

  @JSProperty
  public abstract JsBoard getBoard();

  @JSProperty
  public abstract JsAnalysis getAnalysis();

  /** A number of its own, given at the first question. */
  @JSBody(
      params = "node",
      script = "return node.id || (node.id = window.lizzieNodes = (window.lizzieNodes || 0) + 1);")
  public static native int id(JsNode node);

  public interface JsMove extends JSObject {
    @JSProperty
    int getPoint();

    @JSProperty
    int getColour();
  }

  public interface JsBoard extends JSObject {
    @JSProperty
    int getSize();

    @JSProperty
    Uint8Array getStones();

    /** Stones each side took, by its colour. */
    @JSProperty
    JSArrayReader<org.teavm.jso.core.JSNumber> getTaken();
  }

  /** The win rate and the score of the position are Black's, those of a move the mover's. */
  public interface JsAnalysis extends JSObject {
    @JSProperty
    int getVisits();

    @JSProperty
    double getWinrate();

    @JSProperty
    double getScore();

    @JSProperty
    JSArrayReader<JsCandidate> getMoves();
  }

  public interface JsCandidate extends JSObject {
    @JSProperty
    int getPoint();

    @JSProperty
    int getVisits();

    @JSProperty
    double getWinrate();

    @JSProperty
    double getScore();

    @JSProperty
    double getPrior();

    @JSProperty
    JSArrayReader<org.teavm.jso.core.JSNumber> getPv();
  }
}
