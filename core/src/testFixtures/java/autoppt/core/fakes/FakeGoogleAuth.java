package autoppt.core.fakes;

import autoppt.core.model.AccessToken;
import autoppt.core.ports.GoogleAuthPort;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.SignInResult;
import java.time.Instant;

/** A Google sign-in with a scripted result; a SIGNED_IN result marks the fake signed in. */
public final class FakeGoogleAuth implements GoogleAuthPort {

  private final FailureScript signInFailures = new FailureScript();
  private final FailureScript tokenFailures = new FailureScript();
  private volatile SignInResult nextResult = SignInResult.SIGNED_IN;
  private volatile boolean signedIn;
  private volatile int signInCalls;

  public FakeGoogleAuth nextResult(SignInResult result) {
    nextResult = result;
    return this;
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

  @Override
  public SignInResult signIn() throws PortFailure {
    signInCalls++;
    signInFailures.throwIfScripted();
    if (nextResult == SignInResult.SIGNED_IN) {
      signedIn = true;
    }
    return nextResult;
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
