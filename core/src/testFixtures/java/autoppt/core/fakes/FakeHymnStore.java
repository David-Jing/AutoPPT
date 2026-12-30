package autoppt.core.fakes;

import autoppt.core.hymns.HymnLyrics;
import autoppt.core.model.Hymn;
import autoppt.core.model.Written;
import autoppt.core.ports.HymnStorePort;
import autoppt.core.ports.PortFailure;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A hymn store with first-save-wins: a save or delete with a stale SHA, or a create of an id that
 * exists, is {@code Conflict} (contract C1, C11). Every call is recorded, a failed one too.
 */
public final class FakeHymnStore implements HymnStorePort {

  /**
   * One call: {@code save}, {@code create} or {@code delete}, the hymn's id, the SHA sent (none for
   * a create) and the user name.
   */
  public record Call(String kind, String hymnId, Optional<String> sha, String userName) {}

  private final Map<String, String> shaById = new HashMap<>();
  private final List<Call> calls = new ArrayList<>();
  private final List<Hymn> sent = new ArrayList<>();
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

  public synchronized List<Call> calls() {
    return List.copyOf(calls);
  }

  /** The hymns given to {@code save} and {@code create}, in order. */
  public synchronized List<Hymn> sent() {
    return List.copyOf(sent);
  }

  @Override
  public synchronized Written save(Hymn edited, String lastKnownSha, String userName)
      throws PortFailure {
    calls.add(new Call("save", edited.hymnId(), Optional.of(lastKnownSha), userName));
    sent.add(edited);
    failures.throwIfScripted();
    if (!lastKnownSha.equals(shaById.get(edited.hymnId()))) {
      throw new PortFailure(PortFailure.Kind.Conflict, "HYMN_STALE");
    }
    return store(edited);
  }

  @Override
  public synchronized Written create(Hymn added, String userName) throws PortFailure {
    calls.add(new Call("create", added.hymnId(), Optional.empty(), userName));
    sent.add(added);
    failures.throwIfScripted();
    if (shaById.containsKey(added.hymnId())) {
      throw new PortFailure(PortFailure.Kind.Conflict, "HYMN_EXISTS");
    }
    return store(added);
  }

  @Override
  public synchronized void delete(String hymnId, String lastKnownSha, String userName)
      throws PortFailure {
    calls.add(new Call("delete", hymnId, Optional.of(lastKnownSha), userName));
    failures.throwIfScripted();
    if (!lastKnownSha.equals(shaById.get(hymnId))) {
      throw new PortFailure(PortFailure.Kind.Conflict, "HYMN_STALE");
    }
    shaById.remove(hymnId);
  }

  private Written store(Hymn hymn) {
    version++;
    String sha = "sha" + version;
    shaById.put(hymn.hymnId(), sha);
    String text = hymn.hymnId() + "\n\n" + HymnLyrics.text(hymn.blocks());
    return new Written(
        "hymns/" + hymn.hymnId() + ".md", text.getBytes(StandardCharsets.UTF_8), sha);
  }
}
