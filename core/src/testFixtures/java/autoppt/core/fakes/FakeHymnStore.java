package autoppt.core.fakes;

import autoppt.core.model.Hymn;
import autoppt.core.ports.HymnStorePort;
import autoppt.core.ports.PortFailure;
import java.util.HashMap;
import java.util.Map;

/**
 * A hymn store with first-save-wins: a save or delete with a stale SHA, or a create of an id that
 * exists, is {@code Conflict} (contract C1, C11).
 */
public final class FakeHymnStore implements HymnStorePort {

  private final Map<String, String> shaById = new HashMap<>();
  private final FailureScript failures = new FailureScript();
  private int version;

  public FakeHymnStore withHymn(String hymnId, String sha) {
    shaById.put(hymnId, sha);
    return this;
  }

  public FailureScript failures() {
    return failures;
  }

  public synchronized String shaOf(String hymnId) {
    return shaById.get(hymnId);
  }

  @Override
  public synchronized String save(Hymn edited, String lastKnownSha, String userName)
      throws PortFailure {
    failures.throwIfScripted();
    if (!lastKnownSha.equals(shaById.get(edited.hymnId()))) {
      throw new PortFailure(PortFailure.Kind.Conflict, "HYMN_STALE");
    }
    return store(edited.hymnId());
  }

  @Override
  public synchronized String create(Hymn added, String userName) throws PortFailure {
    failures.throwIfScripted();
    if (shaById.containsKey(added.hymnId())) {
      throw new PortFailure(PortFailure.Kind.Conflict, "HYMN_EXISTS");
    }
    return store(added.hymnId());
  }

  @Override
  public synchronized void delete(String hymnId, String lastKnownSha, String userName)
      throws PortFailure {
    failures.throwIfScripted();
    if (!lastKnownSha.equals(shaById.get(hymnId))) {
      throw new PortFailure(PortFailure.Kind.Conflict, "HYMN_STALE");
    }
    shaById.remove(hymnId);
  }

  private String store(String hymnId) {
    version++;
    String sha = "sha" + version;
    shaById.put(hymnId, sha);
    return sha;
  }
}
