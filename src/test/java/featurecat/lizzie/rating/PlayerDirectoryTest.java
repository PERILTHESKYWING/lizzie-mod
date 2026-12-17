package featurecat.lizzie.rating;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class PlayerDirectoryTest {
  private final PlayerDirectory plain = PlayerDirectory.of(List.of(), List.of());

  @Test
  void spellingsOfOneNameAreOnePlayer() {
    String keJie = plain.id("柯洁");
    assertEquals(keJie, plain.id("柯潔"));
    assertEquals(keJie, plain.id(" 柯洁 九段"));
    assertEquals(keJie, plain.id("柯洁9段"));
    assertEquals(keJie, plain.id("柯洁 (中国)"));
    String latin = plain.id("Ke Jie");
    assertEquals(latin, plain.id("ke jie"));
    assertEquals(latin, plain.id("KeJie"));
    assertEquals(latin, plain.id("Ke-Jie 9p"));
    assertEquals(latin, plain.id("Ｋｅ Ｊｉｅ"));
    assertEquals(latin, plain.id("Ke Jie [9d]"));
    assertEquals(plain.id("李志贤"), plain.id("李志賢(男)"));
    assertEquals(plain.id("申真谞"), plain.id("申眞諝"));
  }

  @Test
  void differentNamesStayApartAndRanksGluedToLatinNamesAreKept() {
    assertNotEquals(plain.id("柯洁"), plain.id("Ke Jie"));
    assertNotEquals(plain.id("abc"), plain.id("abc9d"));
    assertNotEquals(plain.id("星宿老仙"), plain.id("古力"));
  }

  @Test
  void placeholdersBelongToNobody() {
    for (String name : new String[] {"", "  ", "Black", "white", "黑方", "白", "?", "棋手", null}) {
      assertEquals("", plain.id(name), String.valueOf(name));
    }
  }

  @Test
  void nameListsJoinAccountsAndGiveTheRealName() {
    PlayerDirectory d =
        PlayerDirectory.of(List.of("柯洁 = 潜伏, Ke Jie"), List.of("古力 = 星宿老仙 另一个\n# comment\n"));

    assertEquals(d.id("古力"), d.id("星宿老仙"));
    assertEquals(d.id("古力"), d.id("另一个"));
    assertEquals(d.id("柯洁"), d.id("潜伏"));
    assertEquals(d.id("柯潔"), d.id("ke jie"));
    assertNotEquals(d.id("古力"), d.id("柯洁"));
    assertEquals("古力", d.preferredName(d.id("星宿老仙")));
    assertEquals("柯洁", d.preferredName(d.id("潜伏")));
    assertEquals("", d.preferredName(d.id("someone")));
  }

  @Test
  void linesSharingANameJoinIntoOnePlayer() {
    PlayerDirectory d = PlayerDirectory.of(List.of("Ann = Bob", "Cid ＝ Bob；Dan"), List.of());

    assertEquals(d.id("Ann"), d.id("Cid"));
    assertEquals(d.id("Ann"), d.id("dan"));
    assertEquals("Ann", d.preferredName(d.id("Bob")));
  }
}
