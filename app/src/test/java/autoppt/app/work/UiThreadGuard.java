package autoppt.app.work;

import autoppt.core.files.AppDataLocation;
import autoppt.core.files.PrivateFiles;
import autoppt.core.service.ServiceLoad;
import autoppt.core.service.ServiceSnapshot;
import autoppt.core.service.ServiceStore;
import autoppt.core.settings.UserSettings;
import autoppt.core.settings.UserSettings.Theme;
import autoppt.core.settings.UserSettings.WindowBounds;
import java.io.IOException;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The runtime check of contract C1 for tests (review R8-08): wraps each port, and the user
 * settings, so that every call is recorded with the thread it ran on. A call made on the {@link
 * TestUiThread} is a violation. A violation is recorded rather than thrown, because an exception on
 * the UI thread would end that thread without reaching the test; the test asserts {@link
 * #violations()} is empty.
 */
public final class UiThreadGuard {

  private final List<String> calls = new CopyOnWriteArrayList<>();
  private final List<String> violations = new CopyOnWriteArrayList<>();

  /** Wraps the interface's target; every method call is checked, then passed to the target. */
  public <T> T guard(Class<T> type, T target) {
    Objects.requireNonNull(target, "target");
    InvocationHandler handler = (proxy, method, args) -> invoke(type, target, method, args);
    return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, handler));
  }

  private Object invoke(Class<?> type, Object target, Method method, Object[] args)
      throws Throwable {
    if (method.getDeclaringClass() != Object.class) {
      check(type.getSimpleName() + "." + method.getName());
    }
    try {
      return method.invoke(target, args);
    } catch (InvocationTargetException e) {
      throw e.getCause();
    }
  }

  /** User settings whose every call is checked. */
  public UserSettings settings(AppDataLocation location, PrivateFiles files) {
    return new UserSettings(location, files) {
      @Override
      public Optional<String> name() {
        check("UserSettings.name");
        return super.name();
      }

      @Override
      public void saveName(String typedName) throws IOException {
        check("UserSettings.saveName");
        super.saveName(typedName);
      }

      @Override
      public boolean deleteLastWeeks() {
        check("UserSettings.deleteLastWeeks");
        return super.deleteLastWeeks();
      }

      // The main window's reads and writes (added 2026-12-25, u4-service-builder Step 18).

      @Override
      public Theme theme() {
        check("UserSettings.theme");
        return super.theme();
      }

      @Override
      public Optional<WindowBounds> windowBounds() {
        check("UserSettings.windowBounds");
        return super.windowBounds();
      }

      @Override
      public void saveWindowBounds(WindowBounds bounds) throws IOException {
        check("UserSettings.saveWindowBounds");
        super.saveWindowBounds(bounds);
      }

      @Override
      public void addSuggestions(List<String> typed) throws IOException {
        check("UserSettings.addSuggestions");
        super.addSuggestions(typed);
      }
    };
  }

  /**
   * The service file whose reads and writes are checked (added 2026-12-25, u4-service-builder Step
   * 18).
   */
  public ServiceStore serviceStore(AppDataLocation location, PrivateFiles files) {
    return new ServiceStore(location, files) {
      @Override
      public ServiceLoad load() throws IOException {
        check("ServiceStore.load");
        return super.load();
      }

      @Override
      public void save(ServiceSnapshot service) throws IOException {
        check("ServiceStore.save");
        super.save(service);
      }
    };
  }

  /** Records the call; on the UI thread it is also a violation. */
  public void check(String call) {
    String thread = Thread.currentThread().getName();
    calls.add(call + " on " + thread);
    if (TestUiThread.isUiThread()) {
      violations.add(call + " on " + thread);
    }
  }

  /** Every call, as "Type.method on thread". */
  public List<String> calls() {
    return List.copyOf(calls);
  }

  /** The calls' names, as "Type.method", in order. */
  public List<String> called() {
    return calls.stream().map(call -> call.substring(0, call.indexOf(" on "))).toList();
  }

  /** The calls made on the UI thread. */
  public List<String> violations() {
    return List.copyOf(violations);
  }
}
