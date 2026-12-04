package autoppt.core.log;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.testing.U2;
import java.io.IOException;
import java.io.UncheckedIOException;
import org.junit.jupiter.api.Test;

@U2
class SafeThrowableFormatterTest {

  private final SafeThrowableFormatter formatter = new SafeThrowableFormatter();

  @Test
  void messagesAreNeverWritten() {
    String text = formatter.format(new IllegalStateException("passage text with secret-abc"));

    assertThat(text).doesNotContain("passage text").doesNotContain("secret-abc");
  }

  @Test
  void topClassNameIsWritten() {
    assertThat(formatter.format(new IllegalStateException("x")))
        .contains("java.lang.IllegalStateException");
  }

  @Test
  void causeChainClassNamesAreWritten() {
    Exception chain = new UncheckedIOException("a", new IOException("b"));

    assertThat(formatter.format(chain))
        .contains("java.io.UncheckedIOException")
        .contains("Caused by: java.io.IOException")
        .doesNotContain(": a")
        .doesNotContain(": b");
  }

  @Test
  void suppressedExceptionsAreWritten() {
    Exception top = new IllegalStateException("x");
    top.addSuppressed(new IOException("hidden detail"));

    assertThat(formatter.format(top))
        .contains("Suppressed: java.io.IOException")
        .doesNotContain("hidden detail");
  }

  @Test
  void portFailureGivesItsCodeAndKind() {
    String text = formatter.format(new PortFailure(Kind.ServerBusy, "ESV_5XX"));

    assertThat(text).startsWith("code=ESV_5XX kind=ServerBusy");
  }

  @Test
  void portFailureDeeperInTheChainGivesItsCode() {
    Exception wrapped =
        new RuntimeException(
            "wrap", new PortFailure(Kind.KeyRejected, "LIBRARY_401", new IOException()));

    assertThat(formatter.format(wrapped)).startsWith("code=LIBRARY_401 kind=KeyRejected");
  }

  @Test
  void otherFailuresAreUnexpectedAndKeepTheirStackFrames() {
    String text = formatter.format(new IllegalArgumentException("x"));

    assertThat(text).startsWith("code=UNEXPECTED kind=Unexpected");
    assertThat(text).contains("\tat autoppt.core.log.SafeThrowableFormatterTest");
  }

  @Test
  void circularCauseChainEnds() {
    Exception first = new IllegalStateException("1");
    Exception second = new IllegalArgumentException("2", first);
    first.initCause(second);

    assertThat(formatter.format(first))
        .contains("java.lang.IllegalArgumentException")
        .contains("[circular reference]");
  }
}
