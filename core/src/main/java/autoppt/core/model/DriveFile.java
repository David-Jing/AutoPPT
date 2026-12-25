package autoppt.core.model;

import java.util.Objects;

/**
 * A file the clean-up found in the user's Drive (functional-spec W7): its id, and its name for the
 * summary line "Last week's slides ('[name]') were moved to the Trash." The name is never logged.
 * Added 2026-12-25, u4-service-builder code-generation, Step 6.
 *
 * @param fileId the Drive file id
 * @param name the file's name in Drive; empty when Drive gives none
 */
public record DriveFile(String fileId, String name) {
  public DriveFile {
    Objects.requireNonNull(fileId, "fileId");
    Objects.requireNonNull(name, "name");
  }
}
