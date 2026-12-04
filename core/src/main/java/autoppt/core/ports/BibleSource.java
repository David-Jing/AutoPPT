package autoppt.core.ports;

import autoppt.core.model.Passage;

/** Implemented in esv (EsvClient). Used by PassageLayout and SetupService. */
public interface BibleSource {
  /**
   * One query for one piece of the passage field (already split on ';'). Sends the reference as
   * typed. Returns the canonical reference and the verses. A reference the service cannot find is
   * NotFound. Over a service limit is TooLarge. Time limit 10 s.
   */
  Passage passage(String reference) throws PortFailure;

  /**
   * Checks a CANDIDATE key with one inexpensive request, before anything is saved (FR2.4, FR2.9).
   * KeyRejected if refused. Time limit 10 s.
   */
  void checkKey(String candidateEsvKey) throws PortFailure;
}
