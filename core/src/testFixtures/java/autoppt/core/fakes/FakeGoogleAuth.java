package autoppt.core.fakes;

import autoppt.core.model.AccessToken;
import autoppt.core.ports.GoogleAuthPort;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.SignInResult;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * A Google sign-in with a scripted result; a SIGNED_IN result marks the fake signed in.
 *
 * <p>By default {@link #signIn()} answers at once with the scripted result. After {@link
 * #waitUntilCancelled()} it blocks, as the real sign-in waits on the browser, until {@link
 * #cancelSignIn()} ends the wait as CANCELLED. As contract C1 says, {@link #cancelSignIn()} does
 * nothing when no sign-in is waiting (review R5a-02).
 */
public final class FakeGoogleAuth implements GoogleAuthPort {

  /** A test that never cancels fails instead of hanging the build. */
  private static final Duration WAIT_LIMIT = Duration.ofSeconds(30);

  private final FailureScript signInFailures = new FailureScript();
  private final FailureScript tokenFailures = new FailureScript();
  private volatile SignInResult nextResult = SignInResult.SIGNED_IN;
  private volatile boolean signedIn;
  private volatile int signInCalls;
  private volatile int cancelCalls;
  private volatile boolean waitMode;
  private volatile CountDownLatch activeWait;
  private volatile CountDownLatch waitStarted = new CountDownLatch(1);

  public FakeGoogleAuth nextResult(SignInResult result) {
    nextResult = result;
    return this;
  }

  /** From now on {@link #signIn()} waits until {@link #cancelSignIn()} is called. */
  public FakeGoogleAuth waitUntilCancelled() {
    waitStarted = new CountDownLatch(1);
    waitMode = true;
    return this;
  }

  /** From now on {@link #signIn()} answers at once again. */
  public FakeGoogleAuth stopWaiting() {
    waitMode = false;
    return this;
  }

  /** True once a {@link #signIn()} is waiting, within the limit. */
  public boolean awaitWaiting(Duration limit) throws InterruptedException {
    return waitStarted.await(limit.toMillis(), TimeUnit.MILLISECONDS);
  }

  public FailureScript signInFailures() {
    return signInFailures;
  }

  public FailureScript tokenFailures() {
    return tokenFailures;
  }

  public boolean signedIn() {
    return signedIn;
  }

  public int signInCalls() {
    return signInCalls;
  }

  public int cancelCalls() {
    return cancelCalls;
  }

  /**
   * Answers the scripted result, or in wait mode waits for {@link #cancelSignIn()} and answers
   * CANCELLED. Only SIGNED_IN marks the fake signed in; MISSING_ACCESS saves nothing.
   */
  @Override
  public SignInResult signIn() throws PortFailure {
    signInCalls++;
    signInFailures.throwIfScripted();
    if (waitMode) {
      return waitForCancel();
    }
    if (nextResult == SignInResult.SIGNED_IN) {
      signedIn = true;
    }
    return nextResult;
  }

  private SignInResult waitForCancel() {
    CountDownLatch wait = new CountDownLatch(1);
    activeWait = wait;
    waitStarted.countDown();
    try {
      if (!wait.await(WAIT_LIMIT.toMillis(), TimeUnit.MILLISECONDS)) {
        throw new IllegalStateException("FakeGoogleAuth: the waiting sign-in was never cancelled");
      }
      return SignInResult.CANCELLED;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return SignInResult.CANCELLED;
    } finally {
      activeWait = null;
    }
  }

  /** Ends a waiting sign-in as CANCELLED; does nothing when no sign-in is waiting. */
  @Override
  public void cancelSignIn() {
    cancelCalls++;
    CountDownLatch wait = activeWait;
    if (wait != null) {
      wait.countDown();
    }
  }

  @Override
  public AccessToken accessToken() throws PortFailure {
    tokenFailures.throwIfScripted();
    if (!signedIn) {
      throw new PortFailure(PortFailure.Kind.SignInExpired, "GOOGLE_NOT_SIGNED_IN");
    }
    return new AccessToken("fake-access", Instant.parse("2030-01-01T00:00:00Z"));
  }

  @Override
  public void signOut() {
    signedIn = false;
  }
}
