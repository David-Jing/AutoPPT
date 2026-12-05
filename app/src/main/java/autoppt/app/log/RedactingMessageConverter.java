package autoppt.app.log;

import autoppt.core.log.RedactorHolder;
import ch.qos.logback.classic.pattern.ClassicConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;

/**
 * The log line's message with every secret removed (security-design S3). A thin wrapper: the
 * redaction itself is {@code core}'s {@code Redactor}, found through {@link RedactorHolder} because
 * Logback builds converters by reflection. No caller can skip it.
 */
public final class RedactingMessageConverter extends ClassicConverter {

  @Override
  public String convert(ILoggingEvent event) {
    return RedactorHolder.get().redact(event.getFormattedMessage());
  }
}
