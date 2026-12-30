package autoppt.core.hymns;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.model.HymnBlock;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Typed lyrics and their blocks (functional-spec R1, R5; FR7.6; the block rule of a hymn file,
 * contract C6). Added 2026-12-29, u5-hymns-and-sharing code-generation, Step 2. Written before the
 * code.
 */
class HymnLyricsTest {

  private static HymnBlock block(String... lines) {
    return new HymnBlock(List.of(lines));
  }

  @Test
  void emptyAndWhiteSpaceOnlyLinesEndABlock() {
    assertThat(HymnLyrics.blocks("one\ntwo\n\nthree\n \t \n\n\u3000\nfour"))
        .containsExactly(block("one", "two"), block("three"), block("four"));
  }

  @Test
  void blankLinesBeforeTheFirstAndAfterTheLastBlockAreDropped() {
    assertThat(HymnLyrics.blocks("\n  \none\n\n\n")).containsExactly(block("one"));
    assertThat(HymnLyrics.blocks("")).isEmpty();
    assertThat(HymnLyrics.blocks(" \n\t\n")).isEmpty();
  }

  @Test
  void everyOtherLineIsKeptAsWrittenWithoutTrailingWhiteSpace() {
    assertThat(HymnLyrics.blocks("  Indented  LINE, twice!  \n---\t"))
        .containsExactly(block("  Indented  LINE, twice!", "---"));
  }

  @Test
  void crlfIsReadAsLf() {
    assertThat(HymnLyrics.blocks("one\r\ntwo\r\n\r\nthree\r\n"))
        .containsExactly(block("one", "two"), block("three"));
  }

  @Test
  void theTextHasOneBlankLineBetweenBlocksAndReadsBackTheSame() {
    List<HymnBlock> blocks = List.of(block("one", "  two"), block("three"));

    String text = HymnLyrics.text(blocks);

    assertThat(text).isEqualTo("one\n  two\n\nthree");
    assertThat(HymnLyrics.blocks(text)).isEqualTo(blocks);
    assertThat(HymnLyrics.text(List.of())).isEmpty();
  }

  @Test
  void onlyBlankLineSpacingLeavesTheBlocksTheSame() {
    List<HymnBlock> blocks = List.of(block("one"), block("two"));

    assertThat(HymnLyrics.sameBlocks("\none\n\n\n\ntwo\n", blocks)).isTrue();
    assertThat(HymnLyrics.sameBlocks("one\ntwo", blocks)).isFalse();
    assertThat(HymnLyrics.sameBlocks("one\n\nTwo", blocks)).isFalse();
  }

  @ParameterizedTest
  @ValueSource(strings = {"", " ", "\n\n", " \t\r\n \u3000"})
  void emptyOrWhiteSpaceOnlyTextShowsNothing(String typed) {
    assertThat(HymnLyrics.showsSomething(typed)).isFalse();
  }

  @Test
  void anyOtherTextShowsSomething() {
    assertThat(HymnLyrics.showsSomething("\n a \n")).isTrue();
  }
}
