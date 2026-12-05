package autoppt.app.guard;

import com.sun.source.tree.AssignmentTree;
import com.sun.source.tree.BinaryTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.CompoundAssignmentTree;
import com.sun.source.tree.ConditionalExpressionTree;
import com.sun.source.tree.ExpressionTree;
import com.sun.source.tree.ImportTree;
import com.sun.source.tree.LambdaExpressionTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.tree.MemberReferenceTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.NewClassTree;
import com.sun.source.tree.ParenthesizedTree;
import com.sun.source.tree.ReturnTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.TypeCastTree;
import com.sun.source.tree.UnaryTree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import com.sun.source.util.Trees;
import java.io.IOException;
import java.io.OutputStream;
import java.io.StringWriter;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.FileObject;
import javax.tools.ForwardingJavaFileManager;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileManager;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;

/**
 * Java sources parsed and attributed by the JDK compiler ({@code javax.tools} and the public {@code
 * com.sun.source} tree API), for the source guards (plan Step 9, review R9-02). The compiler has
 * already translated Unicode escapes and left out comments, every name is resolved to its
 * declaration, and {@link #constant} folds compile-time constant strings. Nothing is written:
 * annotation processing is off and class output is discarded.
 *
 * <p>An index built once per compilation answers the flow questions the guards ask: every value a
 * variable is given, every call of a method or constructor, the methods used through a method
 * reference, and the types the compilation declares.
 */
final class JavaAnalysis {

  final Trees trees;
  final Elements elements;
  final Types types;
  final List<CompilationUnitTree> units;
  final List<String> errors;
  private final Path root;
  private final Map<Element, List<TreePath>> values = new HashMap<>();
  private final Map<ExecutableElement, List<TreePath>> calls = new HashMap<>();
  private final Set<ExecutableElement> referenced = new HashSet<>();
  private final Map<ExecutableElement, TreePath> methods = new HashMap<>();
  private final Set<TypeElement> declared = new HashSet<>();
  private List<TreePath> constantStrings;

  private JavaAnalysis(
      JavacTask task, List<CompilationUnitTree> units, List<String> errors, Path root) {
    this.trees = Trees.instance(task);
    this.elements = task.getElements();
    this.types = task.getTypes();
    this.units = units;
    this.errors = errors;
    this.root = root;
    Indexer indexer = new Indexer();
    for (CompilationUnitTree unit : units) {
      indexer.scan(new TreePath(unit), null);
    }
  }

  /** Every file together, as one compilation, with the test JVM's class path. */
  static JavaAnalysis ofFiles(Path root, List<Path> files) {
    JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
    DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
    StandardJavaFileManager standard =
        compiler.getStandardFileManager(diagnostics, Locale.ROOT, StandardCharsets.UTF_8);
    return compile(
        compiler, standard, diagnostics, standard.getJavaFileObjectsFromPaths(files), root);
  }

  /**
   * Snippets compiled in memory with the same options and class path. Each key is the file name
   * without {@code .java}, for example {@code snippet/S0}.
   */
  static JavaAnalysis ofSources(Map<String, String> sources) {
    JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
    DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
    StandardJavaFileManager standard =
        compiler.getStandardFileManager(diagnostics, Locale.ROOT, StandardCharsets.UTF_8);
    List<JavaFileObject> files = new ArrayList<>();
    sources.forEach((name, code) -> files.add(new InMemorySource(name, code)));
    return compile(compiler, standard, diagnostics, files, null);
  }

  private static JavaAnalysis compile(
      JavaCompiler compiler,
      StandardJavaFileManager standard,
      DiagnosticCollector<JavaFileObject> diagnostics,
      Iterable<? extends JavaFileObject> files,
      Path root) {
    List<String> options =
        List.of(
            "-proc:none",
            "-implicit:none",
            "-Xlint:none",
            "-encoding",
            "UTF-8",
            "-classpath",
            System.getProperty("java.class.path"));
    JavacTask task =
        (JavacTask)
            compiler.getTask(
                new StringWriter(), new Discarding(standard), diagnostics, options, null, files);
    try {
      List<CompilationUnitTree> units = new ArrayList<>();
      task.parse().forEach(units::add);
      task.analyze();
      List<String> errors = new ArrayList<>();
      for (Diagnostic<? extends JavaFileObject> d : diagnostics.getDiagnostics()) {
        if (d.getKind() == Diagnostic.Kind.ERROR) {
          String file = d.getSource() == null ? "?" : d.getSource().getName();
          errors.add(file + ":" + d.getLineNumber() + ": " + d.getMessage(Locale.ROOT));
        }
      }
      return new JavaAnalysis(task, units, errors, root);
    } catch (IOException e) {
      throw new IllegalStateException("the compiler could not read the sources", e);
    }
  }

  /** Runs a scanner over every file of the compilation. */
  void scan(TreePathScanner<Void, Void> scanner) {
    for (CompilationUnitTree unit : units) {
      scanner.scan(new TreePath(unit), null);
    }
  }

  // ---------------------------------------------------------------- where and what

  /** The file of a tree, from the project root (or the snippet's name), and its line. */
  String where(TreePath path) {
    CompilationUnitTree unit = path.getCompilationUnit();
    long position = trees.getSourcePositions().getStartPosition(unit, path.getLeaf());
    return file(unit) + ":" + unit.getLineMap().getLineNumber(position);
  }

  String file(CompilationUnitTree unit) {
    URI uri = unit.getSourceFile().toUri();
    if (root != null && "file".equals(uri.getScheme())) {
      return root.relativize(Path.of(uri)).toString().replace('\\', '/');
    }
    return uri.getPath().substring(1);
  }

  long start(TreePath path) {
    return trees.getSourcePositions().getStartPosition(path.getCompilationUnit(), path.getLeaf());
  }

  Element element(TreePath path) {
    return trees.getElement(path);
  }

  static TreePath child(TreePath parent, Tree tree) {
    return new TreePath(parent, tree);
  }

  /** The type that declares an element, or the element itself when it is a type. */
  static TypeElement typeOf(Element element) {
    Element e = element;
    while (e != null && !(e instanceof TypeElement)) {
      e = e.getEnclosingElement();
    }
    return (TypeElement) e;
  }

  static String typeName(Element element) {
    TypeElement type = typeOf(element);
    return type == null ? "" : type.getQualifiedName().toString();
  }

  /** The outermost class of an element, so a nested or anonymous class counts as its file's. */
  static String topLevelName(Element element) {
    TypeElement top = null;
    for (Element e = element; e != null; e = e.getEnclosingElement()) {
      if (e instanceof TypeElement type) {
        top = type;
      }
    }
    return top == null ? "" : top.getQualifiedName().toString();
  }

  /** {@code Type#member}, the key the allowlists use. */
  static String key(Element element) {
    return typeName(element) + "#" + element.getSimpleName();
  }

  /** True when the type, an array's element type included, is the named type or a subtype. */
  boolean isA(TypeMirror type, String qualifiedName) {
    if (type == null) {
      return false;
    }
    TypeMirror t = type;
    while (t.getKind() == TypeKind.ARRAY) {
      t = ((javax.lang.model.type.ArrayType) t).getComponentType();
    }
    if (t.getKind() != TypeKind.DECLARED && t.getKind() != TypeKind.TYPEVAR) {
      return false;
    }
    TypeElement named = elements.getTypeElement(qualifiedName);
    return named != null && types.isSubtype(types.erasure(t), types.erasure(named.asType()));
  }

  /** True when the member is declared in, or inherited from, the named type. */
  boolean memberOf(Element member, String qualifiedName) {
    TypeElement owner = typeOf(member);
    return owner != null && isA(owner.asType(), qualifiedName);
  }

  /** The method or constructor a tree is in; null in a field initializer. */
  ExecutableElement enclosingMethod(TreePath path) {
    for (TreePath p = path; p != null; p = p.getParentPath()) {
      if (p.getLeaf() instanceof MethodTree) {
        return (ExecutableElement) trees.getElement(p);
      }
      if (p.getLeaf() instanceof ClassTree) {
        return null;
      }
    }
    return null;
  }

  /** The class a tree is in, anonymous classes included. */
  TypeElement enclosingClass(TreePath path) {
    for (TreePath p = path; p != null; p = p.getParentPath()) {
      if (p.getLeaf() instanceof ClassTree) {
        return (TypeElement) trees.getElement(p);
      }
    }
    return null;
  }

  /** The {@code Type#method} a tree is in, or {@code Type#<init>} in a field initializer. */
  String enclosingKey(TreePath path) {
    ExecutableElement method = enclosingMethod(path);
    return method != null ? key(method) : typeName(enclosingClass(path)) + "#<init>";
  }

  /** The receiver of a call such as {@code a.b()}, or null for {@code b()}. */
  static TreePath receiver(TreePath invocation) {
    if (invocation.getLeaf() instanceof MethodInvocationTree call
        && call.getMethodSelect() instanceof MemberSelectTree select) {
      return child(child(invocation, select), select.getExpression());
    }
    return null;
  }

  /** The argument paths of a call or {@code new}. */
  static List<TreePath> arguments(TreePath invocation) {
    List<? extends ExpressionTree> args =
        invocation.getLeaf() instanceof MethodInvocationTree call
            ? call.getArguments()
            : ((NewClassTree) invocation.getLeaf()).getArguments();
    List<TreePath> paths = new ArrayList<>();
    for (ExpressionTree arg : args) {
      paths.add(child(invocation, arg));
    }
    return paths;
  }

  /** The operands of a left-nested {@code a + b + c}, in order; one operand when it is no sum. */
  static List<TreePath> sumOperands(TreePath expression) {
    TreePath p = unparenthesized(expression);
    if (p.getLeaf().getKind() != Tree.Kind.PLUS) {
      return new ArrayList<>(List.of(p));
    }
    BinaryTree sum = (BinaryTree) p.getLeaf();
    List<TreePath> operands = sumOperands(child(p, sum.getLeftOperand()));
    operands.add(child(p, sum.getRightOperand()));
    return operands;
  }

  static TreePath unparenthesized(TreePath path) {
    TreePath p = path;
    while (p.getLeaf() instanceof ParenthesizedTree paren) {
      p = child(p, paren.getExpression());
    }
    return p;
  }

  // ---------------------------------------------------------------- constants

  /**
   * The compile-time constant value of an expression (JLS 15.29), or null. Literals, constant
   * variables ({@link VariableElement#getConstantValue()}, already folded by the compiler),
   * parentheses, casts to a primitive type or {@code String}, {@code +} and the conditional
   * operator are folded here; any other constant form returns null, so a guard treats it as not
   * fixed and fails rather than passes. No compiler-internal class is used.
   */
  Object constant(TreePath path) {
    Tree tree = path.getLeaf();
    switch (tree.getKind()) {
      case STRING_LITERAL,
          INT_LITERAL,
          LONG_LITERAL,
          CHAR_LITERAL,
          BOOLEAN_LITERAL,
          FLOAT_LITERAL,
          DOUBLE_LITERAL -> {
        return ((LiteralTree) tree).getValue();
      }
      case PARENTHESIZED -> {
        return constant(child(path, ((ParenthesizedTree) tree).getExpression()));
      }
      case IDENTIFIER, MEMBER_SELECT -> {
        return trees.getElement(path) instanceof VariableElement v ? v.getConstantValue() : null;
      }
      case PLUS -> {
        BinaryTree sum = (BinaryTree) tree;
        Object left = constant(child(path, sum.getLeftOperand()));
        Object right = left == null ? null : constant(child(path, sum.getRightOperand()));
        return right == null ? null : plus(left, right);
      }
      case TYPE_CAST -> {
        TypeCastTree cast = (TypeCastTree) tree;
        Object value = constant(child(path, cast.getExpression()));
        return value == null ? null : cast(value, trees.getTypeMirror(path));
      }
      case CONDITIONAL_EXPRESSION -> {
        ConditionalExpressionTree c = (ConditionalExpressionTree) tree;
        Object condition = constant(child(path, c.getCondition()));
        if (!(condition instanceof Boolean b)) {
          return null;
        }
        Object chosen = constant(child(path, b ? c.getTrueExpression() : c.getFalseExpression()));
        Object other = constant(child(path, b ? c.getFalseExpression() : c.getTrueExpression()));
        return other == null ? null : chosen;
      }
      default -> {
        return null;
      }
    }
  }

  /**
   * Every constant string expression that is not part of a larger constant, imports left out: a
   * literal, a constant variable's use, or a folded sum such as {@code "http" + "://x"}.
   */
  List<TreePath> constantStrings() {
    if (constantStrings == null) {
      List<TreePath> found = new ArrayList<>();
      TreePathScanner<Void, Void> scanner =
          new TreePathScanner<>() {
            @Override
            public Void scan(Tree tree, Void unused) {
              if (tree instanceof ExpressionTree && getCurrentPath() != null) {
                TreePath path = child(getCurrentPath(), tree);
                if (constant(path) instanceof String) {
                  found.add(path);
                  return null;
                }
              }
              return super.scan(tree, unused);
            }

            @Override
            public Void visitImport(ImportTree node, Void unused) {
              return null;
            }
          };
      for (CompilationUnitTree unit : units) {
        scanner.scan(new TreePath(unit), null);
      }
      constantStrings = found;
    }
    return constantStrings;
  }

  /** The constant as a string, or null when it is not a constant string. */
  String constantString(TreePath path) {
    return constant(path) instanceof String s ? s : null;
  }

  private static Object plus(Object left, Object right) {
    if (left instanceof String || right instanceof String) {
      return String.valueOf(left) + right;
    }
    if (left instanceof Boolean || right instanceof Boolean) {
      return null;
    }
    Number a = left instanceof Character c ? Integer.valueOf(c) : (Number) left;
    Number b = right instanceof Character c ? Integer.valueOf(c) : (Number) right;
    if (a instanceof Double || b instanceof Double) {
      return a.doubleValue() + b.doubleValue();
    }
    if (a instanceof Float || b instanceof Float) {
      return a.floatValue() + b.floatValue();
    }
    if (a instanceof Long || b instanceof Long) {
      return a.longValue() + b.longValue();
    }
    return a.intValue() + b.intValue();
  }

  private static Object cast(Object value, TypeMirror target) {
    if (target.getKind() == TypeKind.DECLARED) {
      return value instanceof String ? value : null;
    }
    if (value instanceof Boolean) {
      return target.getKind() == TypeKind.BOOLEAN ? value : null;
    }
    Number n = value instanceof Character c ? Integer.valueOf(c) : (Number) value;
    return switch (target.getKind()) {
      case CHAR -> (char) n.intValue();
      case BYTE -> n.byteValue();
      case SHORT -> n.shortValue();
      case INT -> n.intValue();
      case LONG -> n.longValue();
      case FLOAT -> n.floatValue();
      case DOUBLE -> n.doubleValue();
      default -> null;
    };
  }

  // ---------------------------------------------------------------- the index

  /** Every value given to a variable: initializers and assignments; {@code +=} and {@code ++}. */
  List<TreePath> values(Element variable) {
    return values.getOrDefault(variable, List.of());
  }

  /** Every call of a method or constructor in this compilation, {@code this(...)} included. */
  List<TreePath> calls(ExecutableElement method) {
    return calls.getOrDefault(method, List.of());
  }

  /** True when a method reference names the method, so its callers cannot be seen. */
  boolean isReferenced(ExecutableElement method) {
    return referenced.contains(method);
  }

  /** The declaration of a method of this compilation, or null. */
  TreePath declaration(ExecutableElement method) {
    return methods.get(method);
  }

  boolean declares(TypeElement type) {
    return declared.contains(type);
  }

  /**
   * The methods of other types this one overrides. A method that overrides one declared outside
   * this compilation can be called by code the guards do not see.
   */
  List<ExecutableElement> overridden(ExecutableElement method) {
    List<ExecutableElement> found = new ArrayList<>();
    TypeElement owner = typeOf(method);
    if (owner == null || method.getKind() != ElementKind.METHOD) {
      return found;
    }
    Deque<TypeMirror> pending = new ArrayDeque<>(types.directSupertypes(owner.asType()));
    Set<String> seen = new HashSet<>();
    while (!pending.isEmpty()) {
      TypeMirror next = pending.pop();
      if (!(types.asElement(next) instanceof TypeElement type)
          || !seen.add(type.getQualifiedName().toString())) {
        continue;
      }
      for (Element member : type.getEnclosedElements()) {
        if (member instanceof ExecutableElement candidate
            && candidate.getSimpleName().equals(method.getSimpleName())
            && elements.overrides(method, candidate, owner)) {
          found.add(candidate);
        }
      }
      pending.addAll(types.directSupertypes(next));
    }
    return found;
  }

  /** The expressions a method of this compilation returns, outside lambdas and inner classes. */
  List<TreePath> returns(ExecutableElement method) {
    TreePath declaration = methods.get(method);
    List<TreePath> found = new ArrayList<>();
    if (declaration == null || ((MethodTree) declaration.getLeaf()).getBody() == null) {
      return found;
    }
    new TreePathScanner<Void, Void>() {
      @Override
      public Void visitReturn(ReturnTree node, Void unused) {
        if (node.getExpression() != null) {
          found.add(child(getCurrentPath(), node.getExpression()));
        }
        return super.visitReturn(node, unused);
      }

      @Override
      public Void visitLambdaExpression(LambdaExpressionTree node, Void unused) {
        return null;
      }

      @Override
      public Void visitClass(ClassTree node, Void unused) {
        return null;
      }
    }.scan(child(declaration, ((MethodTree) declaration.getLeaf()).getBody()), null);
    return found;
  }

  private static <K> void add(Map<K, List<TreePath>> map, K key, TreePath value) {
    if (key != null) {
      map.computeIfAbsent(key, k -> new ArrayList<>()).add(value);
    }
  }

  private final class Indexer extends TreePathScanner<Void, Void> {

    @Override
    public Void visitClass(ClassTree node, Void unused) {
      if (trees.getElement(getCurrentPath()) instanceof TypeElement type) {
        declared.add(type);
      }
      return super.visitClass(node, unused);
    }

    @Override
    public Void visitMethod(MethodTree node, Void unused) {
      if (trees.getElement(getCurrentPath()) instanceof ExecutableElement method) {
        methods.put(method, getCurrentPath());
      }
      return super.visitMethod(node, unused);
    }

    @Override
    public Void visitVariable(VariableTree node, Void unused) {
      if (node.getInitializer() != null) {
        add(
            values,
            trees.getElement(getCurrentPath()),
            child(getCurrentPath(), node.getInitializer()));
      }
      return super.visitVariable(node, unused);
    }

    @Override
    public Void visitAssignment(AssignmentTree node, Void unused) {
      add(
          values,
          trees.getElement(child(getCurrentPath(), node.getVariable())),
          child(getCurrentPath(), node.getExpression()));
      return super.visitAssignment(node, unused);
    }

    @Override
    public Void visitCompoundAssignment(CompoundAssignmentTree node, Void unused) {
      add(values, trees.getElement(child(getCurrentPath(), node.getVariable())), getCurrentPath());
      return super.visitCompoundAssignment(node, unused);
    }

    @Override
    public Void visitUnary(UnaryTree node, Void unused) {
      switch (node.getKind()) {
        case PREFIX_INCREMENT, PREFIX_DECREMENT, POSTFIX_INCREMENT, POSTFIX_DECREMENT ->
            add(
                values,
                trees.getElement(child(getCurrentPath(), node.getExpression())),
                getCurrentPath());
        default -> {}
      }
      return super.visitUnary(node, unused);
    }

    @Override
    public Void visitMethodInvocation(MethodInvocationTree node, Void unused) {
      if (trees.getElement(getCurrentPath()) instanceof ExecutableElement method) {
        add(calls, method, getCurrentPath());
      }
      return super.visitMethodInvocation(node, unused);
    }

    @Override
    public Void visitNewClass(NewClassTree node, Void unused) {
      if (trees.getElement(getCurrentPath()) instanceof ExecutableElement constructor) {
        add(calls, constructor, getCurrentPath());
      }
      return super.visitNewClass(node, unused);
    }

    @Override
    public Void visitMemberReference(MemberReferenceTree node, Void unused) {
      if (trees.getElement(getCurrentPath()) instanceof ExecutableElement method) {
        referenced.add(method);
      }
      return super.visitMemberReference(node, unused);
    }
  }

  // ---------------------------------------------------------------- value flow

  /**
   * Whether every value that can reach an expression has a property. Parentheses, casts and both
   * branches of {@code ?:} are looked through; a variable holds when every value it is given holds;
   * a method parameter holds when the argument of every call in this compilation holds, and fails
   * when the method has no visible call, is used through a method reference, or overrides a method
   * declared outside this compilation. A loop of variables fails. Any other expression is judged by
   * {@link #leaf}.
   */
  abstract static class ValueFlow {

    final JavaAnalysis a;
    private final Deque<Element> inProgress = new ArrayDeque<>();

    ValueFlow(JavaAnalysis analysis) {
      this.a = analysis;
    }

    abstract boolean leaf(TreePath expression);

    /** A variable accepted as it is, whatever its values. */
    boolean accepted(VariableElement variable) {
      return false;
    }

    final boolean holds(TreePath expression) {
      TreePath p = unparenthesized(expression);
      Tree tree = p.getLeaf();
      if (tree instanceof TypeCastTree cast) {
        return holds(child(p, cast.getExpression()));
      }
      if (tree instanceof ConditionalExpressionTree c) {
        return holds(child(p, c.getTrueExpression())) && holds(child(p, c.getFalseExpression()));
      }
      if ((tree.getKind() == Tree.Kind.IDENTIFIER || tree.getKind() == Tree.Kind.MEMBER_SELECT)
          && a.element(p) instanceof VariableElement variable) {
        return variable(variable);
      }
      return leaf(p);
    }

    final boolean variable(VariableElement variable) {
      if (accepted(variable)) {
        return true;
      }
      if (inProgress.contains(variable)) {
        return false;
      }
      inProgress.push(variable);
      try {
        if (variable.getKind() == ElementKind.PARAMETER) {
          return parameter(variable);
        }
        List<TreePath> given = a.values(variable);
        return !given.isEmpty() && given.stream().allMatch(this::holds);
      } finally {
        inProgress.pop();
      }
    }

    private boolean parameter(VariableElement parameter) {
      if (!(parameter.getEnclosingElement() instanceof ExecutableElement method)) {
        return false;
      }
      int index = method.getParameters().indexOf(parameter);
      if (index < 0 || a.isReferenced(method)) {
        return false;
      }
      List<TreePath> callers = new ArrayList<>(a.calls(method));
      for (ExecutableElement overridden : a.overridden(method)) {
        if (!a.declares(typeOf(overridden)) || a.isReferenced(overridden)) {
          return false;
        }
        callers.addAll(a.calls(overridden));
      }
      if (callers.isEmpty()) {
        return false;
      }
      for (TreePath call : callers) {
        List<TreePath> args = arguments(call);
        if (index >= args.size() || !holds(args.get(index))) {
          return false;
        }
      }
      return true;
    }

    /** True when the method is declared here and every expression it returns holds. */
    final boolean everyReturnHolds(ExecutableElement method) {
      if (inProgress.contains(method)) {
        return false;
      }
      List<TreePath> returned = a.returns(method);
      if (returned.isEmpty()) {
        return false;
      }
      inProgress.push(method);
      try {
        return returned.stream().allMatch(this::holds);
      } finally {
        inProgress.pop();
      }
    }
  }

  static boolean isStaticFinalField(VariableElement v) {
    return v.getKind() == ElementKind.FIELD
        && v.getModifiers().contains(Modifier.STATIC)
        && v.getModifiers().contains(Modifier.FINAL);
  }

  // ---------------------------------------------------------------- file objects

  private static final class InMemorySource extends SimpleJavaFileObject {
    private final String code;

    InMemorySource(String name, String code) {
      super(URI.create("string:///" + name + ".java"), Kind.SOURCE);
      this.code = code;
    }

    @Override
    public CharSequence getCharContent(boolean ignoreEncodingErrors) {
      return code;
    }
  }

  /** Class output goes nowhere; with {@code analyze()} only, none is asked for anyway. */
  private static final class Discarding extends ForwardingJavaFileManager<JavaFileManager> {
    Discarding(JavaFileManager manager) {
      super(manager);
    }

    @Override
    public JavaFileObject getJavaFileForOutput(
        Location location, String className, JavaFileObject.Kind kind, FileObject sibling) {
      return new SimpleJavaFileObject(
          URI.create("discarded:///" + className.replace('.', '/') + kind.extension), kind) {
        @Override
        public OutputStream openOutputStream() {
          return OutputStream.nullOutputStream();
        }
      };
    }
  }
}
