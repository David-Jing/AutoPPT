package autoppt.core.hymns;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.fakes.FakeLibrarySync;
import autoppt.core.model.ProgressListener;
import autoppt.core.ports.HymnStorePort;
import autoppt.core.ports.PortFailure;
import autoppt.core.service.ServiceBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** The download behind "Reset all local hymn edits". */
class ResetHymnEditsTest {

  private final FakeLibrarySync library = new FakeLibrarySync();
  private final AtomicLong reads = new AtomicLong();
  private final List<String> lines = new ArrayList<>();
  private final ResetHymnEdits reset =
      new ResetHymnEdits(
          library,
          () -> reads.getAndIncrement() * 6_400_000_000L,
          (level, line) -> lines.add(level + " " + line));

  @Test
  void aResetDownloadsTheWholeLibraryOnceAndReturnsReset() {
    ResetHymnEdits.Result result = reset.run(ProgressListener.none());

    assertThat(result).isEqualTo(new ResetHymnEdits.Result.Reset());
    assertThat(library.calls()).containsExactly("firstDownload");
  }

  @Test
  void theDownloadsProgressReachesTheListener() {
    List<Double> progress = new ArrayList<>();

    reset.run(progress::add);

    assertThat(progress).containsExactly(0.5, 1.0);
  }

  @ParameterizedTest
  @EnumSource(PortFailure.Kind.class)
  void anyFailureReturnsFailedWithItsKindAndIsNotRetried(PortFailure.Kind kind) {
    library.downloadFailures().failNext(kind);

    ResetHymnEdits.Result result = reset.run(ProgressListener.none());

    assertThat(result).isEqualTo(new ResetHymnEdits.Result.Failed(kind));
    assertThat(library.calls()).containsExactly("firstDownload");
  }

  @Test
  void eachResetWritesOneLineWithItsResultAndSeconds() {
    reset.run(ProgressListener.none());
    library.downloadFailures().failNext(PortFailure.Kind.ConnectionLost);
    reset.run(ProgressListener.none());

    assertThat(lines)
        .containsExactly(
            "INFO action=reset result=reset seconds=6",
            "INFO action=reset result=ConnectionLost seconds=6");
  }

  @Test
  void itIsGivenNothingThatWritesToTheSharedLibraryOrClearsAnEdit() {
    assertThat(ResetHymnEdits.class.getDeclaredConstructors())
        .isNotEmpty()
        .allSatisfy(
            constructor ->
                assertThat(constructor.getParameterTypes())
                    .doesNotContain(HymnStorePort.class, ServiceBuilder.class));
  }
}
