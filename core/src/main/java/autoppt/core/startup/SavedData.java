package autoppt.core.startup;

/**
 * What start-up finds saved (functional-spec R7, R8).
 *
 * @param keys a readable secrets.json with all five keys
 * @param name a saved user name
 * @param signedIn a saved Google refresh token
 * @param cacheComplete the library cache has its marker file
 */
public record SavedData(boolean keys, boolean name, boolean signedIn, boolean cacheComplete) {

  /** The first wizard step whose data is missing, or 0 when the wizard need not run. */
  public int firstMissingStep() {
    if (!keys) {
      return 1;
    }
    if (!name) {
      return 2;
    }
    return signedIn ? 0 : 3;
  }
}
