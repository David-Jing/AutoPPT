package autoppt.core;

import java.text.MessageFormat;
import java.util.Locale;
import java.util.ResourceBundle;

/**
 * The user-facing text that core produces, such as a row's plain reason, read from the resource
 * bundle {@code autoppt/core/messages.properties} (functional-spec R12: all UI text is in resource
 * files).
 */
public final class Messages {

  private static final ResourceBundle BUNDLE =
      ResourceBundle.getBundle("autoppt.core.messages", Locale.ROOT);

  private Messages() {}

  /** The text for the key, with any {0}-style arguments filled in. */
  public static String get(String key, Object... arguments) {
    String pattern = BUNDLE.getString(key);
    return new MessageFormat(pattern, Locale.ROOT).format(arguments);
  }
}
