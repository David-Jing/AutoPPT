package autoppt.core.config;

import java.util.List;

/**
 * The default slide list, presets/normal.yaml (contract C7, FR3.3).
 *
 * @param skippedKeys the keys of rows skipped because slide-types.yaml has no such type
 */
public record Preset(List<PresetRow> rows, List<String> skippedKeys) {
  public Preset {
    rows = List.copyOf(rows);
    skippedKeys = List.copyOf(skippedKeys);
  }
}
