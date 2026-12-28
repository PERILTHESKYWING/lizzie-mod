package featurecat.lizzie.theme;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ThemeFolderNameTest {
  @Test
  void keepsAnOrdinaryName() {
    assertEquals("My theme 2", ThemeFolderName.of("My theme 2"));
    assertEquals("\u6211\u7684\u4e3b\u9898", ThemeFolderName.of("\u6211\u7684\u4e3b\u9898"));
  }

  @Test
  void leavesOutWhatNoFolderCanBeCalled() {
    assertEquals("Black White", ThemeFolderName.of(" Black/White? "));
    assertEquals("up", ThemeFolderName.of("..\\..\\up."));
  }

  @Test
  void noNameMeansNoTheme() {
    assertEquals("", ThemeFolderName.of(null));
    assertEquals("", ThemeFolderName.of("  "));
    assertEquals("", ThemeFolderName.of(".."));
    assertEquals("", ThemeFolderName.of("???"));
  }
}
