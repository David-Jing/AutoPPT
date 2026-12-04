package autoppt.core.run;

import autoppt.core.model.RowId;
import java.util.Objects;

/**
 * One thin Make slides run: one passage row (functional-spec W6).
 *
 * @param templateId the template to copy
 * @param row the row's id
 * @param tag the template tag of the row's slide type
 * @param passageField the passage field as typed
 */
public record RunRequest(String templateId, RowId row, String tag, String passageField) {
  public RunRequest {
    Objects.requireNonNull(templateId, "templateId");
    Objects.requireNonNull(row, "row");
    Objects.requireNonNull(tag, "tag");
    Objects.requireNonNull(passageField, "passageField");
  }
}
