package autoppt.app.guard;

import static autoppt.app.guard.JavaAnalysis.arguments;
import static autoppt.app.guard.JavaAnalysis.key;
import static autoppt.app.guard.JavaAnalysis.receiver;
import static autoppt.app.guard.JavaAnalysis.topLevelName;
import static autoppt.app.guard.JavaAnalysis.typeName;

import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.MemberReferenceTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.NewClassTree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;

/**
 * Time limits (NFR2.10, performance-design D2; review R9-01): every limit production sets comes
 * from {@code TimeLimits}, and nothing reads a property, variable or file to change one.
 *
 * <ul>
 *   <li>Every argument a {@link #LIMIT_APIS limit-setting API} takes as its limit must come from a
 *       {@code TimeLimits} accessor: the call itself, a conversion of it ({@code toMillis()},
 *       {@code Duration.ofMillis(...)}, a cast), or a variable, field or parameter every value of
 *       which does (a parameter through every call of its method in production). The only other
 *       values are the {@link #FIXED_WAITS} constants, the {@link #LIMIT_FROM_LIBRARY} parameters
 *       and a constant zero ("do not wait").
 *   <li>The same holds for every other call of a timed overload (review N9-01): a method or
 *       constructor with a {@code Duration} parameter (that argument is the limit) or a {@code
 *       TimeUnit} parameter (the number before it is the limit), such as {@code invokeAll}, {@code
 *       invokeAny}, {@code poll} or {@code schedule}, unless it is one of the {@link #NOT_A_WAIT}
 *       methods, which take a duration as data. {@link #LIMIT_APIS} adds the limits given in plain
 *       milliseconds, with no such parameter.
 *   <li>A method (its lambdas included) that both reads outside input (a property, a variable, a
 *       file, {@code Properties}, a resource or preferences) and sets a limit fails.
 *   <li>Only {@code TimeLimits} builds a {@code TimeLimits}, it reads no outside input, and no
 *       production code uses the test fixtures ({@code TestTimeLimits.scaled}).
 *   <li>No duration is parsed from text, no setting with a time word in its name is read, a
 *       setting's name is always a constant, and no constant names a time-limit setting.
 * </ul>
 */
final class TimeLimitRules {

  static final String TIME_LIMITS = "autoppt.core.time.TimeLimits";
  static final String APP_DATA_LOCATION = "autoppt.core.files.AppDataLocation";
  private static final String DURATION = "java.time.Duration";

  /** A method that sets a time limit, and which of its arguments are the limit. */
  record LimitApi(String owner, String name, int arity, List<Integer> limits) {}

  static final List<LimitApi> LIMIT_APIS =
      List.of(
          new LimitApi("java.net.http.HttpRequest.Builder", "timeout", 1, List.of(0)),
          new LimitApi("java.net.http.HttpClient.Builder", "connectTimeout", 1, List.of(0)),
          new LimitApi("autoppt.core.time.CallDeadline", "run", 3, List.of(0)),
          new LimitApi("autoppt.core.time.CallDeadline", "run", 4, List.of(0, 1)),
          new LimitApi(
              "com.google.api.client.http.LowLevelHttpRequest", "setTimeout", 2, List.of(0, 1)),
          new LimitApi(
              "com.google.api.client.http.HttpRequest", "setConnectTimeout", 1, List.of(0)),
          new LimitApi("com.google.api.client.http.HttpRequest", "setReadTimeout", 1, List.of(0)),
          new LimitApi("com.google.api.client.http.HttpRequest", "setWriteTimeout", 1, List.of(0)),
          new LimitApi("java.util.concurrent.Future", "get", 2, List.of(0)),
          new LimitApi("java.util.concurrent.CompletableFuture", "orTimeout", 2, List.of(0)),
          new LimitApi(
              "java.util.concurrent.CompletableFuture", "completeOnTimeout", 3, List.of(1)),
          new LimitApi("java.util.concurrent.CountDownLatch", "await", 2, List.of(0)),
          new LimitApi("java.util.concurrent.ExecutorService", "awaitTermination", 2, List.of(0)),
          new LimitApi("java.util.concurrent.locks.Lock", "tryLock", 2, List.of(0)),
          new LimitApi("java.util.concurrent.locks.Condition", "await", 2, List.of(0)),
          new LimitApi("java.util.concurrent.locks.Condition", "awaitNanos", 1, List.of(0)),
          new LimitApi("java.util.concurrent.Semaphore", "tryAcquire", 2, List.of(0)),
          new LimitApi("java.util.concurrent.Semaphore", "tryAcquire", 3, List.of(1)),
          new LimitApi("java.util.concurrent.BlockingQueue", "poll", 2, List.of(0)),
          new LimitApi("java.util.concurrent.BlockingQueue", "offer", 3, List.of(1)),
          new LimitApi("java.lang.Thread", "join", 1, List.of(0)),
          new LimitApi("java.lang.Thread", "join", 2, List.of(0)),
          new LimitApi("java.lang.Object", "wait", 1, List.of(0)),
          new LimitApi("java.util.concurrent.TimeUnit", "timedWait", 2, List.of(1)),
          new LimitApi("java.util.concurrent.TimeUnit", "timedJoin", 2, List.of(1)),
          new LimitApi("java.lang.Process", "waitFor", 2, List.of(0)),
          new LimitApi("java.net.Socket", "setSoTimeout", 1, List.of(0)),
          new LimitApi("java.net.Socket", "connect", 2, List.of(1)),
          new LimitApi("java.net.ServerSocket", "setSoTimeout", 1, List.of(0)),
          new LimitApi("java.net.URLConnection", "setConnectTimeout", 1, List.of(0)),
          new LimitApi("java.net.URLConnection", "setReadTimeout", 1, List.of(0)),
          new LimitApi("com.sun.net.httpserver.HttpServer", "stop", 1, List.of(0)));

  /**
   * Fixed waits that are not limits of contract C1, so they are not in {@code TimeLimits}. Each
   * must stay a {@code static final} literal (a number, or {@code Duration.ofX(<number>)}).
   */
  static final Map<String, String> FIXED_WAITS =
      Map.of(
          "autoppt.google.LoopbackReceiver#DONE_GRACE",
          "the 1 s the sign-in waits for the browser to load /done after the callback; the"
              + " sign-in's own limit is TimeLimits.signIn (security-design S4, review R6-06)",
          "autoppt.google.JdkHttpTransport#CONNECT_TIMEOUT",
          "the TCP connect wait inside the Google transport; every Google call is bounded by"
              + " TimeLimits.googleCall through CallDeadline (performance-design D2)",
          "autoppt.core.time.CallDeadline#GRACE",
          "how long a caller waits, after the limit has already passed, for a cancelled call's"
              + " thread to stop; the caller still returns TimedOut (review R7-04)",
          "autoppt.core.files.WindowsPermissions#PROCESS_LIMIT_SECONDS",
          "the wait for the local icacls tool that sets owner-only file rights; no network call");

  /**
   * Parameters the Google client library fills with the limits {@code GoogleClients} sets on each
   * request ({@code setConnectTimeout}/{@code setReadTimeout}, checked here to come from {@code
   * TimeLimits.googleCall}); the library's own call of {@code setTimeout} is not in production.
   */
  static final Map<String, String> LIMIT_FROM_LIBRARY =
      Map.of(
          "autoppt.google.JdkLowLevelRequest#setTimeout(connectTimeout)",
          "HttpRequest's connect timeout, set by GoogleClients from TimeLimits.googleCall",
          "autoppt.google.JdkLowLevelRequest#setTimeout(readTimeout)",
          "HttpRequest's read timeout, set by GoogleClients from TimeLimits.googleCall");

  /** Methods that may both read outside input and set a limit; none. */
  static final Map<String, String> MAY_READ_AND_SET_A_LIMIT = Map.of();

  private static final Pattern TIME_WORD =
      Pattern.compile(
          "(?i)time|limit|deadline|wait|delay|second|millis|minute|duration|retr(?:y|ies)|pace");
  private static final Pattern TIME_SETTING_TEXT =
      Pattern.compile("(?i)time[-_. ]?(?:out|limit)|deadline");
  private static final Set<String> SETTING_READS =
      Set.of(
          "java.lang.System#getProperty",
          "java.lang.System#getenv",
          "java.lang.Integer#getInteger",
          "java.lang.Long#getLong",
          "java.lang.Boolean#getBoolean");

  private TimeLimitRules() {}

  /**
   * Methods and constructors that take a {@code Duration} or {@code TimeUnit} as data, not as a
   * wait, so {@link #timedLimits} leaves them out (review N9-01). A key is a package ({@code
   * pkg.}), a type, or a {@code Type#member} ({@code <init>} for a constructor).
   */
  static final Map<String, String> NOT_A_WAIT =
      Map.ofEntries(
          Map.entry(
              "java.time.",
              "Duration, Instant, Clock and the other java.time types only compute with a duration"
                  + " (plus, minus, compareTo, ofX, Clock.offset); they wait for nothing"),
          Map.entry(
              "java.util.concurrent.TimeUnit#convert",
              "converts a duration from one unit to another; it waits for nothing"),
          Map.entry(
              "java.lang.Thread#sleep",
              "pacing and retry sleeps are by design not limits (performance-design D2)"),
          Map.entry(
              "autoppt.core.time.Sleeper#sleep",
              "the retry back-off and write pacing sleep; by design not limits"
                  + " (performance-design D2)"),
          Map.entry(
              "autoppt.core.time.RetryPolicy#pause",
              "the retry back-off, passed straight to Sleeper.sleep; not a limit"),
          Map.entry(
              "autoppt.core.time.WritePacer#pause",
              "the write pacing wait, passed straight to Sleeper.sleep; not a limit"),
          Map.entry(
              "autoppt.core.ports.PortFailure#<init>",
              "the wait the service asked for (Retry-After), kept as data on the failure"),
          Map.entry(
              "autoppt.core.ports.PortFailure#rateLimited",
              "the wait the service asked for (Retry-After), kept as data on the failure"),
          Map.entry(
              "autoppt.core.startup.Startup#timed",
              "a start-up step's budget, measured and logged after the step; nothing waits on it"),
          Map.entry(
              "autoppt.core.startup.Startup#timedCall",
              "a start-up step's budget, measured and logged after the step; nothing waits on it"),
          Map.entry(
              "autoppt.core.startup.Startup#record",
              "records a start-up step's time against its budget; nothing waits on it"),
          Map.entry(
              "autoppt.core.startup.StepTiming#<init>",
              "a start-up step's measured time and budget, kept as data for the log"),
          Map.entry(
              TIME_LIMITS,
              "TimeLimits itself: its constructor takes the limits it holds, and only TimeLimits"
                  + " builds one (checked above)"));

  private static final String TIME_UNIT = "java.util.concurrent.TimeUnit";

  /** Why a timed method is not a wait, or null when it is one. */
  static String notAWait(ExecutableElement method) {
    String owner = typeName(method);
    String member =
        method.getKind() == ElementKind.CONSTRUCTOR ? "<init>" : method.getSimpleName().toString();
    for (Map.Entry<String, String> entry : NOT_A_WAIT.entrySet()) {
      String k = entry.getKey();
      if (k.equals(owner)
          || k.equals(owner + "#" + member)
          || k.endsWith(".") && owner.startsWith(k)) {
        return entry.getValue();
      }
    }
    return null;
  }

  /**
   * The limit arguments of a timed overload (review N9-01): every {@code Duration} parameter, and
   * the number before every {@code TimeUnit} parameter. Empty for a method with neither, and for
   * the {@link #NOT_A_WAIT} methods.
   */
  static List<Integer> timedLimits(JavaAnalysis a, ExecutableElement method) {
    List<Integer> found = new ArrayList<>();
    if (notAWait(method) != null) {
      return found;
    }
    List<? extends VariableElement> parameters = method.getParameters();
    for (int i = 0; i < parameters.size(); i++) {
      TypeMirror type = parameters.get(i).asType();
      if (a.isA(type, DURATION)) {
        found.add(i);
      } else if (a.isA(type, TIME_UNIT)
          && i > 0
          && (parameters.get(i - 1).asType().getKind() == TypeKind.LONG
              || parameters.get(i - 1).asType().getKind() == TypeKind.INT)) {
        found.add(i - 1);
      }
    }
    return found;
  }

  /** The limit-setting API a call is, or null. */
  static LimitApi limitApi(JavaAnalysis a, ExecutableElement method) {
    for (LimitApi api : LIMIT_APIS) {
      if (method.getSimpleName().contentEquals(api.name())
          && method.getParameters().size() == api.arity()
          && a.memberOf(method, api.owner())) {
        return api;
      }
    }
    return null;
  }

  /** What outside input a call reads, or null when it reads none. */
  static String externalRead(ExecutableElement method) {
    String owner = typeName(method);
    String name = method.getSimpleName().toString();
    if (SETTING_READS.contains(owner + "#" + name)
        || owner.equals("java.lang.System") && name.equals("getProperties")) {
      return owner + "." + name;
    }
    if (owner.equals("java.nio.file.Files")
        || owner.equals("java.util.Properties")
        || owner.startsWith("java.util.prefs.")) {
      return owner + "." + name;
    }
    if ((owner.equals("java.lang.Class")
            || owner.equals("java.lang.ClassLoader")
            || owner.equals("java.lang.Module"))
        && name.contains("Resource")) {
      return owner + "." + name;
    }
    if (owner.equals("java.util.ResourceBundle") && name.equals("getBundle")) {
      return owner + "." + name;
    }
    if (method.getKind() == ElementKind.CONSTRUCTOR
        && Set.of("java.io.FileInputStream", "java.io.FileReader", "java.io.RandomAccessFile")
            .contains(owner)) {
      return "new " + owner;
    }
    return null;
  }

  static List<String> violations(JavaAnalysis a) {
    Set<String> found = new LinkedHashSet<>();
    FromTimeLimits fromTimeLimits = new FromTimeLimits(a);
    Map<String, List<String>> reads = new LinkedHashMap<>();
    Map<String, List<String>> limits = new LinkedHashMap<>();
    a.scan(
        new TreePathScanner<>() {
          @Override
          public Void visitMethodInvocation(MethodInvocationTree node, Void unused) {
            call(getCurrentPath());
            return super.visitMethodInvocation(node, unused);
          }

          @Override
          public Void visitNewClass(NewClassTree node, Void unused) {
            call(getCurrentPath());
            return super.visitNewClass(node, unused);
          }

          @Override
          public Void visitMemberReference(MemberReferenceTree node, Void unused) {
            if (a.element(getCurrentPath()) instanceof ExecutableElement m
                && m.getKind() == ElementKind.CONSTRUCTOR
                && typeName(m).equals(TIME_LIMITS)
                && !inTimeLimits(getCurrentPath())) {
              found.add(
                  a.where(getCurrentPath()) + ": builds its own TimeLimits (TimeLimits::new)");
            }
            return super.visitMemberReference(node, unused);
          }

          @Override
          public Void visitIdentifier(IdentifierTree node, Void unused) {
            fixture(getCurrentPath());
            return super.visitIdentifier(node, unused);
          }

          @Override
          public Void visitMemberSelect(MemberSelectTree node, Void unused) {
            fixture(getCurrentPath());
            return super.visitMemberSelect(node, unused);
          }

          private void fixture(TreePath path) {
            Element e = a.element(path);
            if (e != null && topLevelName(e).startsWith("autoppt.core.testing.")) {
              found.add(
                  a.where(path)
                      + ": uses the test fixtures ("
                      + topLevelName(e)
                      + "), such as the scaled TestTimeLimits");
            }
          }

          private void call(TreePath path) {
            if (!(a.element(path) instanceof ExecutableElement m)) {
              return;
            }
            String where = a.where(path);
            if (m.getKind() == ElementKind.CONSTRUCTOR
                && typeName(m).equals(TIME_LIMITS)
                && !inTimeLimits(path)) {
              found.add(where + ": builds its own TimeLimits instead of TimeLimits.standard()");
            }
            if (typeName(m).equals(DURATION) && m.getSimpleName().contentEquals("parse")) {
              found.add(where + ": reads a duration from text (Duration.parse)");
            }
            settingRead(a, path, m, found);
            String read = externalRead(m);
            if (read != null) {
              reads.computeIfAbsent(a.enclosingKey(path), k -> new ArrayList<>()).add(read);
              if (inTimeLimits(path)) {
                found.add(where + ": TimeLimits reads outside input: " + read);
              }
            }
            LimitApi api = limitApi(a, m);
            List<Integer> limitArguments = api != null ? api.limits() : timedLimits(a, m);
            if (limitArguments.isEmpty()) {
              return;
            }
            limits.computeIfAbsent(a.enclosingKey(path), k -> new ArrayList<>()).add(where);
            List<TreePath> args = arguments(path);
            for (int index : limitArguments) {
              if (index < args.size() && !fromTimeLimits.holds(args.get(index))) {
                found.add(
                    a.where(args.get(index))
                        + ": a time limit that does not come from TimeLimits, given to "
                        + key(m));
              }
            }
          }

          private boolean inTimeLimits(TreePath path) {
            return topLevelName(a.enclosingClass(path)).equals(TIME_LIMITS);
          }
        });
    limits.forEach(
        (method, sites) -> {
          if (reads.containsKey(method) && !MAY_READ_AND_SET_A_LIMIT.containsKey(method)) {
            found.add(
                sites.get(0)
                    + ": "
                    + method
                    + " reads outside input ("
                    + String.join(", ", reads.get(method))
                    + ") and sets a time limit");
          }
        });
    for (TreePath constant : a.constantStrings()) {
      String text = a.constantString(constant);
      if (TIME_SETTING_TEXT.matcher(text).find()) {
        found.add(a.where(constant) + ": names a time-limit setting: " + text);
      }
    }
    return new ArrayList<>(found);
  }

  private static void settingRead(
      JavaAnalysis a, TreePath path, ExecutableElement m, Set<String> found) {
    String read = typeName(m) + "#" + m.getSimpleName();
    if (read.equals("java.lang.System#getProperties")) {
      found.add(a.where(path) + ": reads every property at once");
      return;
    }
    if (!SETTING_READS.contains(read)) {
      return;
    }
    List<TreePath> args = arguments(path);
    if (args.isEmpty()) {
      if (!a.enclosingKey(path).equals(APP_DATA_LOCATION + "#forThisSystem")) {
        found.add(a.where(path) + ": reads every variable at once");
      }
      return;
    }
    String name = a.constantString(args.get(0));
    if (name == null) {
      found.add(a.where(path) + ": reads a setting whose name is not a constant");
    } else if (TIME_WORD.matcher(name).find()) {
      found.add(a.where(path) + ": reads a time setting: " + name);
    }
  }

  /** The constant names of the properties and variables production reads. */
  static List<String> settingNames(JavaAnalysis a) {
    List<String> names = new ArrayList<>();
    a.scan(
        new TreePathScanner<>() {
          @Override
          public Void visitMethodInvocation(MethodInvocationTree node, Void unused) {
            if (a.element(getCurrentPath()) instanceof ExecutableElement m
                && SETTING_READS.contains(typeName(m) + "#" + m.getSimpleName())
                && !node.getArguments().isEmpty()) {
              String name = a.constantString(arguments(getCurrentPath()).get(0));
              if (name != null) {
                names.add(name);
              }
            }
            return super.visitMethodInvocation(node, unused);
          }
        });
    return names;
  }

  /** Every call of a limit-setting API, as {@code Type#method} of the API. */
  static List<String> limitCalls(JavaAnalysis a) {
    List<String> calls = new ArrayList<>();
    a.scan(
        new TreePathScanner<>() {
          @Override
          public Void visitMethodInvocation(MethodInvocationTree node, Void unused) {
            if (a.element(getCurrentPath()) instanceof ExecutableElement m
                && limitApi(a, m) != null) {
              calls.add(limitApi(a, m).owner() + "#" + limitApi(a, m).name());
            }
            return super.visitMethodInvocation(node, unused);
          }
        });
    return calls;
  }

  /** True when a fixed wait is still a {@code static final} number or {@code Duration.ofX(n)}. */
  static boolean isFixedLiteral(JavaAnalysis a, VariableElement v) {
    List<TreePath> given = a.values(v);
    if (!JavaAnalysis.isStaticFinalField(v) || given.size() != 1) {
      return false;
    }
    TreePath value = given.get(0);
    if (a.constant(value) instanceof Number) {
      return true;
    }
    return value.getLeaf() instanceof MethodInvocationTree
        && a.element(value) instanceof ExecutableElement m
        && typeName(m).equals(DURATION)
        && m.getModifiers().contains(Modifier.STATIC)
        && m.getSimpleName().toString().startsWith("of")
        && arguments(value).size() == 1
        && a.constant(arguments(value).get(0)) instanceof Number;
  }

  /** Values that come from a {@code TimeLimits} accessor. */
  private static final class FromTimeLimits extends JavaAnalysis.ValueFlow {

    FromTimeLimits(JavaAnalysis analysis) {
      super(analysis);
    }

    @Override
    boolean accepted(VariableElement v) {
      if (v.getKind() == ElementKind.PARAMETER
          && v.getEnclosingElement() instanceof ExecutableElement m
          && LIMIT_FROM_LIBRARY.containsKey(key(m) + "(" + v.getSimpleName() + ")")) {
        return true;
      }
      return FIXED_WAITS.containsKey(key(v)) && isFixedLiteral(a, v);
    }

    @Override
    boolean leaf(TreePath p) {
      Object constant = a.constant(p);
      if (constant instanceof Integer || constant instanceof Long) {
        return ((Number) constant).longValue() == 0;
      }
      if (!(p.getLeaf() instanceof MethodInvocationTree)
          || !(a.element(p) instanceof ExecutableElement m)) {
        return false;
      }
      boolean isStatic = m.getModifiers().contains(Modifier.STATIC);
      String name = m.getSimpleName().toString();
      if (typeName(m).equals(TIME_LIMITS)) {
        return !isStatic && a.isA(m.getReturnType(), DURATION);
      }
      if (typeName(m).equals(DURATION)) {
        List<TreePath> args = arguments(p);
        if (!isStatic && args.isEmpty() && (name.startsWith("to") || name.startsWith("get"))) {
          TreePath duration = receiver(p);
          return duration != null && holds(duration);
        }
        return isStatic && args.size() == 1 && name.startsWith("of") && holds(args.get(0));
      }
      return a.declaration(m) != null && everyReturnHolds(m);
    }
  }
}
