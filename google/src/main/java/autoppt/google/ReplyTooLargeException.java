package autoppt.google;

import java.io.IOException;

/**
 * A reply over its size limit (10 MB, counted after decompression; security-design S5). The
 * adapters map it to {@code Malformed}. The message names the limit only, never the body.
 */
public final class ReplyTooLargeException extends IOException {

  private static final long serialVersionUID = 1L;

  public ReplyTooLargeException(long limitBytes) {
    super("reply over " + limitBytes + " bytes");
  }
}
