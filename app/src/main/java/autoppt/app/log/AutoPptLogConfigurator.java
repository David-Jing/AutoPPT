package autoppt.app.log;

import autoppt.core.files.AppDataLocation;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.PatternLayout;
import ch.qos.logback.classic.jul.LevelChangePropagator;
import ch.qos.logback.classic.spi.Configurator;
import ch.qos.logback.classic.spi.ConfiguratorRank;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.encoder.LayoutWrappingEncoder;
import ch.qos.logback.core.rolling.FixedWindowRollingPolicy;
import ch.qos.logback.core.rolling.RollingFileAppender;
import ch.qos.logback.core.rolling.SizeBasedTriggeringPolicy;
import ch.qos.logback.core.spi.ContextAwareBase;
import ch.qos.logback.core.status.NopStatusListener;
import ch.qos.logback.core.util.FileSize;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Locale;
import java.util.regex.Pattern;
import org.slf4j.Logger;

/**
 * The whole Logback configuration, in code. It is registered in {@code
 * META-INF/services/ch.qos.logback.classic.spi.Configurator}, so Logback runs it when the first
 * logger is created and no logger ever falls back to the default console set-up. There is no {@code
 * logback.xml}. {@link #configure} returns {@code DO_NOT_INVOKE_NEXT_IF_ANY}, so Logback runs
 * neither its XML configurator nor {@code BasicConfigurator}, which would log to the console
 * without redaction.
 *
 * <p>One {@link RollingFileAppender}: {@code logs/autoppt.log} and up to 4 older files, each up to
 * 1 MB, each name starting with {@code autoppt}, or with the base name the system property {@code
 * autoppt.log.fileName} gives (Check template's own log). Every message goes through {@link
 * RedactingMessageConverter} and every exception through {@link SafeThrowableConverter}. There is
 * no console appender, and Logback's own status output is silenced by a no-op status listener. The
 * app's own loggers ({@code autoppt.*}) are at INFO, or DEBUG when the system property {@code
 * autoppt.log.level} or the variable {@code AUTOPPT_LOG_LEVEL} says {@code DEBUG}; every other
 * logger is at WARN in every mode. A {@link LevelChangePropagator} keeps the levels of {@code
 * java.util.logging} in step for the JUL bridge.
 */
@ConfiguratorRank(ConfiguratorRank.CUSTOM_HIGH_PRIORITY)
public final class AutoPptLogConfigurator extends ContextAwareBase implements Configurator {

  /** For tests and developers only: the folder for the log files instead of the app-data one. */
  public static final String LOG_FOLDER_PROPERTY = "autoppt.log.dir";

  public static final String LEVEL_PROPERTY = "autoppt.log.level";
  public static final String LEVEL_VARIABLE = "AUTOPPT_LOG_LEVEL";

  /**
   * The log files' base name instead of {@code autoppt}: the active file is {@code <base>.log}, the
   * older ones {@code <base>.%i.log}. Only letters, digits and hyphens count, so it never names a
   * path; anything else is ignored. Set by the {@code checkTemplate} task alone. Check template
   * runs beside the app, so it needs its own file: sharing one would interleave lines, and its
   * rollover would rename the app's files.
   */
  public static final String LOG_FILE_NAME_PROPERTY = "autoppt.log.fileName";

  private static final String DEFAULT_BASE_NAME = "autoppt";

  private static final Pattern BASE_NAME = Pattern.compile("[A-Za-z0-9-]+");

  /** The active file's name when no other base name is given. */
  public static final String FILE_NAME = DEFAULT_BASE_NAME + ".log";

  /** The number of files kept: the active one and the older ones. */
  public static final int FILES = 5;

  /** The size at which the active file is rolled. */
  public static final FileSize MAX_FILE_SIZE = FileSize.valueOf("1MB");

  /** The appender's name. */
  public static final String APPENDER = "FILE";

  static final String PATTERN =
      "%d{yyyy-MM-dd HH:mm:ss.SSS} %-5level [%thread] %logger{36} - %redactedMessage%n"
          + "%safeThrowable";

  /** Logback creates it through the service file. */
  public AutoPptLogConfigurator() {}

  @Override
  public ExecutionStatus configure(LoggerContext context) {
    install(
        context,
        logsFolder(),
        appLevel(System.getProperty(LEVEL_PROPERTY), System.getenv(LEVEL_VARIABLE)));
    return ExecutionStatus.DO_NOT_INVOKE_NEXT_IF_ANY;
  }

  private static Path logsFolder() {
    String override = System.getProperty(LOG_FOLDER_PROPERTY);
    if (override != null && !override.isBlank()) {
      return Path.of(override);
    }
    return AppDataLocation.forThisSystem().logsFolder();
  }

  /** DEBUG when the property or the variable says so, otherwise INFO; the property wins. */
  public static Level appLevel(String property, String variable) {
    String chosen = property != null && !property.isBlank() ? property : variable;
    return chosen != null && "DEBUG".equals(chosen.strip().toUpperCase(Locale.ROOT))
        ? Level.DEBUG
        : Level.INFO;
  }

  /** The property's value when it is a plain name, otherwise {@code autoppt}. */
  private static String baseName(String property) {
    return property != null && BASE_NAME.matcher(property).matches() ? property : DEFAULT_BASE_NAME;
  }

  /**
   * Configures the context: the status listener first, then the level propagator, the one file
   * appender, and the levels. Public so a test configures its own context the same way.
   */
  public static RollingFileAppender<ILoggingEvent> install(
      LoggerContext context, Path logsFolder, Level appLevel) {
    context.getStatusManager().add(new NopStatusListener());

    LevelChangePropagator propagator = new LevelChangePropagator();
    propagator.setContext(context);
    propagator.setResetJUL(true);
    context.addListener(propagator);
    propagator.start();

    PatternLayout layout = new PatternLayout();
    layout.setContext(context);
    layout.getInstanceConverterMap().put("redactedMessage", RedactingMessageConverter::new);
    layout.getInstanceConverterMap().put("safeThrowable", SafeThrowableConverter::new);
    layout.setPattern(PATTERN);
    layout.start();

    LayoutWrappingEncoder<ILoggingEvent> encoder = new LayoutWrappingEncoder<>();
    encoder.setContext(context);
    encoder.setLayout(layout);
    encoder.setCharset(StandardCharsets.UTF_8);
    encoder.start();

    RollingFileAppender<ILoggingEvent> appender = new RollingFileAppender<>();
    appender.setContext(context);
    appender.setName(APPENDER);
    String base = baseName(System.getProperty(LOG_FILE_NAME_PROPERTY));
    appender.setFile(slashes(logsFolder.resolve(base + ".log")));
    appender.setEncoder(encoder);

    FixedWindowRollingPolicy rolling = new FixedWindowRollingPolicy();
    rolling.setContext(context);
    rolling.setParent(appender);
    rolling.setFileNamePattern(slashes(logsFolder.resolve(base + ".%i.log")));
    rolling.setMinIndex(1);
    rolling.setMaxIndex(FILES - 1);
    rolling.start();

    SizeBasedTriggeringPolicy<ILoggingEvent> trigger = new SizeBasedTriggeringPolicy<>();
    trigger.setContext(context);
    trigger.setMaxFileSize(MAX_FILE_SIZE);
    trigger.start();

    appender.setRollingPolicy(rolling);
    appender.setTriggeringPolicy(trigger);
    appender.start();

    ch.qos.logback.classic.Logger root = context.getLogger(Logger.ROOT_LOGGER_NAME);
    root.detachAndStopAllAppenders();
    root.setLevel(Level.WARN);
    root.addAppender(appender);
    context.getLogger("autoppt").setLevel(appLevel);
    return appender;
  }

  /** Logback reads a backslash in a file name pattern as an escape; Java accepts forward ones. */
  private static String slashes(Path path) {
    return path.toAbsolutePath().toString().replace('\\', '/');
  }
}
