package featurecat.lizzie.explorer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A minimal, side-effect free SGF reader used only for building the opening index.
 *
 * <p>The application's {@code SGFParser} is the parser for opening and editing games, but it writes
 * the global board size and Zobrist tables while parsing, needs the global configuration, and
 * silently drops moves its rule settings reject. That makes it unsafe to call from a background
 * indexing thread while the user keeps working, so bulk import uses this reader instead. It only
 * builds a property tree; it never touches application state.
 */
public final class SgfReader {
  /**
   * One SGF node: properties in file order, children in file order (the first is the main line).
   */
  public static final class Node {
    final Map<String, List<String>> properties = new LinkedHashMap<>();
    final List<Node> children = new ArrayList<>(1);

    public String first(String id) {
      List<String> values = properties.get(id);
      return values == null || values.isEmpty() ? null : values.get(0);
    }

    public List<String> all(String id) {
      List<String> values = properties.get(id);
      return values == null ? List.of() : values;
    }

    public boolean has(String id) {
      return properties.containsKey(id);
    }

    public List<Node> children() {
      return children;
    }

    /** This node and its main line (first children) as SGF text, without variations. */
    public String toMainLineSgf() {
      return toMainLineSgf(0);
    }

    /** The main line up to and including its {@code maxMoves}-th move (0: the whole line). */
    public String toMainLineSgf(int maxMoves) {
      StringBuilder sb = new StringBuilder("(");
      int moves = 0;
      for (Node n = this; n != null; n = n.children.isEmpty() ? null : n.children.get(0)) {
        if (maxMoves > 0 && moves == maxMoves && (n.has("B") || n.has("W"))) break;
        if (n.has("B") || n.has("W")) moves++;
        sb.append(';');
        for (Map.Entry<String, List<String>> e : n.properties.entrySet()) {
          sb.append(e.getKey());
          for (String v : e.getValue()) {
            sb.append('[').append(v.replace("\\", "\\\\").replace("]", "\\]")).append(']');
          }
        }
      }
      return sb.append(')').toString();
    }

    /** Adds a value to the property {@code id}. */
    public void add(String id, String value) {
      properties.computeIfAbsent(id, k -> new ArrayList<>(1)).add(value);
    }
  }

  /** The start of a game: its root node says the size of the board, or what kind of file it is. */
  private static final Pattern ROOT =
      Pattern.compile(
          "\\(\\s*;[^();\\[]*(?:\\[[^\\]]*\\][^();\\[]*)*?(?<![A-Z])(?:GM|FF|SZ)\\s*\\[");

  private final String text;
  private int pos;

  /** The text may end anywhere. */
  private boolean breaksOff;

  private SgfReader(String text) {
    this.text = text;
  }

  /**
   * Parses every game tree in an SGF collection.
   *
   * @return the root node of each game; empty when the text holds no game
   * @throws IllegalArgumentException when the text is not well-formed SGF
   */
  public static List<Node> parse(String text) {
    SgfReader reader = new SgfReader(text);
    List<Node> games = new ArrayList<>();
    while (true) {
      int start = text.indexOf('(', reader.pos);
      if (start < 0) break;
      reader.pos = start;
      Node root = reader.readTree(0);
      if (root != null) games.add(root);
    }
    return games;
  }

  /**
   * Like {@link #parse(String)}, but a game that cannot be read does not cost the others, and one
   * that breaks off, such as the last one of a file that was cut short, is kept as far as it goes.
   *
   * @param broken hears of each game that could not be read
   */
  static List<Node> parseEach(String text, Consumer<IllegalArgumentException> broken) {
    SgfReader reader = new SgfReader(text);
    List<Node> games = new ArrayList<>();
    while (true) {
      int start = text.indexOf('(', reader.pos);
      if (start < 0) return games;
      reader.pos = start + 1;
      reader.skipWhitespace();
      if (!text.startsWith(";", reader.pos) && !text.startsWith("(", reader.pos)) continue;
      reader.pos = start;
      Node root;
      try {
        root = reader.readTree(0);
      } catch (IllegalArgumentException e) {
        Matcher next = ROOT.matcher(text);
        int end = next.find(start + 1) ? next.start() : text.length();
        root = beginning(text.substring(start, end));
        if (root == null) broken.accept(e);
        reader.pos = end;
      }
      if (root != null) games.add(root);
    }
  }

  /** A game that breaks off, as far as it goes; null without a move or when more is wrong. */
  private static Node beginning(String text) {
    SgfReader reader = new SgfReader(text);
    reader.breaksOff = true;
    try {
      Node root = reader.readTree(0);
      for (Node n = root; n != null; n = n.children.isEmpty() ? null : n.children.get(0)) {
        if (n.has("B") || n.has("W")) return root;
      }
      return null;
    } catch (IllegalArgumentException e) {
      return null;
    }
  }

  /** Reads "( sequence subtrees )" and returns the first node of the sequence. */
  private Node readTree(int depth) {
    if (depth > 1_000) throw new IllegalArgumentException("SGF nesting too deep");
    expect('(');
    Node first = null;
    Node last = null;
    while (true) {
      skipWhitespace();
      if (pos >= text.length() && breaksOff) return first;
      if (pos >= text.length()) throw new IllegalArgumentException("Unterminated SGF tree");
      char c = text.charAt(pos);
      if (c == ';') {
        pos++;
        Node node = readProperties();
        if (first == null) first = node;
        else last.children.add(node);
        last = node;
      } else if (c == '(') {
        Node child = readTree(depth + 1);
        if (child != null) {
          if (last == null) {
            // "((;...))": a tree without its own nodes; adopt the subtree.
            first = child;
            last = child;
          } else {
            last.children.add(child);
          }
        }
      } else if (c == ')') {
        pos++;
        return first;
      } else {
        throw new IllegalArgumentException("Unexpected '" + c + "' at " + pos);
      }
    }
  }

  private Node readProperties() {
    Node node = new Node();
    while (true) {
      skipWhitespace();
      if (pos >= text.length()) return node;
      char c = text.charAt(pos);
      if (!Character.isLetter(c)) return node;
      int idStart = pos;
      while (pos < text.length() && Character.isLetter(text.charAt(pos))) pos++;
      // FF[3] allows lower-case letters in identifiers ("PlayerBlack"); keep only capitals.
      StringBuilder id = new StringBuilder();
      for (int i = idStart; i < pos; i++) {
        char ch = text.charAt(i);
        if (Character.isUpperCase(ch)) id.append(ch);
      }
      skipWhitespace();
      boolean any = false;
      while (pos < text.length() && text.charAt(pos) == '[') {
        String value = readValue();
        if (value != null) node.add(id.toString(), value);
        any = true;
        skipWhitespace();
      }
      if (!any && pos >= text.length() && breaksOff) return node;
      if (!any) throw new IllegalArgumentException("Property without value at " + idStart);
    }
  }

  /** A value, or null when the text breaks off in it. */
  private String readValue() {
    expect('[');
    StringBuilder value = new StringBuilder();
    while (pos < text.length()) {
      char c = text.charAt(pos++);
      if (c == '\\' && pos < text.length()) {
        char next = text.charAt(pos++);
        if (next == '\n' || next == '\r') { // soft line break
          if (pos < text.length()
              && (text.charAt(pos) == '\n' || text.charAt(pos) == '\r')
              && text.charAt(pos) != next) pos++;
          continue;
        }
        value.append(next);
      } else if (c == ']') {
        return value.toString();
      } else {
        value.append(c);
      }
    }
    if (breaksOff) return null;
    throw new IllegalArgumentException("Unterminated property value");
  }

  private void skipWhitespace() {
    while (pos < text.length() && Character.isWhitespace(text.charAt(pos))) pos++;
  }

  private void expect(char c) {
    skipWhitespace();
    if (pos >= text.length() || text.charAt(pos) != c) {
      throw new IllegalArgumentException("Expected '" + c + "' at " + pos);
    }
    pos++;
  }
}
