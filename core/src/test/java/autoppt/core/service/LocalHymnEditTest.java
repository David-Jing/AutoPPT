package autoppt.core.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * A hymn row's local edit (functional-spec "Data the Unit keeps", R1). Added 2026-12-29,
 * u5-hymns-and-sharing code-generation, Step 2. Written before the code.
 */
class LocalHymnEditTest {

  @Test
  void anEditOfASharedHymnKeepsTheTypedTextAndTheVersionItIsBasedOn() {
    LocalHymnEdit edit = new LocalHymnEdit(" typed \n\n\n", Optional.of("abc"), Optional.empty());

    assertThat(edit.lyrics()).isEqualTo(" typed \n\n\n");
    assertThat(edit.basedOnSha()).contains("abc");
    assertThat(edit.isNewHymn()).isFalse();
  }

  @Test
  void anEditOfANewHymnKeepsItsTitleAndHasNoVersion() {
    LocalHymnEdit edit = new LocalHymnEdit("", Optional.empty(), Optional.of("Love Incarnate"));

    assertThat(edit.title()).contains("Love Incarnate");
    assertThat(edit.isNewHymn()).isTrue();
  }

  @Test
  void anEditWithNoVersionAndNoTitleIsRefused() {
    assertThatThrownBy(() -> new LocalHymnEdit("x", Optional.empty(), Optional.empty()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void anEditWithBothAVersionAndATitleIsRefused() {
    assertThatThrownBy(() -> new LocalHymnEdit("x", Optional.of("abc"), Optional.of("Title")))
        .isInstanceOf(IllegalArgumentException.class);
  }
}
