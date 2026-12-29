package featurecat.lizzie.update;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;

class AtSignInTest {
  private static class Fake implements AtSignIn.Registry {
    final Map<String, String> values = new HashMap<>();
    int writes;

    @Override
    public String get(String key, String name) {
      return values.get(key + "|" + name);
    }

    @Override
    public void set(String key, String name, String value) {
      writes++;
      values.put(key + "|" + name, value);
    }

    @Override
    public void delete(String key, String name) {
      writes++;
      values.remove(key + "|" + name);
    }
  }

  private static final String KEY = "Software\\Microsoft\\Windows\\CurrentVersion\\Run|helper";

  @Test
  void theEntryIsWrittenWhenItChangesAndGoesAgain() {
    Fake registry = new Fake();
    AtSignIn entry = new AtSignIn("helper", registry);
    entry.stop();
    assertEquals(0, registry.writes);
    assertTrue(entry.run("\"C:\\Go\\Lizzie.exe\" --helper"));
    assertTrue(entry.run("\"C:\\Go\\Lizzie.exe\" --helper"));
    assertEquals(1, registry.writes);
    assertTrue(entry.run("\"D:\\Go\\Lizzie.exe\" --helper"));
    assertEquals(Map.of(KEY, "\"D:\\Go\\Lizzie.exe\" --helper"), registry.values);
    entry.stop();
    assertTrue(registry.values.isEmpty());
  }

  @Test
  void aRegistryThatRefusesIsNoReasonToStop() {
    AtSignIn entry =
        new AtSignIn(
            "helper",
            new Fake() {
              @Override
              public String get(String key, String name) {
                throw new UnsatisfiedLinkError("no such call");
              }
            });
    assertFalse(entry.run("Lizzie.exe"));
    entry.stop();
  }

  @Test
  void outsideThePackagedAppNothingIsTouched() {
    AtSignIn entry = new AtSignIn("helper");
    assertFalse(entry.run("Lizzie.exe"));
    entry.stop();
  }

  @Test
  @EnabledOnOs(OS.WINDOWS)
  void windowsTakesTheEntry() {
    String name = "LizzieYzy test " + ProcessHandle.current().pid();
    AtSignIn.Registry registry = new AtSignIn.WindowsRegistry();
    AtSignIn entry = new AtSignIn(name, registry);
    String key = "Software\\Microsoft\\Windows\\CurrentVersion\\Run";
    try {
      assertTrue(entry.run("cmd /c rem"));
      assertEquals("cmd /c rem", registry.get(key, name));
    } finally {
      entry.stop();
    }
    assertEquals(null, registry.get(key, name));
  }
}
