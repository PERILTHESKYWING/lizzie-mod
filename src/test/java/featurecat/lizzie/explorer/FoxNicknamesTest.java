package featurecat.lizzie.explorer;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class FoxNicknamesTest {
  @Test
  void eachLineNamesAPlayerAndTheirNicknames() {
    String text = "柯洁 = 星宿老仙\n# a note\n申真谞＝nick1，nick2、nick3\nno equals sign\n 丁浩 = 丁浩 \n";
    assertEquals(
        Map.of("柯洁", List.of("星宿老仙"), "申真谞", List.of("nick1", "nick2", "nick3"), "丁浩", List.of()),
        FoxNicknames.parse(text));
  }

  @Test
  void aRealNameBringsItsNicknamesAlongOnceEach() {
    String text = "柯洁 = 星宿老仙\n申真谞 = shin, 星宿老仙";
    assertEquals(
        List.of("柯洁", "星宿老仙", "王星昊", "申真谞", "shin"),
        FoxNicknames.expand(List.of("柯洁", "王星昊", "申真谞", "星宿老仙"), text));
    assertEquals(List.of("柯洁"), FoxNicknames.expand(List.of("柯洁"), ""));
  }

  @Test
  void aNameMatchesItsLineInTraditionalOrSimplifiedCharacters() {
    assertEquals(
        List.of("申眞諝", "online-nick"), FoxNicknames.expand(List.of("申眞諝"), "申真谞 = online-nick"));
    assertEquals(
        List.of("申真谞", "online-nick"), FoxNicknames.expand(List.of("申真谞"), "申眞諝 = online-nick"));
  }
}
