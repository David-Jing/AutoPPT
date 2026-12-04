package autoppt.core.config;

import com.fasterxml.jackson.core.StreamReadConstraints;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;
import org.yaml.snakeyaml.LoaderOptions;

/**
 * The one safe JSON mapper and the one safe YAML mapper (security-design S6): default typing off,
 * no polymorphic types, unknown fields ignored (NFR12.3), nesting at most 50, YAML aliases at most
 * 50 and at most 1 MB of code points. A file over 1 MB is refused before parsing.
 */
public final class SafeParsing {

  /** The largest file the app parses. */
  public static final int MAX_BYTES = 1_000_000;

  /** The deepest nesting the app parses. */
  public static final int MAX_DEPTH = 50;

  private static final ObjectMapper JSON =
      JsonMapper.builder(
              com.fasterxml.jackson.core.JsonFactory.builder()
                  .streamReadConstraints(constraints())
                  .build())
          .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
          .build();

  private static final ObjectMapper YAML = yamlMapper();

  private SafeParsing() {}

  /** The shared JSON mapper. */
  public static ObjectMapper json() {
    return JSON;
  }

  /** The shared YAML mapper. */
  public static ObjectMapper yaml() {
    return YAML;
  }

  private static StreamReadConstraints constraints() {
    return StreamReadConstraints.builder()
        .maxNestingDepth(MAX_DEPTH)
        .maxStringLength(MAX_BYTES)
        .build();
  }

  private static ObjectMapper yamlMapper() {
    LoaderOptions options = new LoaderOptions();
    options.setCodePointLimit(MAX_BYTES);
    options.setNestingDepthLimit(MAX_DEPTH);
    options.setMaxAliasesForCollections(MAX_DEPTH);
    options.setAllowDuplicateKeys(false);
    YAMLFactory factory =
        YAMLFactory.builder().loaderOptions(options).streamReadConstraints(constraints()).build();
    return YAMLMapper.builder(factory)
        .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
        .build();
  }
}
