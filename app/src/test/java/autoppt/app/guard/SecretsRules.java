package autoppt.app.guard;

import static autoppt.app.guard.JavaAnalysis.key;
import static autoppt.app.guard.JavaAnalysis.topLevelName;

import com.sun.source.tree.BinaryTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MemberReferenceTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.Tree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javax.lang.model.element.ExecutableElement;

/**
 * The secrets file (NFR9.3, contract C8; review R9-02): only {@code AppDataLocation}, which owns
 * the path, and {@code FileSecretStore}, its one writer, name it. Elsewhere a folded constant
 * string holding {@code secrets.json}, a constant ending in {@code secrets} or {@code secrets.}
 * that a sum continues, any string literal holding {@code secrets} in any case (its value after
 * Unicode translation, so a {@code new StringBuilder("secrets")} counts too; review N9-02), or a
 * use of {@code AppDataLocation.secretsFile()} (called or referenced) fails.
 */
final class SecretsRules {

  static final String APP_DATA_LOCATION = "autoppt.core.files.AppDataLocation";
  static final String FILE_SECRET_STORE = "autoppt.core.secrets.FileSecretStore";
  static final Set<String> MAY_NAME_THE_SECRETS_FILE = Set.of(APP_DATA_LOCATION, FILE_SECRET_STORE);
  private static final String SECRETS_FILE = APP_DATA_LOCATION + "#secretsFile";

  private SecretsRules() {}

  static List<String> violations(JavaAnalysis a) {
    List<String> found = new ArrayList<>();
    for (TreePath constant : a.constantStrings()) {
      if (mayName(a, constant)) {
        continue;
      }
      String text = a.constantString(constant).toLowerCase(Locale.ROOT);
      if (text.contains("secrets.json")) {
        found.add(
            a.where(constant) + ": names the secrets file, which only FileSecretStore writes");
      } else if ((text.endsWith("secrets") || text.endsWith("secrets."))
          && constant.getParentPath().getLeaf().getKind() == Tree.Kind.PLUS
          && ((BinaryTree) constant.getParentPath().getLeaf()).getLeftOperand()
              == constant.getLeaf()) {
        found.add(a.where(constant) + ": builds the secrets file's name from parts");
      }
    }
    a.scan(
        new TreePathScanner<>() {
          @Override
          public Void visitLiteral(LiteralTree node, Void unused) {
            if (node.getValue() instanceof String text
                && text.toLowerCase(Locale.ROOT).contains("secrets")
                && !mayName(a, getCurrentPath())) {
              found.add(
                  a.where(getCurrentPath())
                      + ": a string holding \"secrets\", which only AppDataLocation and"
                      + " FileSecretStore may write: "
                      + text);
            }
            return super.visitLiteral(node, unused);
          }

          @Override
          public Void visitMethodInvocation(MethodInvocationTree node, Void unused) {
            check(getCurrentPath());
            return super.visitMethodInvocation(node, unused);
          }

          @Override
          public Void visitMemberReference(MemberReferenceTree node, Void unused) {
            check(getCurrentPath());
            return super.visitMemberReference(node, unused);
          }

          private void check(TreePath path) {
            if (a.element(path) instanceof ExecutableElement m
                && key(m).equals(SECRETS_FILE)
                && !mayName(a, path)) {
              found.add(a.where(path) + ": uses secretsFile(), which only FileSecretStore writes");
            }
          }
        });
    return found;
  }

  /** The uses of {@code secretsFile()} in a class, for the check that the scan sees them. */
  static long secretsFileUses(JavaAnalysis a, String type) {
    long[] count = {0};
    a.scan(
        new TreePathScanner<>() {
          @Override
          public Void visitMethodInvocation(MethodInvocationTree node, Void unused) {
            if (a.element(getCurrentPath()) instanceof ExecutableElement m
                && key(m).equals(SECRETS_FILE)
                && topLevelName(a.enclosingClass(getCurrentPath())).equals(type)) {
              count[0]++;
            }
            return super.visitMethodInvocation(node, unused);
          }
        });
    return count[0];
  }

  private static boolean mayName(JavaAnalysis a, TreePath path) {
    return MAY_NAME_THE_SECRETS_FILE.contains(topLevelName(a.enclosingClass(path)));
  }
}
