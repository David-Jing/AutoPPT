package autoppt.core.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.testing.U2;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;

@U2
class SchemaVersionReaderTest {

  private final SchemaVersionReader reader = new SchemaVersionReader();

  private static Kind kindOf(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
    try {
      call.call();
    } catch (PortFailure failure) {
      return failure.kind();
    } catch (Throwable other) {
      throw new AssertionError("not a PortFailure", other);
    }
    throw new AssertionError("no failure");
  }

  @Test
  void versionOneIsRead() throws PortFailure {
    JsonNode root = reader.readYaml("schemaVersion: 1\nname: x\n", 1);

    assertThat(root.path("name").asText()).isEqualTo("x");
  }

  @Test
  void versionTwoNeedsAnAppUpdate() {
    assertThat(kindOf(() -> reader.readYaml("schemaVersion: 2\n", 1)))
        .isEqualTo(Kind.NeedsAppUpdate);
  }

  @Test
  void hugeVersionsNeedAnAppUpdateInsteadOfWrapping() {
    // 4294967297 wraps to 1 and 2147483648 to a negative number in a 32-bit int.
    assertThat(kindOf(() -> reader.readYaml("schemaVersion: 4294967297\n", 1)))
        .isEqualTo(Kind.NeedsAppUpdate);
    assertThat(kindOf(() -> reader.readJson("{\"schemaVersion\": 2147483648}", 1)))
        .isEqualTo(Kind.NeedsAppUpdate);
    assertThat(kindOf(() -> reader.readJson("{\"schemaVersion\": 1e30}", 1)))
        .isEqualTo(Kind.NeedsAppUpdate);
  }

  @Test
  void zeroNegativeAndFractionalVersionsAreMalformed() {
    assertThat(kindOf(() -> reader.readYaml("schemaVersion: 0\n", 1))).isEqualTo(Kind.Malformed);
    assertThat(kindOf(() -> reader.readYaml("schemaVersion: -3\n", 1))).isEqualTo(Kind.Malformed);
    assertThat(kindOf(() -> reader.readJson("{\"schemaVersion\": 1.5}", 1)))
        .isEqualTo(Kind.Malformed);
  }

  @Test
  void missingVersionIsMalformed() {
    assertThat(kindOf(() -> reader.readJson("{\"name\": \"x\"}", 1))).isEqualTo(Kind.Malformed);
  }

  @Test
  void extraFieldIsIgnored() throws PortFailure {
    record Named(int schemaVersion, String name) {}

    Named named =
        SafeParsing.json()
            .convertValue(
                reader.readJson("{\"schemaVersion\":1,\"name\":\"n\",\"later\":true}", 1),
                Named.class);

    assertThat(named.name()).isEqualTo("n");
  }

  @Test
  void deeplyNestedFileIsMalformed() {
    String deep = "schemaVersion: 1\nx: " + "[".repeat(60) + "]".repeat(60) + "\n";

    assertThat(kindOf(() -> reader.readYaml(deep, 1))).isEqualTo(Kind.Malformed);
  }

  @Test
  void fileOverOneMegabyteIsRefusedBeforeParsing() {
    String large = "schemaVersion: 1\nx: \"" + "a".repeat(SafeParsing.MAX_BYTES) + "\"\n";

    assertThatThrownBy(() -> reader.readYaml(large, 1))
        .isInstanceOfSatisfying(
            PortFailure.class, f -> assertThat(f.code()).isEqualTo("FILE_TOO_LARGE"));
  }

  @Test
  void fileAskingForAJavaTypeGetsOnlyPlainData() throws PortFailure {
    JsonNode root = reader.readYaml("schemaVersion: 1\nvalue: !!java.io.File /etc/passwd\n", 1);

    assertThat(root.path("value").isTextual()).isTrue();
    assertThat(root.path("value").asText()).isEqualTo("/etc/passwd");
  }
}
