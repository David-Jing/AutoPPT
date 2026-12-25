package autoppt.app.editor;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.app.ui.UiText;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * The Link dialog's address (security-design S5). Added 2026-12-25, u4-service-builder
 * code-generation, Step 15. Written after the code.
 */
class LinkAddressTest {

  private final LinkAddress link = new LinkAddress(new UiText());

  @Test
  void anAddressWithHttpOrHttpsIsKeptAsItIsInAnyCaseAfterTrimming() {
    assertThat(link.check("  https://example.org/page  ").address())
        .contains("https://example.org/page");
    assertThat(link.check("HTTP://example.org").address()).contains("HTTP://example.org");
  }

  @Test
  void anyOtherAddressGetsHttpsInFront() {
    assertThat(link.check("example.org/give").address()).contains("https://example.org/give");
    assertThat(link.check("ftp.example.org").address()).contains("https://ftp.example.org");
  }

  @Test
  void anAddressHoldingASpaceIsRefusedWithThePlainLine() {
    LinkAddress.Checked checked = link.check("example .org");

    assertThat(checked.address()).isEmpty();
    assertThat(checked.problem()).isEqualTo("This isn't a web address.");
    assertThat(link.check("example.org\tnext").problem()).isEqualTo("This isn't a web address.");
  }

  @Test
  void anEmptyAddressWritesNothingAndSaysNothing() {
    assertThat(link.check("   ")).isEqualTo(new LinkAddress.Checked(Optional.empty(), ""));
    assertThat(link.check(null)).isEqualTo(new LinkAddress.Checked(Optional.empty(), ""));
  }

  @Test
  void anAcceptedAddressHasNoProblemLine() {
    assertThat(link.check("example.org").problem()).isEmpty();
  }
}
