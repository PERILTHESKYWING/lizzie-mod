package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import featurecat.lizzie.analysis.GetFoxRequest;
import org.junit.jupiter.api.Test;

class FoxImportSourceTest {
  @Test
  void aNameInTraditionalCharactersIsTheOneInTheRecords() throws Exception {
    FoxImportSource source =
        new FoxImportSource(
            new GetFoxRequest(null) {
              @Override
              public FoxUser findUser(String name) {
                return name.equals("\u5f20\u4e09") ? new FoxUser("7", name, false) : null;
              }
            });
    assertEquals("7", source.findUid("\u5f35\u4e09"));
    assertEquals("\u5f20\u4e09", source.nick("\u5f35\u4e09", "7"));
    assertEquals("me", source.nick("me", "8"));
  }
}
