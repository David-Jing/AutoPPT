package autoppt.core.model;

import java.util.List;

/**
 * An opaque handle to a downloaded copy of every hymn (contract C5). It discards itself when closed
 * without {@code swapIn}.
 */
public interface TemporaryLibrary extends AutoCloseable {
  /** The number of hymns in the copy. */
  int hymnCount();

  /** The hymns skipped as malformed or too new. */
  List<SkippedFile> skipped();

  /** Discards the copy unless it was swapped in. */
  @Override
  void close();
}
