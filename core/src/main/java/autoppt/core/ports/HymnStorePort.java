package autoppt.core.ports;

import autoppt.core.model.Hymn;

/**
 * Implemented in library (HymnStore). U2 owns the signature, U5 builds the implementation. Time
 * limit for each call 30 s. After a success the cache must learn the new SHA; U5 adds the
 * LibrarySyncPort method for that (R-11; changed 2026-12-06, simplification).
 */
public interface HymnStorePort {
  /**
   * Writes an edited hymn using the last-known SHA. First save wins. Conflict if someone changed
   * the hymn first. The message names the hymn and the typed user name (FR7.3). Returns the new
   * SHA.
   */
  String save(Hymn edited, String lastKnownSha, String userName) throws PortFailure;

  /** Adds a new hymn with no SHA. Conflict if the id already exists. Returns the new SHA. */
  String create(Hymn added, String userName) throws PortFailure;

  /** Deletes a hymn using the last-known SHA. Conflict if someone changed it first. */
  void delete(String hymnId, String lastKnownSha, String userName) throws PortFailure;
}
