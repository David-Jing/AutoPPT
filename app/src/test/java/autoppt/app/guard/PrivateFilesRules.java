package autoppt.app.guard;

import static autoppt.app.guard.JavaAnalysis.topLevelName;

import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.LambdaExpressionTree;
import com.sun.source.tree.MemberReferenceTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.NewClassTree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;

/**
 * Durable writes stay durable (security-design S1, performance-design D7): production code never
 * passes {@code PrivateFiles} a forcer of its own. Outside {@code PrivateFiles}, any use of the
 * test fixture {@code CountingPrivateFiles} or of {@code PrivateFiles.Forcer} (named, or as the
 * target of a lambda or method reference) fails, and the three-argument {@code PrivateFiles}
 * constructor may be called only by the {@code this(...)} of {@code PrivateFiles(AppDataLocation,
 * PlatformPermissions)}, passing a static final field of {@code PrivateFiles}.
 *
 * <p>The guard's compilation runs with the test class path, which holds the core test fixtures, so
 * a production use of {@code CountingPrivateFiles} compiles there and is caught here; the real
 * Gradle build of the module would fail to compile it.
 */
final class PrivateFilesRules {

  static final String PRIVATE_FILES = "autoppt.core.files.PrivateFiles";
  static final String FORCER = PRIVATE_FILES + ".Forcer";
  static final String COUNTING_PRIVATE_FILES = "autoppt.core.files.CountingPrivateFiles";
  private static final String APP_DATA_LOCATION = "autoppt.core.files.AppDataLocation";
  private static final String PLATFORM_PERMISSIONS = "autoppt.core.files.PlatformPermissions";

  private PrivateFilesRules() {}

  static List<String> violations(JavaAnalysis a) {
    Set<String> found = new LinkedHashSet<>();
    a.scan(
        new TreePathScanner<>() {
          @Override
          public Void visitIdentifier(IdentifierTree node, Void unused) {
            checkName(getCurrentPath());
            return super.visitIdentifier(node, unused);
          }

          @Override
          public Void visitMemberSelect(MemberSelectTree node, Void unused) {
            checkName(getCurrentPath());
            return super.visitMemberSelect(node, unused);
          }

          @Override
          public Void visitNewClass(NewClassTree node, Void unused) {
            checkConstructor(getCurrentPath());
            return super.visitNewClass(node, unused);
          }

          @Override
          public Void visitMethodInvocation(MethodInvocationTree node, Void unused) {
            checkConstructor(getCurrentPath());
            return super.visitMethodInvocation(node, unused);
          }

          @Override
          public Void visitMemberReference(MemberReferenceTree node, Void unused) {
            checkConstructor(getCurrentPath());
            checkTarget(getCurrentPath());
            return super.visitMemberReference(node, unused);
          }

          @Override
          public Void visitLambdaExpression(LambdaExpressionTree node, Void unused) {
            checkTarget(getCurrentPath());
            return super.visitLambdaExpression(node, unused);
          }

          private void checkName(TreePath path) {
            Element element = a.element(path);
            if (within(element, COUNTING_PRIVATE_FILES)) {
              found.add(
                  a.where(path) + ": uses CountingPrivateFiles, a test fixture, in production");
            } else if (within(element, FORCER) && !insidePrivateFiles(a, path)) {
              found.add(
                  a.where(path) + ": uses PrivateFiles.Forcer, which only PrivateFiles may use");
            }
          }

          private void checkConstructor(TreePath path) {
            if (a.element(path) instanceof ExecutableElement c
                && c.getKind() == ElementKind.CONSTRUCTOR
                && within(c, PRIVATE_FILES)
                && c.getParameters().size() == 3
                && !inTheDelegatingConstructor(a, path)) {
              found.add(
                  a.where(path)
                      + ": calls the PrivateFiles constructor that takes a forcer, which only"
                      + " PrivateFiles(AppDataLocation, PlatformPermissions) may call");
            }
          }

          private void checkTarget(TreePath path) {
            if (a.isA(a.trees.getTypeMirror(path), FORCER) && !insidePrivateFiles(a, path)) {
              found.add(
                  a.where(path)
                      + ": makes a PrivateFiles.Forcer, which only PrivateFiles may make");
            }
          }
        });
    return new ArrayList<>(found);
  }

  /** Each call of the three-argument constructor, to check the scan sees the real one. */
  static List<String> forcerConstructorCalls(JavaAnalysis a) {
    List<String> found = new ArrayList<>();
    TypeElement type = a.elements.getTypeElement(PRIVATE_FILES);
    if (type == null) {
      return found;
    }
    for (Element member : type.getEnclosedElements()) {
      if (member instanceof ExecutableElement c
          && c.getKind() == ElementKind.CONSTRUCTOR
          && c.getParameters().size() == 3) {
        a.calls(c).forEach(call -> found.add(a.where(call)));
      }
    }
    return found;
  }

  /** True when the element is the named type or is declared inside it. */
  private static boolean within(Element element, String qualifiedName) {
    for (Element e = element; e != null; e = e.getEnclosingElement()) {
      if (e instanceof TypeElement type && type.getQualifiedName().contentEquals(qualifiedName)) {
        return true;
      }
    }
    return false;
  }

  private static boolean insidePrivateFiles(JavaAnalysis a, TreePath path) {
    return topLevelName(a.enclosingClass(path)).equals(PRIVATE_FILES);
  }

  /**
   * The {@code this(...)} of {@code PrivateFiles(AppDataLocation, PlatformPermissions)} itself,
   * whose forcer is a static final field of {@code PrivateFiles} (the one that forces to disk).
   */
  private static boolean inTheDelegatingConstructor(JavaAnalysis a, TreePath path) {
    ExecutableElement method = a.enclosingMethod(path);
    TypeElement owner = a.enclosingClass(path);
    if (method == null
        || method.getKind() != ElementKind.CONSTRUCTOR
        || owner == null
        || !owner.getQualifiedName().contentEquals(PRIVATE_FILES)
        || !(path.getLeaf() instanceof MethodInvocationTree)) {
      return false;
    }
    List<String> parameters =
        method.getParameters().stream().map(p -> a.types.erasure(p.asType()).toString()).toList();
    List<TreePath> arguments = JavaAnalysis.arguments(path);
    return parameters.equals(List.of(APP_DATA_LOCATION, PLATFORM_PERMISSIONS))
        && arguments.size() == 3
        && a.element(arguments.get(2)) instanceof VariableElement forcer
        && JavaAnalysis.isStaticFinalField(forcer)
        && within(forcer, PRIVATE_FILES);
  }
}
