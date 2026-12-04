package autoppt.core.log;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.testing.U2;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

@U2
class RedactorTest {

  private final Redactor redactor = new Redactor();

  @Test
  void registeredSecretIsRemovedEverywhere() {
    redactor.register("test-secret-123");

    assertThat(redactor.redact("a test-secret-123 b test-secret-123"))
        .isEqualTo("a [removed] b [removed]");
  }

  @Test
  void authorizationHeaderValueIsRemoved() {
    assertThat(redactor.redact("Authorization: Token abcdef123456 sent"))
        .isEqualTo("Authorization: [removed] sent");
  }

  @Test
  void bearerTokenIsRemoved() {
    assertThat(redactor.redact("got bearer ya29.a0AfB_byC-xyz")).isEqualTo("got bearer [removed]");
  }

  @Test
  void queryAndFormValuesAreRemoved() {
    assertThat(redactor.redact("GET /cb?code=4/0Ab12&state=s1 key=k1 token=t1&client_secret=cs1"))
        .isEqualTo(
            "GET /cb?code=[removed]&state=s1 key=[removed] token=[removed]&client_secret=[removed]");
  }

  @Test
  void jsonTokenFieldsAreRemoved() {
    assertThat(redactor.redact("{\"refresh_token\": \"1//0g-abc\", \"expires_in\": 3599}"))
        .isEqualTo("{\"refresh_token\": \"[removed]\", \"expires_in\": 3599}");
  }

  @Test
  void emptyTextAndTooShortSecretsAreLeftAlone() {
    redactor.register("");
    redactor.register(null);
    redactor.register("ab");

    assertThat(redactor.redact(null)).isEmpty();
    assertThat(redactor.redact("about a tab")).isEqualTo("about a tab");
  }

  @Test
  void registrationIsSafeFromManyThreads() throws InterruptedException {
    List<Thread> threads = new ArrayList<>();
    for (int i = 0; i < 20; i++) {
      String secret = "concurrent-secret-" + i;
      threads.add(Thread.ofVirtual().start(() -> redactor.register(secret)));
    }
    for (Thread thread : threads) {
      thread.join();
    }

    assertThat(redactor.redact("concurrent-secret-7 and concurrent-secret-19"))
        .isEqualTo("[removed] and [removed]");
  }

  @Test
  void holderGivesTheInstalledRedactorAndPatternsBeforeInstall() {
    RedactorHolder.clearForTests();
    assertThat(RedactorHolder.get().redact("key=k1")).isEqualTo("key=[removed]");

    redactor.register("held-secret-1");
    RedactorHolder.set(redactor);

    assertThat(RedactorHolder.get().redact("held-secret-1")).isEqualTo("[removed]");
    RedactorHolder.clearForTests();
  }
}
