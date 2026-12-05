package autoppt.app.ui;

import java.text.MessageFormat;
import java.util.Locale;
import java.util.ResourceBundle;

/**
 * Every text the screens show, read from {@code autoppt/app/messages.properties} (functional-spec
 * R12: all UI text is in resource files, with no language selector). The text that {@code core}
 * itself produces, such as a row's plain reason, comes from {@code core}'s own bundle.
 */
public final class UiText {

  /** The bundle's base name. */
  public static final String BUNDLE = "autoppt.app.messages";

  private final ResourceBundle bundle;

  public UiText() {
    this.bundle = ResourceBundle.getBundle(BUNDLE, Locale.ROOT);
  }

  /** The text for the key, with any {0}-style arguments filled in. */
  public String get(String key, Object... arguments) {
    return new MessageFormat(bundle.getString(key), Locale.ROOT).format(arguments);
  }
}
