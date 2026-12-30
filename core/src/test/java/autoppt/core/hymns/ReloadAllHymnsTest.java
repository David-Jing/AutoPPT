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

/** Reload all hymns (U5 plan Step 9; functional-spec W8, R15). */
class ReloadAllHymnsTest {

  private final FakeLibrarySync library = new FakeLibrarySync();
  private final AtomicLong reads = new AtomicLong();
  private final List<String> lines = new ArrayList<>();
  private final ReloadAllHymns reload =
      new ReloadAllHymns(
          library,
          () -> reads.getAndIncrement() * 6_400_000_000L,
          (level, line) -> lines.add(level + " " + line));

  @Test
  void aReloadDownloadsTheWholeLibraryOnceAndReturnsReloaded() {
    ReloadAllHymns.Result result = reload.run(ProgressListener.none());

    assertThat(result).isEqualTo(new ReloadAllHymns.Result.Reloaded());
    assertThat(library.calls()).containsExactly("firstDownload");
  }

  @Test
  void theDownloadsProgressReachesTheListener() {
    List<Double> progress = new ArrayList<>();

    reload.run(progress::add);

    assertThat(progress).containsExactly(0.5, 1.0);
  }

  @ParameterizedTest
  @EnumSource(PortFailure.Kind.class)
  void anyFailureReturnsFailedWithItsKindAndIsNotRetried(PortFailure.Kind kind) {
    library.downloadFailures().failNext(kind);

    ReloadAllHymns.Result result = reload.run(ProgressListener.none());

    assertThat(result).isEqualTo(new ReloadAllHymns.Result.Failed(kind));
    assertThat(library.calls()).containsExactly("firstDownload");
  }

  @Test
  void eachReloadWritesOneLineWithItsResultAndSeconds() {
    reload.run(ProgressListener.none());
    library.downloadFailures().failNext(PortFailure.Kind.ConnectionLost);
    reload.run(ProgressListener.none());

    assertThat(lines)
        .containsExactly(
            "INFO action=reload result=reloaded seconds=6",
            "INFO action=reload result=ConnectionLost seconds=6");
  }

  @Test
  void itIsGivenNothingThatWritesToTheSharedLibraryOrClearsAnEdit() {
    assertThat(ReloadAllHymns.class.getDeclaredConstructors())
        .isNotEmpty()
        .allSatisfy(
            constructor ->
                assertThat(constructor.getParameterTypes())
                    .doesNotContain(HymnStorePort.class, ServiceBuilder.class));
  }
}
