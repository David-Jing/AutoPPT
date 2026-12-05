package autoppt.app.ui;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.testing.U2;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * The wording guard (security-design S8, functional-spec R12, FR15.7, NFR18): no UI text says
 * "GitHub", "repo", "commit", "API", "token" or "deck", as whole words in any case.
 */
@U2
class WordingTest {

  static final Pattern FORBIDDEN = Pattern.compile("(?i)\\b(github|repo|commit|api|token|deck)\\b");

  private static Properties bundle(String resource) throws IOException {
    Properties properties = new Properties();
    try (InputStream in = WordingTest.class.getClassLoader().getResourceAsStream(resource)) {
      assertThat(in).as(resource).isNotNull();
      properties.load(new InputStreamReader(in, StandardCharsets.UTF_8));
    }
    return properties;
  }

  private static List<String> forbidden(Properties properties) {
    List<String> found = new ArrayList<>();
    properties.forEach(
        (key, value) -> {
          if (FORBIDDEN.matcher(value.toString()).find()) {
            found.add(key + "=" + value);
          }
        });
    return found;
  }

  @Test
  void theScreensBundleHasNoForbiddenWord() throws IOException {
    Properties screens = bundle("autoppt/app/messages.properties");

    assertThat(screens).hasSizeGreaterThan(50);
    assertThat(forbidden(screens)).isEmpty();
  }

  @Test
  void coresBundleOfRowReasonsAndNoticesHasNoForbiddenWord() throws IOException {
    Properties core = bundle("autoppt/core/messages.properties");

    assertThat(core).containsKey("run.notFound");
    assertThat(forbidden(core)).isEmpty();
  }

  @Test
  void theGuardFindsEachWordInAnyCaseAndOnlyAsAWholeWord() {
    assertThat(
            List.of(
                "Open the Deck",
                "GITHUB said no",
                "your repo",
                "a commit",
                "API key",
                "the token expired"))
        .allMatch(text -> FORBIDDEN.matcher(text).find());
    assertThat(List.of("the shared library repository", "capital", "decking", "committee"))
        .noneMatch(text -> FORBIDDEN.matcher(text).find());
  }
}
