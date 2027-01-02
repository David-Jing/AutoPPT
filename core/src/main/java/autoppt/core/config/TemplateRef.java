package autoppt.core.config;

import java.util.Objects;

/** One template of app.yaml. */
public record TemplateRef(String id, String language, String presentationId) {
  public TemplateRef {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(language, "language");
    Objects.requireNonNull(presentationId, "presentationId");
  }
}
