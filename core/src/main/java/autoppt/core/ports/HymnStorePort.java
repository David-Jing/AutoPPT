package autoppt.core.ports;

import autoppt.core.model.Hymn;
import autoppt.core.model.Written;

/**
 * Implemented in library (HymnStore). U2 owns the signature, U5 builds the implementation. Time
 * limit for each call 30 s. After a success the cache must learn the change: the caller passes what
 * was written to {@link LibrarySyncPort#recordWritten}, or the deleted path to {@link
 * LibrarySyncPort#recordDeleted} (R-11; U5 performance-design D4; changed 2026-12-29,
 * u5-hymns-and-sharing code-generation).
 */
public interface HymnStorePort {
  /**
   * Writes an edited hymn using the last-known SHA. First save wins. Conflict if someone changed
   * the hymn first. The message names the hymn and the typed user name (FR7.3). Returns the bytes
   * sent and the new SHA.
   */
  Written save(Hymn edited, String lastKnownSha, String userName) throws PortFailure;

  /**
   * Adds a new hymn with no SHA. Conflict if the id already exists. Returns the bytes sent and the
   * new SHA.
   */
  Written create(Hymn added, String userName) throws PortFailure;

  /** Deletes a hymn using the last-known SHA. Conflict if someone changed it first. */
  void delete(String hymnId, String lastKnownSha, String userName) throws PortFailure;
}
