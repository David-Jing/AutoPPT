package autoppt.library;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.model.Hymn;
import autoppt.core.model.HymnBlock;
import autoppt.core.ports.PortFailure;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** The hymn file the app writes (U5 security-design S5; contract C6). */
class HymnFileWriterTest {

  private static final LocalDate TODAY = LocalDate.of(2026, 12, 30);
  private static final List<HymnBlock> BLOCKS =
      List.of(new HymnBlock(List.of("a", "b")), new HymnBlock(List.of("c")));

  private static Hymn hymn(String title, List<String> aliases, Map<String, Object> extra) {
    return new Hymn(
        "love",
        title,
        "en",
        aliases,
        BLOCKS,
        Optional.of(LocalDate.of(2020, 1, 5)),
        Optional.of("Someone before"),
        "old-sha",
        extra);
  }

  /** Two unknown keys whose order is not alphabetical. */
  private static Map<String, Object> unknownKeys() {
    Map<String, Object> extra = new LinkedHashMap<>();
    extra.put("zeta", "kept");
    extra.put("arrangement", List.of("b", "a"));
    return extra;
  }

  private static String text(byte[] bytes) {
    return new String(bytes, StandardCharsets.UTF_8);
  }

  private static Hymn read(byte[] bytes) throws PortFailure {
    return HymnFile.parse("hymns/love.md", bytes, "new-sha");
  }

  @Test
  void theKnownKeysComeFirstInTheirOrderThenTheUnknownKeysThenTheBlocks() {
    byte[] bytes =
        HymnFileWriter.write(
            hymn("Love Incarnate", List.of("Love came down"), unknownKeys()), TODAY, "Peter");

    assertThat(text(bytes))
        .isEqualTo(
            """
            ---
            schemaVersion: 1
            id: "love"
            title: "Love Incarnate"
            language: "en"
            aliases:
            - "Love came down"
            updated: "2026-12-30"
            updatedBy: "Peter"
            zeta: "kept"
            arrangement:
            - "b"
            - "a"
            ---
            a
            b

            c
            """);
  }

  @Test
  void thereIsNoByteOrderMarkNoCarriageReturnAndOneFinalNewline() {
    Hymn pasted =
        new Hymn(
            "love",
            "Love Incarnate",
            "en",
            List.of(),
            List.of(new HymnBlock(List.of("one\rtwo"))),
            Optional.empty(),
            Optional.empty(),
            "");

    byte[] bytes = HymnFileWriter.write(pasted, TODAY, "Peter");

    assertThat(bytes).startsWith((byte) '-', (byte) '-', (byte) '-', (byte) '\n');
    assertThat(bytes).doesNotContain((byte) '\r');
    assertThat(text(bytes)).endsWith("---\none\ntwo\n").doesNotEndWith("\n\n");
  }

  @Test
  void emptyAliasesAreLeftOut() {
    byte[] bytes = HymnFileWriter.write(hymn("Love", List.of(), Map.of()), TODAY, "Peter");

    assertThat(text(bytes)).doesNotContain("aliases");
  }

  @Test
  void theFileReadsBackWithTheUnknownKeysUnchanged() throws PortFailure {
    Hymn written = hymn("Love Incarnate", List.of("Love came down"), unknownKeys());

    Hymn back = read(HymnFileWriter.write(written, TODAY, "Peter"));

    assertThat(back)
        .isEqualTo(
            new Hymn(
                "love",
                "Love Incarnate",
                "en",
                List.of("Love came down"),
                BLOCKS,
                Optional.of(TODAY),
                Optional.of("Peter"),
                "new-sha",
                unknownKeys()));
    assertThat(back.extraFrontMatter().keySet()).containsExactly("zeta", "arrangement");
  }

  @Test
  void valuesWithAColonOrAQuoteAreKept() throws PortFailure {
    String title =
        "Holy: \"Holy\", the Lord's # 3, with words that run well past the width of one YAML line";
    Map<String, Object> extra = new LinkedHashMap<>();
    extra.put("source", "Book: page 3");
    extra.put("number", 7);
    extra.put("note", null);

    byte[] bytes =
        HymnFileWriter.write(hymn(title, List.of("聖哉: 聖哉"), extra), TODAY, "O'Brien: \"Jo\"");
    Hymn back = read(bytes);

    assertThat(text(bytes).lines())
        .anyMatch(line -> line.startsWith("title: ") && line.endsWith("of one YAML line\""));
    assertThat(back.title()).isEqualTo(title);
    assertThat(back.aliases()).containsExactly("聖哉: 聖哉");
    assertThat(back.updatedBy()).contains("O'Brien: \"Jo\"");
    assertThat(back.extraFrontMatter()).isEqualTo(extra);
  }

  @Test
  void aProposedFileHasNoUpdateFields() throws PortFailure {
    byte[] bytes = HymnFileWriter.writeProposed(hymn("Love Incarnate", List.of(), unknownKeys()));

    assertThat(text(bytes)).doesNotContain("updated").endsWith("---\na\nb\n\nc\n");
    Hymn back = read(bytes);
    assertThat(back.updated()).isEmpty();
    assertThat(back.updatedBy()).isEmpty();
    assertThat(back.extraFrontMatter()).isEqualTo(unknownKeys());
  }
}
