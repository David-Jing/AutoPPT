package autoppt.core.config;

import java.util.List;
import java.util.Optional;

/**
 * The values of app.yaml (contract C7): a list of templates, so a Chinese one can be added later.
 */
public record AppConfig(List<TemplateRef> templates) {
  public AppConfig {
    templates = List.copyOf(templates);
  }

  /** The first template for the language. */
  public Optional<TemplateRef> template(String language) {
    return templates.stream().filter(t -> t.language().equals(language)).findFirst();
  }
}
