package autoppt.core.fakes;

import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PlatformPermissions;
import autoppt.core.files.PrivateFiles;
import autoppt.core.service.ServiceLoad;
import autoppt.core.service.ServiceSnapshot;
import autoppt.core.service.ServiceStore;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * An in-memory service file for the app's tests: what {@code load} returns is set by the test, each
 * save is kept in order, and saves can be made to fail. Nothing is read from or written to disk.
 * Added 2026-12-25, u4-service-builder code-generation, Step 12.
 */
public final class FakeServiceStore extends ServiceStore {

  private ServiceLoad load = ServiceLoad.none();
  private final List<ServiceSnapshot> saved = new ArrayList<>();
  private boolean savesFail;
  private boolean loadFails;

  public FakeServiceStore() {
    // The file store's own location is never used: load and save are replaced below.
    super(unused(), new PrivateFiles(unused(), PlatformPermissions.forThisSystem()));
  }

  private static AppDataLocation unused() {
    return AppDataLocation.at(Path.of(System.getProperty("java.io.tmpdir"), "fake-service-store"));
  }

  /** What the next load returns. */
  public synchronized FakeServiceStore loading(ServiceLoad result) {
    load = result;
    return this;
  }

  /** Every save fails with an IOException until set back to false. */
  public synchronized void savesFail(boolean fail) {
    savesFail = fail;
  }

  /**
   * Every load throws an unexpected error until set back to false. Added 2026-12-25,
   * u4-service-builder code-generation, Step 13.
   */
  public synchronized void loadFails(boolean fail) {
    loadFails = fail;
  }

  /** The services saved, in order. */
  public synchronized List<ServiceSnapshot> saved() {
    return List.copyOf(saved);
  }

  @Override
  public synchronized ServiceLoad load() {
    if (loadFails) {
      throw new IllegalStateException("cannot read");
    }
    return load;
  }

  @Override
  public synchronized void save(ServiceSnapshot service) throws IOException {
    if (savesFail) {
      throw new IOException("disk full");
    }
    saved.add(service);
  }
}
