package autoppt.library;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.model.Hymn;
import autoppt.core.model.HymnBlock;
import autoppt.core.ports.PortFailure;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * The hymn file format of contract C6 as changed by U3 Q6: front matter, then the lyrics as pasted,
 * in sung order, blocks separated by one or more blank lines, with no header lines and no
 * arrangement.
 */
class HymnFileTest {

  private static final String FRONT =
      "---\nschemaVersion: 1\nid: love\ntitle: Love Incarnate\nlanguage: en\n---\n";

  private static Hymn parse(String text) throws PortFailure {
    return HymnFile.parse("hymns/love.md", text.getBytes(StandardCharsets.UTF_8), "sha");
  }

  private static List<List<String>> lines(Hymn hymn) {
    return hymn.blocks().stream().map(HymnBlock::lines).toList();
  }

  @Test
  void oneBlankLineSeparatesTwoBlocks() throws PortFailure {
    Hymn hymn = parse(FRONT + "Love incarnate, Love divine\nStar and angels\n\nLove shall be\n");

    assertThat(lines(hymn))
        .containsExactly(
            List.of("Love incarnate, Love divine", "Star and angels"), List.of("Love shall be"));
  }

  @Test
  void severalBlankLinesAndLinesOfOnlySpacesSeparateOneTimeOnly() throws PortFailure {
    Hymn hymn = parse(FRONT + "\n\na\n\n   \n\t\nb\n  \nc\n\n\n");

    assertThat(lines(hymn)).containsExactly(List.of("a"), List.of("b"), List.of("c"));
  }

  @Test
  void aChorusWrittenTwiceIsTwoBlocksInFileOrderAndRepeatMarksAreKept() throws PortFailure {
    Hymn hymn = parse(FRONT + "verse one\n\nthe chorus (x2)\n\nverse two\n\nthe chorus (x2)\n");

    assertThat(lines(hymn))
        .containsExactly(
            List.of("verse one"),
            List.of("the chorus (x2)"),
            List.of("verse two"),
            List.of("the chorus (x2)"));
  }

  @Test
  void crlfLineEndsAndAByteOrderMarkAreTolerated() throws PortFailure {
    Hymn hymn = parse("\uFEFF" + FRONT.replace("\n", "\r\n") + "a\r\nb\r\n\r\nc\r\n");

    assertThat(lines(hymn)).containsExactly(List.of("a", "b"), List.of("c"));
  }

  @Test
  void anOldArrangementKeyIsKeptAsAnUnknownKeyAndIsNotUsed() throws PortFailure {
    String old = FRONT.replace("language: en\n", "language: en\narrangement: [b, a]\n");

    Hymn hymn = parse(old + "a\n\nb\n");

    assertThat(hymn.extraFrontMatter())
        .containsExactly(Map.entry("arrangement", List.of("b", "a")));
    assertThat(lines(hymn)).containsExactly(List.of("a"), List.of("b"));
  }

  @Test
  void aHymnWithNoLyricsIsMalformed() {
    assertThatThrownBy(() -> parse(FRONT + "\n  \n"))
        .isInstanceOfSatisfying(
            PortFailure.class, e -> assertThat(e.code()).isEqualTo("HYMN_NO_BLOCKS"));
  }
}
