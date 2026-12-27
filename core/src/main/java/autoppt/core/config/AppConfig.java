package autoppt.core.config;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The values of app.yaml (contract C7): a list of templates, so a Chinese one can be added later,
 * and the name of each PPT made.
 *
 * @param pptName the pattern of each PPT's name, where {@code {date}} is the service date; empty
 *     when missing or blank, which {@link SettingsCheck} reports at Make slides. Added 2026-12-26,
 *     u4-service-builder code-generation, Step 20 feedback 26-27
 */
public record AppConfig(List<TemplateRef> templates, Optional<String> pptName) {
  public AppConfig {
    templates = List.copyOf(templates);
    Objects.requireNonNull(pptName, "pptName");
  }

  /** The first template for the language. */
  public Optional<TemplateRef> template(String language) {
    return templates.stream().filter(t -> t.language().equals(language)).findFirst();
  }

  /**
   * A PPT's name: the pattern with every {@code {date}} replaced by the service date written as
   * yyyy-MM-dd, so the PPTs sort by date in Drive. Added 2026-12-26, u4-service-builder
   * code-generation, Step 20 feedback 26-27.
   */
  public static String pptName(String pattern, LocalDate serviceDate) {
    return pattern.replace("{date}", serviceDate.format(DateTimeFormatter.ISO_LOCAL_DATE));
  }
}
