package org.slf4j;

public final class LoggerFactory {
  private LoggerFactory() {}

  public static Logger getLogger(Class<?> of) {
    return new Logger(of.getSimpleName());
  }
}
