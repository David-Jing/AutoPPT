package autoppt.core.config;

import java.util.Objects;

/** One template of app.yaml (contract C7). */
public record TemplateRef(String id, String language, String presentationId) {
  public TemplateRef {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(language, "language");
    Objects.requireNonNull(presentationId, "presentationId");
  }
}
