package autoppt.core.http;

import java.io.IOException;

/**
 * A reply over its size limit (security-design S5, NFR9.16): 10 MB for every reply, counted after
 * decompression for Google replies, and 50 MB for the shared library's full-download archive. The
 * adapters map it to {@code Malformed}. The message names the limit only, never the body.
 */
public final class ReplyTooLargeException extends IOException {

  private static final long serialVersionUID = 1L;

  /** A reply that went over {@code limitBytes}. */
  public ReplyTooLargeException(long limitBytes) {
    super("reply over " + limitBytes + " bytes");
  }
}
