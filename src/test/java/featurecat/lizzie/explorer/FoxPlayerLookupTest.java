package featurecat.lizzie.explorer;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Finding a player's Fox account; the accounts below were looked up on Fox on 2026-12-02. */
class FoxPlayerLookupTest {
  private final List<String> asked = new ArrayList<>();

  private FoxPlayerLookup.Finder fox(Map<String, FoxPlayerLookup.Account> accounts) {
    return name -> {
      asked.add(name);
      return accounts.get(name);
    };
  }

  @Test
  void traditionalCharactersConvertToSimplified() {
    assertEquals("申真谞", TraditionalChinese.simplified("申眞諝"));
    assertEquals("金明训", TraditionalChinese.simplified("金明訓"));
    assertEquals("罗玄", TraditionalChinese.simplified("羅玄"));
    assertEquals("许嘉阳", TraditionalChinese.simplified("许嘉阳"));
    assertEquals("星宿老仙 abc", TraditionalChinese.simplified("星宿老仙 abc"));
    // 鋐's simplified form is outside the characters people type; Fox's account is 许皓鋐.
    assertEquals("许皓鋐", TraditionalChinese.simplified("許皓鋐"));
  }

  @Test
  void theProfessionalsAccountWinsOverAnAmateurOfTheSameName() throws IOException {
    String uid =
        FoxPlayerLookup.uid(
            "申眞諝",
            fox(
                Map.of(
                    "申眞諝", new FoxPlayerLookup.Account("5535965", false),
                    "申真谞", new FoxPlayerLookup.Account("137345", true))));
    assertEquals("137345", uid);
    assertEquals(List.of("申眞諝", "申真谞"), asked);
  }

  @Test
  void aNameFoundOnlyInSimplifiedCharactersIsFound() throws IOException {
    String uid =
        FoxPlayerLookup.uid("金明訓", fox(Map.of("金明训", new FoxPlayerLookup.Account("514750", true))));
    assertEquals("514750", uid);
  }

  @Test
  void lookAlikeCompatibilityCharactersAreMadeTheUsualOnes() {
    // 羅 U+F90F as goratings.org writes it, then 玄.
    assertEquals(List.of("羅玄", "罗玄"), FoxPlayerLookup.candidates("\uF90F\u7384"));
  }

  @Test
  void aProfessionalFoundAsTypedNeedsOneLookup() throws IOException {
    String uid =
        FoxPlayerLookup.uid("井山裕太", fox(Map.of("井山裕太", new FoxPlayerLookup.Account("491", true))));
    assertEquals("491", uid);
    assertEquals(List.of("井山裕太"), asked);
  }

  @Test
  void withoutAProfessionalTheAccountAsTypedIsUsedAsBefore() throws IOException {
    String uid =
        FoxPlayerLookup.uid(
            "東方不敗",
            fox(
                Map.of(
                    "東方不敗", new FoxPlayerLookup.Account("1", false),
                    "东方不败", new FoxPlayerLookup.Account("2", false))));
    assertEquals("1", uid);
    assertEquals("", FoxPlayerLookup.uid("nobody", fox(Map.of())));
    assertEquals("", FoxPlayerLookup.uid("  ", fox(Map.of())));
  }
}
