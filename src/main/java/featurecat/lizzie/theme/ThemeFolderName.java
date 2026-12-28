package featurecat.lizzie.theme;

/** The folder a theme gets for the name the player typed. */
public final class ThemeFolderName {
  private ThemeFolderName() {}

  /** Without what no folder can be called; empty when no name is left. */
  public static String of(String typed) {
    if (typed == null) return "";
    String name = typed.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", " ").replaceAll("\\s+", " ");
    return name.replaceAll("^[ .]+|[ .]+$", "");
  }
}
