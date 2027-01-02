package autoppt.core.model;

import java.util.Objects;

/**
 * A file the clean-up found in the user's Drive: its id, and its name for the summary line "Last
 * week's slides ('[name]') were moved to the Trash." The name is never logged.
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
