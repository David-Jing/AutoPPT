package autoppt.app.error;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.errors.ErrorModel;
import autoppt.core.log.Redactor;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The error dialog's view model (R28, R26). Added 2026-12-25, u4-service-builder code-generation,
 * Step 15. Written after the code.
 */
class ErrorViewModelTest {

  private final ErrorModel errors = new ErrorModel("1.0.0", new Redactor());
  private final List<String> events = new ArrayList<>();

  private ErrorViewModel dialog(ErrorModel.Problem problem, String support) {
    return new ErrorViewModel(
        problem,
        support,
        new ErrorViewModel.Listener() {
          @Override
          public void copy(String text) {
            events.add("copy " + text);
          }

          @Override
          public void openLogFolder() {
            events.add("log folder");
          }

          @Override
          public void close() {
            events.add("close");
          }
        });
  }

  @Test
  void aFailedSaveShowsItsSummaryAndWhatToTry() {
    ErrorViewModel dialog = dialog(errors.saveFailed(), "support");

    assertThat(dialog.state())
        .isEqualTo(
            new ErrorViewModel.State(
                "\u26a0 Your changes couldn't be saved on this computer.",
                "Check that the disk has free space. What you typed stays in the window."));
  }

  @Test
  void anUnexpectedFailureShowsTheGeneralLines() {
    ErrorViewModel dialog = dialog(errors.unexpected(), "support");

    assertThat(dialog.state().summary()).isEqualTo("\u26a0 Something went wrong.");
    assertThat(dialog.state().whatToTry())
        .isEqualTo("Try again. If it keeps happening, contact the developer.");
  }

  @Test
  void copyDetailsForSupportCopiesTheSupportTextWithItsErrorCode() {
    String support =
        errors.supportText(ErrorModel.SERVICE_SAVE_FAILED, new IOException("disk full"));
    ErrorViewModel dialog = dialog(errors.saveFailed(), support);

    dialog.copySupportDetails();

    assertThat(events)
        .singleElement()
        .asString()
        .startsWith("copy AutoPPT 1.0.0")
        .contains("Error code: SERVICE_SAVE_FAILED")
        .contains("java.io.IOException")
        .doesNotContain("disk full");
  }

  @Test
  void openLogFolderAndOkDoWhatTheySay() {
    ErrorViewModel dialog = dialog(errors.unexpected(), "support");

    dialog.openLogFolder();
    dialog.ok();

    assertThat(events).containsExactly("log folder", "close");
  }

  @Test
  void theViewModelCopiesOnlyWhenAskedAndNeverClosesByItself() {
    dialog(errors.unexpected(), "support").state();

    assertThat(events).isEmpty();
  }
}
