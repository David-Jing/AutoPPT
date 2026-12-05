package autoppt.core.time;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.testing.TestTimeLimits;
import autoppt.core.testing.U2;
import java.time.Duration;
import org.junit.jupiter.api.Test;

@U2
class TimeLimitsTest {

  @Test
  void standardHoldsTheContractLimits() {
    TimeLimits limits = TimeLimits.standard();

    assertThat(limits.quickCheck()).isEqualTo(Duration.ofSeconds(5));
    assertThat(limits.serviceCall()).isEqualTo(Duration.ofSeconds(10));
    assertThat(limits.googleCall()).isEqualTo(Duration.ofSeconds(30));
    assertThat(limits.signIn()).isEqualTo(Duration.ofMinutes(5));
    assertThat(limits.fullDownload()).isEqualTo(Duration.ofSeconds(60));
  }

  @Test
  void scaledFactoryShrinksEveryLimitByTheFactor() {
    TimeLimits scaled = TestTimeLimits.scaled(0.01);

    assertThat(scaled.quickCheck()).isEqualTo(Duration.ofMillis(50));
    assertThat(scaled.fullDownload()).isEqualTo(Duration.ofMillis(600));
    assertThat(scaled.signIn()).isEqualTo(Duration.ofSeconds(3));
  }

  @Test
  void generousLimitsForTestsNotAboutALimitAreTheContractLimits() {
    assertThat(TestTimeLimits.generous()).isEqualTo(TimeLimits.standard());
  }

  @Test
  void zeroLimitIsRefused() {
    Duration one = Duration.ofSeconds(1);

    assertThatThrownBy(() -> new TimeLimits(one, Duration.ZERO, one, one, one))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("serviceCall");
  }

  @Test
  void missingLimitIsRefused() {
    Duration one = Duration.ofSeconds(1);

    assertThatThrownBy(() -> new TimeLimits(one, one, one, one, null))
        .isInstanceOf(NullPointerException.class)
        .hasMessageContaining("fullDownload");
  }

  @Test
  void scaledFactoryRefusesFactorOutsideZeroToOne() {
    assertThatThrownBy(() -> TestTimeLimits.scaled(0)).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> TestTimeLimits.scaled(1.5))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
