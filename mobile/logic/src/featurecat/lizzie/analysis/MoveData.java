package featurecat.lizzie.analysis;

import java.util.List;

/** The phone's stand-in for a candidate move of the desktop: the part the training logic reads. */
public final class MoveData {
  public String coordinate;
  public int playouts;
  public double winrate;
  public double policy;
  public double scoreMean;
  public boolean scoreMeanIsBlackPerspective;
  public int order;
  public boolean isKataData;
  public List<String> variation;
}
