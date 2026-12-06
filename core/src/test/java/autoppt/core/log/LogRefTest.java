package autoppt.core.log;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.testing.U2;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

@U2
class LogRefTest {

  @AfterEach
  void clearRedactor() {
    RedactorHolder.clearForTests();
  }

  @Test
  void aTypedReferenceIsTrimmedAndQuoted() {
    assertThat(LogRef.of("  Jhon 3:16 ")).isEqualTo("ref=\"Jhon 3:16\"");
    assertThat(LogRef.of(null)).isEqualTo("ref=\"\"");
  }

  @Test
  void controlCharactersAndLineAndParagraphSeparatorsAreRemoved() {
    assertThat(LogRef.of("John\n3:16\r\t\u0000\u007f\u0085\u2028\u2029 x"))
        .isEqualTo("ref=\"John3:16 x\"");
    // A typed line break cannot start a forged log line.
    assertThat(LogRef.of("John 1:1\nrun end outcome=FINISHED")).doesNotContain("\n");
  }

  @Test
  void quotesAndBackslashesAreEscaped() {
    assertThat(LogRef.of("a\"b\\c")).isEqualTo("ref=\"a\\\"b\\\\c\"");
    assertThat(LogRef.quoted("say \"hi\"")).isEqualTo("\"say \\\"hi\\\"\"");
  }

  @Test
  void aLongReferenceIsCutToOneHundredCharactersEndingInThreeDots() {
    String exact = "a".repeat(LogRef.MOST_CHARACTERS);
    assertThat(LogRef.clean(exact)).isEqualTo(exact);

    String cut = LogRef.clean("b".repeat(150));
    assertThat(cut).hasSize(LogRef.MOST_CHARACTERS).isEqualTo("b".repeat(97) + "...");
  }

  @Test
  void theCutNeverSplitsACharacterOutsideTheBasicPlane() {
    String smiles = "\uD83D\uDE00".repeat(120);

    String cut = LogRef.clean(smiles);

    assertThat(cut.codePointCount(0, cut.length())).isEqualTo(LogRef.MOST_CHARACTERS);
    assertThat(cut).isEqualTo("\uD83D\uDE00".repeat(97) + "...");
  }

  @Test
  void aSecretRegisteredWithTheRedactorIsRemovedFromTheReference() {
    Redactor redactor = new Redactor();
    redactor.register("esv-secret-4711");
    RedactorHolder.set(redactor);

    assertThat(LogRef.of("John 3:16 esv-secret-4711")).isEqualTo("ref=\"John 3:16 [removed]\"");
    assertThat(LogRef.of("Ps 23 key=abc123")).isEqualTo("ref=\"Ps 23 key=[removed]\"");
  }

  @Test
  void aSecretAcrossTheCutIsRemovedWhole() {
    Redactor redactor = new Redactor();
    redactor.register("esv-secret-4711");
    RedactorHolder.set(redactor);

    String cut = LogRef.clean("x".repeat(90) + "esv-secret-4711");

    assertThat(cut).doesNotContain("esv-sec").startsWith("x".repeat(90) + "[removed]");
  }

  // The canonical reference a service returned (changed 2026-12-05, RB-05): logged only when it has
  // the shape of an ESV canonical reference, otherwise canonical=invalid, so passage text in that
  // field never reaches the log, even when it holds only letters, spaces and punctuation.

  @Test
  void aCanonicalWithTheShapeOfAReferenceIsLoggedQuoted() {
    for (String reference :
        new String[] {
          "John 3:16",
          "1 Corinthians 13:4-7",
          "Psalm 23",
          "John 3:16, 18",
          "Genesis 1:1\u20132:3",
          "Psalm 23; Romans 8:28",
          "John 3:16\u201317",
          "Psalm 23:1-3; John 1:1",
          "Song of Solomon 2:1",
          "Psalm 23\u201324",
          // Letters of any script count as letters.
          "요한복음 3:16"
        }) {
      assertThat(LogRef.canonical(reference))
          .as(reference)
          .isEqualTo("canonical=\"" + reference + "\"");
    }
  }

  @Test
  void passageTextIsInvalidEvenWhenItHoldsOnlyReferenceCharacters() {
    for (String text :
        new String[] {
          "Jesus wept.",
          "In the beginning was the Word.",
          "For God so loved the world, that he gave his only Son",
          "For God so loved the world, that he gave his only Son!",
          "Jesus wept"
        }) {
      assertThat(LogRef.canonical(text)).as(text).isEqualTo("canonical=invalid");
    }
  }

  @Test
  void aWholeBookOrABrokenReferenceIsInvalid() {
    for (String text :
        new String[] {
          "Jude",
          "Obadiah",
          "4 Kings 1:1",
          "John  3:16",
          "John 3:16.",
          "1 Corinthians 13:4-7, 13.",
          "John 3:16,18",
          "John 3:16;Romans 8:28",
          "John 3:16; ",
          " John 3:16",
          "John 3:",
          "John 3:16-",
          "John 3:16 - 18",
          "John 3 16"
        }) {
      assertThat(LogRef.canonical(text)).as(text).isEqualTo("canonical=invalid");
    }
  }

  @Test
  void aCanonicalOfExactlyOneHundredCharactersIsLoggedAndOneMoreIsInvalid() {
    String hundred = "John 11:11" + "; John 1:1".repeat(9);
    String hundredAndOne = "John 111:11" + "; John 1:1".repeat(9);
    assertThat(hundred).hasSize(LogRef.MOST_CHARACTERS);
    assertThat(hundredAndOne).hasSize(LogRef.MOST_CHARACTERS + 1);

    assertThat(LogRef.canonical(hundred)).isEqualTo("canonical=\"" + hundred + "\"");
    assertThat(LogRef.canonical(hundredAndOne)).isEqualTo("canonical=invalid");
  }

  @Test
  void aCanonicalHoldingPassageTextOrAnyOtherCharacterIsInvalid() {
    assertThat(LogRef.canonical("John 3:16\nJohn 3:17")).isEqualTo("canonical=invalid");
    assertThat(LogRef.canonical("John \"3:16\"")).isEqualTo("canonical=invalid");
    assertThat(LogRef.canonical("John \u201c3:16\u201d")).isEqualTo("canonical=invalid");
    assertThat(LogRef.canonical("John 3:16\nrun end outcome=FINISHED"))
        .isEqualTo("canonical=invalid");
    assertThat(LogRef.canonical("John 3:16\r")).isEqualTo("canonical=invalid");
    assertThat(LogRef.canonical("John\u20283:16")).isEqualTo("canonical=invalid");
    assertThat(LogRef.canonical("John\t3:16")).isEqualTo("canonical=invalid");
    assertThat(LogRef.canonical("key=abc123")).isEqualTo("canonical=invalid");
    assertThat(LogRef.canonical("John 3:16 \\")).isEqualTo("canonical=invalid");
  }

  @Test
  void anEmptyBlankOrMissingCanonicalIsInvalid() {
    assertThat(LogRef.canonical("")).isEqualTo("canonical=invalid");
    assertThat(LogRef.canonical("   ")).isEqualTo("canonical=invalid");
    assertThat(LogRef.canonical(null)).isEqualTo("canonical=invalid");
  }

  @Test
  void aValidCanonicalStillGoesThroughTheRedactor() {
    Redactor redactor = new Redactor();
    // A secret of letters only can fill the book-name part of a well-shaped reference.
    redactor.register("esvsecretkey");
    RedactorHolder.set(redactor);

    assertThat(LogRef.canonical("1 esvsecretkey 3:16")).isEqualTo("canonical=\"1 [removed] 3:16\"");
  }

  @Test
  void aSecretSplitByAControlCharacterIsStillRemoved() {
    Redactor redactor = new Redactor();
    redactor.register("esv-secret-4711");
    RedactorHolder.set(redactor);

    assertThat(LogRef.of("esv-sec\nret-4711")).isEqualTo("ref=\"[removed]\"");
  }
}
