package autoppt.core.errors;

import autoppt.core.Messages;
import autoppt.core.log.Redactor;
import autoppt.core.ports.PortFailure;
import autoppt.core.run.SupportFacts;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.UnaryOperator;

/**
 * The plain messages of the error dialog and the text of "Copy details for support"
 * (functional-spec R13, R26, R28; security-design S2; FR15.2, FR15.3, NFR9.3). Added 2026-12-25,
 * u4-service-builder code-generation, Step 8.
 *
 * <p>The support text is built from fixed fields only: "AutoPPT [version]", the operating system
 * and its version, the Java version, the error code, the exception class name, and the affected
 * row's name in the list with its main setting, its passage field as typed (when the main setting
 * is not that passage) and the reference ESV returned. The whole text passes through {@link
 * Redactor}. It never holds an exception message, a stack trace or passage text. Each field is one
 * line: a line break typed into a row is written as a space. Changed 2026-12-25, u4-service-builder
 * code-generation, Step 20 feedback 5.
 */
public final class ErrorModel {

  /** A service.json write failed (R13). */
  public static final String SERVICE_SAVE_FAILED = "SERVICE_SAVE_FAILED";

  /**
   * service.json could not be opened because of an unexpected failure; a new service was started
   * (R5, R26).
   */
  public static final String SERVICE_READ_FAILED = "SERVICE_READ_FAILED";

  /** Any failure that is not a port failure (R26). */
  public static final String UNEXPECTED = SupportFacts.UNEXPECTED;

  /**
   * What the error dialog shows: the plain summary with its symbol, and what to try (M5).
   *
   * @param code the error code for the support text
   */
  public record Problem(String code, String summary, String whatToTry) {
    public Problem {
      Objects.requireNonNull(code, "code");
      Objects.requireNonNull(summary, "summary");
      Objects.requireNonNull(whatToTry, "whatToTry");
    }
  }

  /**
   * The affected row as the slide list shows it: its type's name, its main setting (empty for a row
   * with none) and its passage field as typed (empty for a row with none). The caller finds it by
   * the run's {@code RowId}. Changed 2026-12-25, u4-service-builder code-generation, Step 20
   * feedback 5.
   */
  public record AffectedRow(String name, String summary, String passageField) {
    public AffectedRow {
      Objects.requireNonNull(name, "name");
      Objects.requireNonNull(summary, "summary");
      Objects.requireNonNull(passageField, "passageField");
    }
  }

  private final String version;
  private final Redactor redactor;
  private final UnaryOperator<String> systemProperty;

  /** The model for this app version, reading the system's own properties. */
  public ErrorModel(String version, Redactor redactor) {
    this(version, redactor, System::getProperty);
  }

  /** For tests: the model reading the operating system and Java version from {@code property}. */
  ErrorModel(String version, Redactor redactor, UnaryOperator<String> systemProperty) {
    this.version = Objects.requireNonNull(version, "version");
    this.redactor = Objects.requireNonNull(redactor, "redactor");
    this.systemProperty = Objects.requireNonNull(systemProperty, "systemProperty");
  }

  /** The first failed save of the service (R13, Q8 A). */
  public Problem saveFailed() {
    return new Problem(
        SERVICE_SAVE_FAILED, Messages.get("error.saveFailed"), Messages.get("error.saveFailedTry"));
  }

  /** An unexpected failure of background work in the main window (R28). */
  public Problem unexpected() {
    return new Problem(
        UNEXPECTED, Messages.get("error.unexpected"), Messages.get("error.unexpectedTry"));
  }

  /** The support text of a stopped run, from its facts and the row they name, if any. */
  public String supportText(SupportFacts facts, Optional<AffectedRow> row) {
    List<String> lines = head(facts.errorCode(), facts.exceptionClass());
    row.ifPresent(
        affected -> {
          lines.add(Messages.get("support.row", nameAndSetting(affected)));
          // A passage row's main setting is its passage, which is then already written (Changed
          // 2026-12-25, u4-service-builder code-generation, Step 20 feedback 5).
          String passage = affected.passageField().strip();
          if (!passage.isEmpty() && !passage.equals(affected.summary().strip())) {
            lines.add(Messages.get("support.passage", oneLine(affected.passageField())));
          }
        });
    facts
        .canonicalReference()
        .ifPresent(reference -> lines.add(Messages.get("support.reference", oneLine(reference))));
    return finish(lines);
  }

  /**
   * The support text of a failure outside a run, for example a failed save: the code and the
   * exception's class name; there is no affected row. Only the class is read from {@code cause}.
   */
  public String supportText(String code, Throwable cause) {
    return finish(head(code, cause.getClass().getName()));
  }

  /** The support text of a port failure outside a run: its own code and its class name. */
  public String supportText(PortFailure failure) {
    return supportText(failure.code(), failure);
  }

  private List<String> head(String code, String exceptionClass) {
    List<String> lines = new ArrayList<>();
    lines.add(Messages.get("support.version", version));
    lines.add(
        Messages.get("support.os", oneLine(property("os.name") + " " + property("os.version"))));
    lines.add(Messages.get("support.java", oneLine(property("java.version"))));
    lines.add(Messages.get("support.code", oneLine(code)));
    if (!exceptionClass.isBlank()) {
      lines.add(Messages.get("support.exception", oneLine(exceptionClass)));
    }
    return lines;
  }

  /**
   * "Hymn (Love Incarnate)"; the name alone with no main setting, and "Announcements (3)" for an
   * item count, which has its own brackets. Added 2026-12-25, u4-service-builder code-generation,
   * Step 20 feedback 5.
   */
  private static String nameAndSetting(AffectedRow row) {
    String name = oneLine(row.name());
    String setting = oneLine(row.summary());
    if (setting.isEmpty()) {
      return name;
    }
    return setting.startsWith("(") && setting.endsWith(")")
        ? name + " " + setting
        : Messages.get("support.rowSetting", name, setting);
  }

  private String property(String key) {
    String value = systemProperty.apply(key);
    return value == null ? "" : value;
  }

  /** The lines joined, with every registered secret removed. */
  private String finish(List<String> lines) {
    return redactor.redact(String.join("\n", lines));
  }

  /** The text on one line: every line break or other control character is a space. */
  private static String oneLine(String text) {
    StringBuilder line = new StringBuilder();
    text.codePoints()
        .forEach(
            c -> {
              boolean breaks = Character.isISOControl(c) || c == 0x2028 || c == 0x2029;
              line.appendCodePoint(breaks ? ' ' : c);
            });
    return line.toString().strip().replaceAll(" {2,}", " ");
  }
}
