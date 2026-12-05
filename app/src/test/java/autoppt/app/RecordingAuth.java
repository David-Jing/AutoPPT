package autoppt.app;

import autoppt.core.fakes.FakeGoogleAuth;
import autoppt.core.model.AccessToken;
import autoppt.core.ports.GoogleAuthPort;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.SignInResult;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * The core {@link FakeGoogleAuth} with the thread of every call recorded, and a sign-out that can
 * be made to block, as the real one blocks while a token refresh is in flight (up to 30 s).
 */
public final class RecordingAuth implements GoogleAuthPort {

  private final FakeGoogleAuth fake;
  private final List<String> calls = new CopyOnWriteArrayList<>();
  private volatile CountDownLatch signOutRelease;
  private final CountDownLatch signOutEntered = new CountDownLatch(1);

  public RecordingAuth(FakeGoogleAuth fake) {
    this.fake = fake;
  }

  /** From now on signOut waits until the latch is released, at most 30 seconds. */
  public RecordingAuth blockSignOutUntil(CountDownLatch release) {
    this.signOutRelease = release;
    return this;
  }

  /** True once a sign-out has started, within the limit. */
  public boolean awaitSignOutEntered(Duration limit) throws InterruptedException {
    return signOutEntered.await(limit.toMillis(), TimeUnit.MILLISECONDS);
  }

  /** Each call as "name on thread". */
  public List<String> calls() {
    return List.copyOf(calls);
  }

  private void record(String name) {
    calls.add(name + " on " + Thread.currentThread().getName());
  }

  @Override
  public SignInResult signIn() throws PortFailure {
    record("signIn");
    return fake.signIn();
  }

  @Override
  public void cancelSignIn() {
    record("cancelSignIn");
    fake.cancelSignIn();
  }

  @Override
  public AccessToken accessToken() throws PortFailure {
    record("accessToken");
    return fake.accessToken();
  }

  @Override
  public void signOut() {
    record("signOut");
    signOutEntered.countDown();
    CountDownLatch release = signOutRelease;
    if (release != null) {
      try {
        if (!release.await(30, TimeUnit.SECONDS)) {
          throw new IllegalStateException("the blocked sign-out was never released");
        }
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      }
    }
    fake.signOut();
  }
}
