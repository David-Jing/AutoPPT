package autoppt.core.fakes;

import autoppt.core.model.Passage;
import autoppt.core.ports.BibleSource;
import autoppt.core.ports.PortFailure;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A Bible source with passages set by the test. An unknown reference is {@code NotFound}, as the
 * ESV row of contract C11 says.
 */
public final class FakeBibleSource implements BibleSource {

  private final Map<String, Passage> passages = new HashMap<>();
  private final Map<String, PortFailure> failures = new HashMap<>();
  private final List<String> queries = new ArrayList<>();
  private final List<String> checkedKeys = new ArrayList<>();
  private final FailureScript keyCheck = new FailureScript();

  public FakeBibleSource with(Passage passage) {
    passages.put(passage.reference(), passage);
    return this;
  }

  public FakeBibleSource failing(String reference, PortFailure.Kind kind) {
    failures.put(reference, PortFailure.of(kind));
    return this;
  }

  public FailureScript keyCheck() {
    return keyCheck;
  }

  public synchronized List<String> queries() {
    return List.copyOf(queries);
  }

  public synchronized List<String> checkedKeys() {
    return List.copyOf(checkedKeys);
  }

  @Override
  public synchronized Passage passage(String reference) throws PortFailure {
    queries.add(reference);
    PortFailure failure = failures.get(reference);
    if (failure != null) {
      throw failure;
    }
    Passage passage = passages.get(reference);
    if (passage == null) {
      throw new PortFailure(PortFailure.Kind.NotFound, "ESV_NOT_FOUND");
    }
    return passage;
  }

  @Override
  public synchronized void checkKey(String candidateEsvKey) throws PortFailure {
    checkedKeys.add(candidateEsvKey);
    keyCheck.throwIfScripted();
  }
}
