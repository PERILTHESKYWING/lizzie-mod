package org.slf4j;

/** Notes for whoever looks into a fault: they go to the browser's console. */
public final class Logger {
  private final String name;

  Logger(String name) {
    this.name = name;
  }

  public void warn(String text, Object... values) {
    StringBuilder line = new StringBuilder(name).append(": ").append(text);
    for (Object value : values) line.append(' ').append(value);
    System.err.println(line);
  }

  public void info(String text, Object... values) {}

  public void debug(String text, Object... values) {}
}
