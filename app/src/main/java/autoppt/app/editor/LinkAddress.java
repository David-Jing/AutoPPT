package autoppt.app.editor;

import autoppt.app.ui.UiText;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * The address typed in the Link dialog (security-design S5, NFR11.4, frontend-components
 * TextEditor). Added 2026-12-25, u4-service-builder code-generation, Step 15.
 *
 * <p>The address is trimmed. One that holds a space is refused; one that starts with {@code
 * http://} or {@code https://} (any case) is kept as it is; any other gets {@code https://} in
 * front. An empty address writes nothing. The app never opens a link it writes.
 */
public final class LinkAddress {

  /**
   * What the dialog does with the typed address.
   *
   * @param address the address to write; empty when nothing is written
   * @param problem the line shown in the dialog when the address is refused; empty otherwise
   */
  public record Checked(Optional<String> address, String problem) {
    public Checked {
      Objects.requireNonNull(address, "address");
      Objects.requireNonNull(problem, "problem");
    }
  }

  private final UiText text;

  public LinkAddress(UiText text) {
    this.text = Objects.requireNonNull(text, "text");
  }

  public Checked check(String typed) {
    String address = typed == null ? "" : typed.strip();
    if (address.isEmpty()) {
      return new Checked(Optional.empty(), "");
    }
    if (address.codePoints().anyMatch(Character::isWhitespace)) {
      return new Checked(Optional.empty(), text.get("link.notAnAddress"));
    }
    String lower = address.toLowerCase(Locale.ROOT);
    if (lower.startsWith("http://") || lower.startsWith("https://")) {
      return new Checked(Optional.of(address), "");
    }
    return new Checked(Optional.of("https://" + address), "");
  }
}
