package autoppt.app.ui;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.testing.U2;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * The wording guard (security-design S8, functional-spec R12, FR15.7, NFR18): no UI text says
 * "GitHub", "repo", "commit", "API", "token" or "deck", as whole words in any case. It also reads
 * the three release guides (Changed 2026-12-31, u7-packaging code-generation, Step 9).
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

  // The three "Read me first.txt" guides of the release zips (NFR18.1). Added 2026-12-31,
  // u7-packaging code-generation, Step 9. Tests run in the app folder, where the guides are.

  private static final Path GUIDES = Path.of("src/release/guides");
  private static final List<String> COMPUTERS = List.of("windows-x64", "macos-arm64", "macos-x64");

  @Test
  void eachComputerHasAGuide() {
    for (String computer : COMPUTERS) {
      assertThat(GUIDES.resolve(computer + ".txt")).isRegularFile();
    }
  }

  @Test
  void theGuidesHaveNoForbiddenWord() throws IOException {
    for (String computer : COMPUTERS) {
      String guide = Files.readString(GUIDES.resolve(computer + ".txt"), StandardCharsets.UTF_8);

      assertThat(guide).as(computer).contains("AutoPPT");
      assertThat(FORBIDDEN.matcher(guide).find()).as(computer).isFalse();
    }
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
