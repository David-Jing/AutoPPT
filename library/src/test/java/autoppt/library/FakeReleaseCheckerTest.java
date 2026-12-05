package autoppt.library;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.model.Version;
import autoppt.core.testing.U2;
import org.junit.jupiter.api.Test;

@U2
class FakeReleaseCheckerTest {

  private final FakeReleaseChecker checker = new FakeReleaseChecker();

  @Test
  void noNewerVersionIsEverReportedWhateverTheCurrentVersion() {
    assertThat(checker.newerThan(new Version(0, 0, 0))).isEmpty();
    assertThat(checker.newerThan(Version.parse("0.1.0"))).isEmpty();
    assertThat(checker.newerThan(new Version(999, 999, 999))).isEmpty();
  }

  @Test
  void aMissingCurrentVersionIsRefused() {
    assertThatThrownBy(() -> checker.newerThan(null)).isInstanceOf(NullPointerException.class);
  }
}
