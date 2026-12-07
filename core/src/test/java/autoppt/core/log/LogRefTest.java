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
  }

  @Test
  void aSecretAcrossTheCutIsRemovedWhole() {
    Redactor redactor = new Redactor();
    redactor.register("esv-secret-4711");
    RedactorHolder.set(redactor);

    String cut = LogRef.clean("x".repeat(90) + "esv-secret-4711");

    assertThat(cut).doesNotContain("esv-sec").startsWith("x".repeat(90) + "[removed]");
  }

  @Test
  void aCanonicalReferenceIsLoggedQuotedAndCleanedLikeATypedOne() {
    assertThat(LogRef.canonical("1 Corinthians 13:4\u20137"))
        .isEqualTo("canonical=\"1 Corinthians 13:4\u20137\"");
    assertThat(LogRef.canonical(null)).isEqualTo("canonical=\"\"");
    assertThat(LogRef.canonical("John 3:16\nrun end outcome=FINISHED")).doesNotContain("\n");
    assertThat(LogRef.canonical("b".repeat(150)))
        .hasSize("canonical=\"\"".length() + LogRef.MOST_CHARACTERS);
  }

  @Test
  void aCanonicalStillGoesThroughTheRedactor() {
    Redactor redactor = new Redactor();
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
