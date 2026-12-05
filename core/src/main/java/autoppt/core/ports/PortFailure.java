package autoppt.core.ports;

import java.time.Duration;
import java.util.Objects;
import java.util.Optional;

/**
 * The only exception that crosses a port (contract C2). Every port converts what its service
 * returns into one of the {@link Kind}s. The message holds only the kind and the stable code, never
 * a reply body, a secret or user text.
 */
public final class PortFailure extends Exception {

  private static final long serialVersionUID = 1L;

  /** The failure kinds of contract C2. */
  public enum Kind {
    /** The probe failed, or a real network failure (not a timeout). */
    ConnectionLost,
    /** A call exceeded its time limit. */
    TimedOut,
    /** Google sign-in is no longer valid. */
    SignInExpired,
    /** The ESV key, the library token or the Google client was refused or disabled. */
    KeyRejected,
    /** Carries a wait hint; retry. */
    RateLimited,
    /** A 5xx; retry. */
    ServerBusy,
    /** A passage, a single hymn or a file is not there. */
    NotFound,
    /** The template is not shared or does not allow copying. */
    AccessDenied,
    /** First save wins: stale SHA, or the new hymn id already exists. */
    Conflict,
    /** Google Drive storage only; stop the run, no retry. */
    DriveFull,
    /** A file or reply that cannot be parsed. */
    Malformed,
    /** A library or setup file parses as too new; never raised by Google or ESV. */
    NeedsAppUpdate,
    /** The request is over a service limit, for example more than 500 verses. */
    TooLarge,
    /** Anything else, with a code for the support details. */
    Unexpected
  }

  /** The failure kind; never null. */
  private final Kind kind;

  /** The service's wait hint; set only for {@link Kind#RateLimited}, otherwise null. */
  private final Duration waitHint;

  /** The stable code for the support details; never null. */
  private final String code;

  /** A failure of the given kind with a stable code for the support details. */
  public PortFailure(Kind kind, String code) {
    this(kind, code, null, null);
  }

  /** A failure of the given kind that keeps its cause for the safe exception text. */
  public PortFailure(Kind kind, String code, Throwable cause) {
    this(kind, code, null, cause);
  }

  private PortFailure(Kind kind, String code, Duration waitHint, Throwable cause) {
    super(Objects.requireNonNull(kind, "kind") + " " + Objects.requireNonNull(code, "code"), cause);
    this.kind = kind;
    this.code = code;
    this.waitHint = waitHint;
  }

  /** A failure of the given kind whose code is the kind's name. */
  public static PortFailure of(Kind kind) {
    return new PortFailure(kind, kind.name());
  }

  /** A {@link Kind#RateLimited} failure carrying the service's wait hint. */
  public static PortFailure rateLimited(Duration waitHint, String code) {
    Objects.requireNonNull(waitHint, "waitHint");
    return new PortFailure(Kind.RateLimited, code, waitHint, null);
  }

  /** The failure kind the caller acts on (retry, stop, or show the plain message). */
  public Kind kind() {
    return kind;
  }

  /** Set only for {@link Kind#RateLimited}. */
  public Optional<Duration> waitHint() {
    return Optional.ofNullable(waitHint);
  }

  /** The stable code for the error dialog and the support details. */
  public String code() {
    return code;
  }
}
