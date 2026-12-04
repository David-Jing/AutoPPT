package autoppt.core.config;

import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import com.fasterxml.jackson.core.JacksonException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;

/**
 * Reads a data file safely and checks its whole-number {@code schemaVersion} first (contract
 * versioning policy, performance-design D7): a higher version than the app knows is {@code
 * NeedsAppUpdate}; a file that cannot be parsed, has no version, or is over 1 MB is {@code
 * Malformed}.
 */
public final class SchemaVersionReader {

  /** Parses YAML text and checks its version. */
  public JsonNode readYaml(String text, int knownVersion) throws PortFailure {
    return read(SafeParsing.yaml(), text, knownVersion);
  }

  /** Parses JSON text and checks its version. */
  public JsonNode readJson(String text, int knownVersion) throws PortFailure {
    return read(SafeParsing.json(), text, knownVersion);
  }

  private static JsonNode read(ObjectMapper mapper, String text, int knownVersion)
      throws PortFailure {
    if (text.getBytes(StandardCharsets.UTF_8).length > SafeParsing.MAX_BYTES) {
      throw new PortFailure(Kind.Malformed, "FILE_TOO_LARGE");
    }
    JsonNode root;
    try {
      root = mapper.readTree(stripByteOrderMark(text));
    } catch (JacksonException | RuntimeException e) {
      throw new PortFailure(Kind.Malformed, "FILE_UNREADABLE", e);
    }
    if (root == null || !root.isObject()) {
      throw new PortFailure(Kind.Malformed, "FILE_NOT_A_MAP");
    }
    JsonNode version = root.get("schemaVersion");
    if (version == null || !version.isNumber() || !version.canConvertToExactIntegral()) {
      throw new PortFailure(Kind.Malformed, "SCHEMA_VERSION_MISSING");
    }
    // Compared as a BigInteger, so a value past the int or long range never wraps around.
    BigInteger value = version.bigIntegerValue();
    if (value.signum() <= 0) {
      throw new PortFailure(Kind.Malformed, "SCHEMA_VERSION_MISSING");
    }
    if (value.compareTo(BigInteger.valueOf(knownVersion)) > 0) {
      throw new PortFailure(Kind.NeedsAppUpdate, "SCHEMA_VERSION_TOO_NEW");
    }
    return root;
  }

  private static String stripByteOrderMark(String text) {
    return text.startsWith("\uFEFF") ? text.substring(1) : text;
  }
}
