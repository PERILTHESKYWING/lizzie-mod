package org.mozilla.universalchardet;

/**
 * The phone knows its own files' letters, so it need not guess; the page reads those from outside.
 */
public class UniversalDetector {
  public UniversalDetector(Object listener) {}

  public void handleData(byte[] data, int from, int count) {}

  public void dataEnd() {}

  public String getDetectedCharset() {
    return null;
  }
}
