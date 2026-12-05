package autoppt.app.log;

import autoppt.core.log.RedactorHolder;
import autoppt.core.log.SafeThrowableFormatter;
import ch.qos.logback.classic.pattern.ThrowableHandlingConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.classic.spi.ThrowableProxy;

/**
 * The safe text of a logged exception (security-design S3): {@code core}'s {@link
 * SafeThrowableFormatter}, so the code, kind, class names and frames are written and no exception
 * message is. It extends {@link ThrowableHandlingConverter}, so {@code PatternLayout} adds no
 * default {@code %throwable}, which would write the messages after the safe text (review S-06).
 */
public final class SafeThrowableConverter extends ThrowableHandlingConverter {

  private static final SafeThrowableFormatter FORMATTER = new SafeThrowableFormatter();

  @Override
  public String convert(ILoggingEvent event) {
    IThrowableProxy proxy = event.getThrowableProxy();
    if (proxy == null) {
      return "";
    }
    if (proxy instanceof ThrowableProxy live) {
      return RedactorHolder.get().redact(FORMATTER.format(live.getThrowable()));
    }
    // A proxy without its exception (deserialized): the class name only, never the message.
    return "code=UNEXPECTED kind=Unexpected\n" + proxy.getClassName() + "\n";
  }
}
