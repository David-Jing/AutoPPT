package autoppt.app.guard;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.testing.U2;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;
import javax.lang.model.element.Element;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Source guards over every module's production code, {@code <module>/src/main/java} (plan Step 9,
 * review R9-01 to R9-05). Test code and test fixtures are not scanned. All five source folders are
 * compiled together by the JDK compiler, with the test JVM's class path, and must compile without
 * an error before any guard runs; the guards then read the attributed trees, so comments never
 * count, Unicode escapes are already translated, names are resolved to their declarations and
 * constant strings are folded. {@link SourceGuardSelfTest} shows each guard catching what it must
 * and passing what it must, through the same compiler.
 *
 * <ul>
 *   <li>{@link TimeLimitRules}: every time limit comes from {@code TimeLimits} (NFR2.10).
 *   <li>{@link SecretsRules}: only {@code FileSecretStore} writes the secrets file (NFR9.3).
 *   <li>{@link NetworkRules}: HTTPS only, the loopback pinned, only the allowed hosts, never {@code
 *       NetHttpTransport} (NFR10.1, NFR10.2, NFR9.10).
 *   <li>{@link PrivateFilesRules}: no production code passes {@code PrivateFiles} a forcer or uses
 *       the {@code CountingPrivateFiles} test fixture (S1, D7).
 * </ul>
 *
 * <p>The threat model is an accidental violation by the developer, not deliberate evasion:
 * reflection, method handles, generated code and obfuscated string building are out of scope.
 *
 * <p>This class lives in {@code app} because {@code app} is the module that depends on all the
 * others.
 */
@U2
class SourceGuardTest {

  private static final List<String> MODULES = List.of("core", "google", "esv", "library", "app");

  static final String TIME_LIMITS = "core/src/main/java/autoppt/core/time/TimeLimits.java";
  static final String APP_DATA_LOCATION =
      "core/src/main/java/autoppt/core/files/AppDataLocation.java";
  static final String FILE_SECRET_STORE =
      "core/src/main/java/autoppt/core/secrets/FileSecretStore.java";
  static final String LOOPBACK_RECEIVER =
      "google/src/main/java/autoppt/google/LoopbackReceiver.java";
  static final String GOOGLE_AUTH = "google/src/main/java/autoppt/google/GoogleAuth.java";
  static final String MAIN = "app/src/main/java/autoppt/app/Main.java";
  static final String PRIVATE_FILES = "core/src/main/java/autoppt/core/files/PrivateFiles.java";

  private static JavaAnalysis production;
  private static List<String> paths;
  private static Map<String, Integer> filesPerModule;

  @BeforeAll
  static void compileProductionSources() throws IOException {
    Path root = projectRoot();
    List<Path> files = new ArrayList<>();
    filesPerModule = new TreeMap<>();
    for (String module : MODULES) {
      Path folder = root.resolve(module).resolve("src").resolve("main").resolve("java");
      if (!Files.isDirectory(folder)) {
        continue;
      }
      List<Path> javaFiles;
      try (Stream<Path> found = Files.walk(folder)) {
        javaFiles = found.filter(p -> p.toString().endsWith(".java")).sorted().toList();
      }
      filesPerModule.put(module, javaFiles.size());
      files.addAll(javaFiles);
    }
    production = JavaAnalysis.ofFiles(root, files);
    paths = production.units.stream().map(production::file).toList();
  }

  /** The folder holding settings.gradle.kts, found from the test's working folder upwards. */
  private static Path projectRoot() {
    Path folder = Path.of("").toAbsolutePath();
    while (folder != null && !Files.isRegularFile(folder.resolve("settings.gradle.kts"))) {
      folder = folder.getParent();
    }
    assertThat(folder).as("project root with settings.gradle.kts").isNotNull();
    return folder;
  }

  @Test
  void theGuardsCompileEveryModulesProductionSourcesWithoutAnError() {
    assertThat(production.errors).as("compile errors").isEmpty();
    assertThat(filesPerModule).containsOnlyKeys(MODULES);
    assertThat(filesPerModule.values()).allMatch(count -> count > 0);
    assertThat(paths).hasSizeGreaterThan(100);
    assertThat(paths)
        .hasSize(filesPerModule.values().stream().mapToInt(Integer::intValue).sum())
        .contains(
            TIME_LIMITS, APP_DATA_LOCATION, FILE_SECRET_STORE, LOOPBACK_RECEIVER, GOOGLE_AUTH, MAIN)
        .noneMatch(path -> path.contains("/src/test/") || path.contains("/src/testFixtures/"));
  }

  @Test
  void noProductionCodeChangesATimeLimitOrUsesTheScaledFactory() {
    assertThat(TimeLimitRules.violations(production)).isEmpty();
    assertThat(TimeLimitRules.settingNames(production))
        .as("the scan finds the reads production really makes")
        .contains("os.name", "user.home", "autoppt.log.level", "AUTOPPT_LOG_LEVEL");
    assertThat(TimeLimitRules.limitCalls(production))
        .as("the scan finds the limits production really sets")
        .contains(
            "java.net.http.HttpRequest.Builder#timeout",
            "java.net.http.HttpClient.Builder#connectTimeout",
            "autoppt.core.time.CallDeadline#run",
            "com.google.api.client.http.HttpRequest#setReadTimeout",
            "java.util.concurrent.Future#get",
            "java.util.concurrent.CountDownLatch#await",
            "java.lang.Thread#join",
            "java.lang.Process#waitFor");
    for (String fixedWait : TimeLimitRules.FIXED_WAITS.keySet()) {
      VariableElement field = field(fixedWait);
      assertThat(TimeLimitRules.isFixedLiteral(production, field))
          .as("%s is still a fixed literal", fixedWait)
          .isTrue();
    }
  }

  @Test
  void onlyFileSecretStoreWritesTheSecretsFile() {
    assertThat(SecretsRules.violations(production)).isEmpty();
    assertThat(SecretsRules.secretsFileUses(production, SecretsRules.FILE_SECRET_STORE))
        .isPositive();
  }

  @Test
  void productionNeverPassesPrivateFilesAForcerOrUsesTheCountingFixture() {
    assertThat(PrivateFilesRules.violations(production)).isEmpty();
    assertThat(PrivateFilesRules.forcerConstructorCalls(production))
        .as("the scan sees the one real call, the two-argument constructor's this(...)")
        .singleElement(org.assertj.core.api.InstanceOfAssertFactories.STRING)
        .startsWith(PRIVATE_FILES + ":");
  }

  @Test
  void noCertificateCheckIsReplacedAndOnlyTheLoopbackUsesPlainHttp() {
    assertThat(NetworkRules.httpsViolations(production)).isEmpty();
    assertThat(NetworkRules.exceptionsFound(production))
        .as("the pinned loopback redirect and the PPT link are each found once")
        .containsExactly(1, 1);
  }

  @Test
  void productionNamesOnlyTheAllowedHostsAndNeverNetHttpTransport() {
    assertThat(NetworkRules.hostViolations(production)).isEmpty();
    assertThat(NetworkRules.constantHosts(production))
        .as("the scan sees the real addresses")
        .contains("api.esv.org", "api.github.com", "oauth2.googleapis.com", "docs.google.com");
  }

  private static VariableElement field(String typeAndName) {
    String[] parts = typeAndName.split("#");
    TypeElement type = production.elements.getTypeElement(parts[0]);
    assertThat(type).as(parts[0]).isNotNull();
    for (Element member : type.getEnclosedElements()) {
      if (member instanceof VariableElement v && v.getSimpleName().contentEquals(parts[1])) {
        return v;
      }
    }
    throw new AssertionError("no field " + typeAndName);
  }
}
