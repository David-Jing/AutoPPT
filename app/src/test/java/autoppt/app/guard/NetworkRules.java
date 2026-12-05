package autoppt.app.guard;

import static autoppt.app.guard.JavaAnalysis.arguments;
import static autoppt.app.guard.JavaAnalysis.key;
import static autoppt.app.guard.JavaAnalysis.receiver;
import static autoppt.app.guard.JavaAnalysis.sumOperands;
import static autoppt.app.guard.JavaAnalysis.topLevelName;
import static autoppt.app.guard.JavaAnalysis.typeName;
import static autoppt.app.guard.JavaAnalysis.unparenthesized;

import com.sun.source.tree.AssignmentTree;
import com.sun.source.tree.BlockTree;
import com.sun.source.tree.ClassTree;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.IfTree;
import com.sun.source.tree.LambdaExpressionTree;
import com.sun.source.tree.MemberReferenceTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.tree.MethodInvocationTree;
import com.sun.source.tree.MethodTree;
import com.sun.source.tree.NewClassTree;
import com.sun.source.tree.ReturnTree;
import com.sun.source.tree.StatementTree;
import com.sun.source.tree.ThrowTree;
import com.sun.source.tree.Tree;
import com.sun.source.tree.UnaryTree;
import com.sun.source.tree.VariableTree;
import com.sun.source.util.TreePath;
import com.sun.source.util.TreePathScanner;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.TypeMirror;

/**
 * HTTPS (NFR10.2), the hosts production may reach (NFR10.1, security-design S5) and the sign-in
 * loopback (NFR9.10, S4); reviews R9-02 to R9-05.
 *
 * <p>HTTPS: no certificate or host-name check is replaced (any use of a {@link #CERTIFICATE_TYPES}
 * type, by name, {@code new}, {@code implements}, a lambda or a value of that type, and the {@link
 * #CERTIFICATE_METHODS}), every folded constant address is {@code https} except the one pinned
 * loopback redirect, and every server binds the loopback address.
 *
 * <p>Hosts: every folded constant address names a {@link #NETWORK_HOSTS} host (the PPT link host
 * only in {@code SlideWriter.checkedLink}); every address built ({@code URI.create}, each {@code
 * new URI}, {@code new URL}, {@code new GenericUrl}, {@code URI.resolve(String)}) is a constant
 * with an allowed host or one of the {@link #ACCEPTED_PATTERNS}; every request target ({@code
 * HttpRequest.newBuilder(URI)}, {@code .uri(URI)}, {@code GenericUrl}, a Google client's {@code
 * setRootUrl}, {@code URL.openConnection}) comes from a fixed endpoint, so neither the loopback nor
 * the PPT link is ever requested; only {@code JdkHttpTransport.buildRequest} builds a {@code
 * JdkLowLevelRequest}, with the library's own {@code url}; and no {@code NetHttpTransport} is used.
 */
final class NetworkRules {

  /** Every host production may call, with its source. */
  static final Map<String, String> NETWORK_HOSTS =
      Map.of(
          "accounts.google.com", "Google sign-in, the consent page (NFR10.1, S4)",
          "oauth2.googleapis.com", "Google sign-in, the token endpoint (NFR10.1, S4)",
          "slides.googleapis.com", "Google Slides (NFR10.1)",
          "www.googleapis.com", "Google Drive, and the OAuth scope names (NFR10.1, S4)",
          "www.google.com", "Google connectivity probe (NFR10.1, functional-spec R5)",
          "api.esv.org", "the ESV service (NFR10.1)",
          "api.github.com", "the shared library's file service (NFR10.1)",
          "codeload.github.com", "the library archive download host (NFR10.1, S5)");

  /** The PPT link's host: opened in the browser, never called (S5 "The PPT link"). */
  static final String PPT_LINK_HOST = "docs.google.com";

  static final String PPT_LINK_PREFIX = "https://" + PPT_LINK_HOST + "/presentation/d/";
  static final String SLIDE_WRITER = "autoppt.google.SlideWriter";
  static final String LOOPBACK_RECEIVER = "autoppt.google.LoopbackReceiver";
  static final String LOOPBACK_HOST = "127.0.0.1";

  /** The records holding each adapter's fixed base addresses, built only by their production(). */
  static final Set<String> ENDPOINTS =
      Set.of(
          "autoppt.google.GoogleEndpoints",
          "autoppt.esv.EsvEndpoints",
          "autoppt.library.LibraryEndpoints");

  static final String JDK_LOW_LEVEL_REQUEST = "autoppt.google.JdkLowLevelRequest";
  static final String JDK_HTTP_TRANSPORT = "autoppt.google.JdkHttpTransport";

  /**
   * Addresses that come from a library or a server reply, with why each is safe; each reason is
   * checked (reviews N9-03, N9-04).
   */
  static final Map<String, String> DYNAMIC_ADDRESSES =
      Map.of(
          JDK_LOW_LEVEL_REQUEST + "#buildRequest",
          "URI.create(url): the Google client library's request address, built from the root"
              + " URLs GoogleClients sets (setRootUrl, checked) and GenericUrl(endpoints.token());"
              + " the private final url field is set only from the constructor's url parameter,"
              + " and only JdkHttpTransport.buildRequest, the library's override, builds a"
              + " JdkLowLevelRequest, passing its own url parameter",
          "autoppt.library.LibrarySync#redirectTarget",
          "target = from.resolve(location): the archive redirect, returned only after"
              + " if (!endpoints.isArchiveOrigin(target)) throws for the same target (S5)");

  /** The address forms accepted besides a constant with an allowed host. */
  static final List<String> ACCEPTED_PATTERNS =
      List.of(
          "an endpoint record's accessor, or its toString()",
          "URI.create(<endpoint accessor> + <constant starting with / ? or #> + ...)",
          "URI.create(sb.toString()) where sb is a local new StringBuilder(<endpoint>.toString())"
              + " used only by append and toString, the first append a constant starting with"
              + " / ? or #",
          "<endpoint accessor>.resolve(<constant relative path> + ...), the constant unable to"
              + " start a scheme or an authority",
          "SlideWriter.checkedLink: URI.create(\""
              + PPT_LINK_PREFIX
              + "\" + fileId + \"/edit\"),"
              + " never a request target",
          "LoopbackReceiver.redirectUri: URI.create(\"http://\" + host + \"/callback\"), host a"
              + " private final field set only to \"127.0.0.1:\" + server.getAddress().getPort(),"
              + " never a request target",
          "the DYNAMIC_ADDRESSES sites");

  static final Set<String> CERTIFICATE_TYPES =
      Set.of(
          "javax.net.ssl.TrustManager",
          "javax.net.ssl.HostnameVerifier",
          "javax.net.ssl.SSLContext",
          "javax.net.ssl.SSLParameters",
          "javax.net.ssl.SSLSocketFactory",
          "javax.net.ssl.SSLServerSocketFactory",
          "javax.net.ssl.SSLSocket",
          "javax.net.ssl.SSLEngine",
          "javax.net.ssl.KeyManager",
          "javax.net.ssl.HttpsURLConnection");

  static final Set<String> CERTIFICATE_METHODS =
      Set.of(
          "sslContext",
          "sslParameters",
          "setDefaultHostnameVerifier",
          "setHostnameVerifier",
          "setSSLSocketFactory",
          "setDefaultSSLSocketFactory",
          "setSslSocketFactory",
          "doNotValidateCertificate",
          "trustCertificates");

  static final Set<String> NET_HTTP_TRANSPORT =
      Set.of(
          "com.google.api.client.http.javanet.NetHttpTransport",
          "com.google.api.client.googleapis.javanet.GoogleNetHttpTransport");

  private static final Pattern ADDRESS =
      Pattern.compile("(?i)\\b([a-z][a-z0-9+.-]*)://([^/\\s\"'?#\\\\]*)");
  private static final Pattern IPV4 = Pattern.compile("\\b\\d{1,3}(?:\\.\\d{1,3}){3}\\b");

  private NetworkRules() {}

  // ---------------------------------------------------------------- HTTPS and the loopback

  static List<String> httpsViolations(JavaAnalysis a) {
    Set<String> found = new LinkedHashSet<>();
    Pinned pinned = pinned(a);
    for (TreePath constant : a.constantStrings()) {
      String text = a.constantString(constant);
      Matcher address = ADDRESS.matcher(text);
      while (address.find()) {
        if (!address.group(1).equalsIgnoreCase("https")
            && !pinned.redirects.contains(constant.getLeaf())) {
          found.add(
              a.where(constant) + ": a plain address that is not the loopback redirect: " + text);
        }
      }
      if (text.contains("disableHostnameVerification")
          || text.contains("javax.net.ssl.")
          || text.contains("jdk.internal.httpclient")) {
        found.add(a.where(constant) + ": names a certificate or host-name setting: " + text);
      }
    }
    a.scan(new TypeUse(a, CERTIFICATE_TYPES, "touches a certificate or host-name check", found));
    a.scan(
        new TreePathScanner<>() {
          @Override
          public Void visitMethodInvocation(MethodInvocationTree node, Void unused) {
            if (a.element(getCurrentPath()) instanceof ExecutableElement m
                && CERTIFICATE_METHODS.contains(m.getSimpleName().toString())
                && (a.memberOf(m, "java.net.http.HttpClient.Builder")
                    || typeName(m).startsWith("javax.net.ssl.")
                    || typeName(m).startsWith("com.google.api.client."))) {
              found.add(
                  a.where(getCurrentPath())
                      + ": touches a certificate or host-name check: "
                      + key(m));
            }
            bind(getCurrentPath());
            return super.visitMethodInvocation(node, unused);
          }

          @Override
          public Void visitNewClass(NewClassTree node, Void unused) {
            bind(getCurrentPath());
            return super.visitNewClass(node, unused);
          }

          private void bind(TreePath path) {
            String problem = serverBindProblem(a, path);
            if (problem != null) {
              found.add(a.where(path) + ": " + problem);
            }
          }
        });
    return new ArrayList<>(found);
  }

  /** Why a server is bound to something other than the loopback, or null. */
  private static String serverBindProblem(JavaAnalysis a, TreePath call) {
    if (!(a.element(call) instanceof ExecutableElement m)) {
      return null;
    }
    String name = m.getSimpleName().toString();
    List<TreePath> args = arguments(call);
    TreePath address = null;
    if (a.memberOf(m, "com.sun.net.httpserver.HttpServer")
        && (name.equals("create") || name.equals("bind"))
        && args.size() == 2) {
      address = args.get(0);
    } else if (typeName(m).equals("java.net.ServerSocket")
        && m.getKind() == ElementKind.CONSTRUCTOR
        && !args.isEmpty()) {
      if (args.size() < 3) {
        return "a server that listens on every network interface";
      }
      return isLoopbackInet(a, args.get(2)) ? null : "a server not bound to " + LOOPBACK_HOST;
    } else if ((a.memberOf(m, "java.net.ServerSocket")
            || a.memberOf(m, "java.nio.channels.NetworkChannel"))
        && name.equals("bind")
        && !args.isEmpty()) {
      address = args.get(0);
    }
    if (address == null) {
      return null;
    }
    TreePath p = unparenthesized(address);
    boolean loopback =
        p.getLeaf() instanceof NewClassTree
            && a.element(p) instanceof ExecutableElement constructor
            && typeName(constructor).equals("java.net.InetSocketAddress")
            && arguments(p).size() == 2
            && isLoopbackInet(a, arguments(p).get(0));
    return loopback ? null : "a server not bound to " + LOOPBACK_HOST;
  }

  /** {@code InetAddress.getLoopbackAddress()} or {@code InetAddress.getByName("127.0.0.1")}. */
  private static boolean isLoopbackInet(JavaAnalysis a, TreePath expression) {
    TreePath p = unparenthesized(expression);
    if (!(p.getLeaf() instanceof MethodInvocationTree)
        || !(a.element(p) instanceof ExecutableElement m)
        || !typeName(m).equals("java.net.InetAddress")) {
      return false;
    }
    List<TreePath> args = arguments(p);
    if (m.getSimpleName().contentEquals("getLoopbackAddress")) {
      return args.isEmpty();
    }
    return m.getSimpleName().contentEquals("getByName")
        && args.size() == 1
        && LOOPBACK_HOST.equals(a.constantString(args.get(0)));
  }

  // ---------------------------------------------------------------- hosts

  static List<String> hostViolations(JavaAnalysis a) {
    Set<String> found = new LinkedHashSet<>();
    Pinned pinned = pinned(a);
    for (TreePath constant : a.constantStrings()) {
      String text = a.constantString(constant);
      Matcher address = ADDRESS.matcher(text);
      while (address.find()) {
        String host = hostOnly(address.group(2));
        if (host.isEmpty()) {
          if (!pinned.redirects.contains(constant.getLeaf())) {
            found.add(a.where(constant) + ": an address whose host is not fixed: " + text);
          }
        } else if (!NETWORK_HOSTS.containsKey(host)
            && !(host.equals(PPT_LINK_HOST) && pinned.pptLinks.contains(constant.getLeaf()))) {
          found.add(a.where(constant) + ": a host outside NFR10.1: " + host);
        }
      }
      Matcher ip = IPV4.matcher(text);
      while (ip.find()) {
        boolean loopback =
            topLevelName(a.enclosingClass(constant)).equals(LOOPBACK_RECEIVER)
                && (text.equals(LOOPBACK_HOST) || text.equals(LOOPBACK_HOST + ":"));
        if (!loopback) {
          found.add(
              a.where(constant) + ": an IP address other than the sign-in loopback: " + ip.group());
        }
      }
      if (text.contains("NetHttpTransport")) {
        found.add(a.where(constant) + ": names NetHttpTransport instead of JdkHttpTransport");
      }
    }
    a.scan(
        new TypeUse(
            a, NET_HTTP_TRANSPORT, "uses NetHttpTransport instead of JdkHttpTransport", found));
    NetworkTarget target = new NetworkTarget(a);
    a.scan(
        new TreePathScanner<>() {
          @Override
          public Void visitMethodInvocation(MethodInvocationTree node, Void unused) {
            check(getCurrentPath());
            return super.visitMethodInvocation(node, unused);
          }

          @Override
          public Void visitNewClass(NewClassTree node, Void unused) {
            check(getCurrentPath());
            return super.visitNewClass(node, unused);
          }

          private void check(TreePath path) {
            if (!(a.element(path) instanceof ExecutableElement m)) {
              return;
            }
            String problem = creationProblem(a, path, m);
            if (problem != null) {
              found.add(a.where(path) + ": " + problem);
            }
            TreePath requested = requestTarget(a, path, m);
            if (requested != null && !target.holds(requested)) {
              found.add(a.where(path) + ": a request to an address that is not a fixed endpoint");
            }
            if (typeName(m).equals("java.net.Socket")
                && m.getKind() == ElementKind.CONSTRUCTOR
                && !m.getParameters().isEmpty()) {
              found.add(a.where(path) + ": opens a socket to an address of its own");
            }
            if (m.getKind() == ElementKind.CONSTRUCTOR
                && ENDPOINTS.contains(typeName(m))
                && !a.enclosingKey(path).equals(typeName(m) + "#production")) {
              found.add(a.where(path) + ": builds " + typeName(m) + " outside its production()");
            }
            if (m.getKind() == ElementKind.CONSTRUCTOR
                && typeName(m).equals(JDK_LOW_LEVEL_REQUEST)) {
              String request = lowLevelRequestProblem(a, path, m);
              if (request != null) {
                found.add(a.where(path) + ": " + request);
              }
            }
          }

          @Override
          public Void visitMemberReference(MemberReferenceTree node, Void unused) {
            if (a.element(getCurrentPath()) instanceof ExecutableElement m
                && m.getKind() == ElementKind.CONSTRUCTOR
                && typeName(m).equals(JDK_LOW_LEVEL_REQUEST)) {
              found.add(
                  a.where(getCurrentPath())
                      + ": builds JdkLowLevelRequest through JdkLowLevelRequest::new");
            }
            return super.visitMemberReference(node, unused);
          }
        });
    return new ArrayList<>(found);
  }

  /**
   * The hosts of every constant address in the compilation, for the check that the scan sees them.
   */
  static List<String> constantHosts(JavaAnalysis a) {
    List<String> hosts = new ArrayList<>();
    for (TreePath constant : a.constantStrings()) {
      Matcher address = ADDRESS.matcher(a.constantString(constant));
      while (address.find()) {
        hosts.add(hostOnly(address.group(2)));
      }
    }
    return hosts;
  }

  /** How many pinned loopback redirects and PPT links the compilation holds. */
  static List<Integer> exceptionsFound(JavaAnalysis a) {
    Pinned pinned = pinned(a);
    return List.of(pinned.redirects.size(), pinned.pptLinks.size());
  }

  /** Why an address built here is not fixed, or null. */
  private static String creationProblem(JavaAnalysis a, TreePath call, ExecutableElement m) {
    String owner = typeName(m);
    String name = m.getSimpleName().toString();
    List<TreePath> args = arguments(call);
    boolean constructor = m.getKind() == ElementKind.CONSTRUCTOR;
    if (isStringAddress(a, m)) {
      return stringAddressProblem(a, call, args.get(0));
    }
    if (constructor && (owner.equals("java.net.URI") || owner.equals("java.net.URL"))) {
      if (owner.equals("java.net.URL")
          && a.isA(m.getParameters().get(0).asType(), "java.net.URL")) {
        return "an address built relative to another URL";
      }
      return partsProblem(a, owner, args);
    }
    if (owner.equals("java.net.URI")
        && name.equals("resolve")
        && args.size() == 1
        && a.isA(m.getParameters().get(0).asType(), "java.lang.String")) {
      return resolveProblem(a, call, args.get(0));
    }
    return null;
  }

  /** {@code URI.create(s)}, {@code new URI(s)}, {@code new URL(s)} or {@code new GenericUrl(s)}. */
  private static boolean isStringAddress(JavaAnalysis a, ExecutableElement m) {
    String owner = typeName(m);
    if (m.getParameters().size() != 1
        || !a.isA(m.getParameters().get(0).asType(), "java.lang.String")) {
      return false;
    }
    if (owner.equals("java.net.URI")) {
      return m.getSimpleName().contentEquals("create") || m.getKind() == ElementKind.CONSTRUCTOR;
    }
    return m.getKind() == ElementKind.CONSTRUCTOR
        && (owner.equals("java.net.URL") || owner.equals("com.google.api.client.http.GenericUrl"));
  }

  private static String stringAddressProblem(JavaAnalysis a, TreePath call, TreePath text) {
    String constant = a.constantString(text);
    if (constant != null) {
      String host = hostOfAddress(constant);
      return host == null || NETWORK_HOSTS.containsKey(host)
          ? null
          : "an address to a host outside NFR10.1: " + host;
    }
    if (isPinnedRedirect(a, call)
        || isPptLink(a, call)
        || isDynamicAddress(a, call)
        || isEndpointSum(a, text)
        || isEndpointBuilder(a, text)) {
      return null;
    }
    return "an address built from a value that is not fixed";
  }

  /** A multi-part {@code new URI(...)} or {@code new URL(...)}: a constant https and host. */
  private static String partsProblem(JavaAnalysis a, String owner, List<TreePath> args) {
    String scheme = a.constantString(args.get(0));
    if (scheme == null || !scheme.equalsIgnoreCase("https")) {
      return "an address whose scheme is not a fixed https";
    }
    int n = args.size();
    String host;
    if (owner.equals("java.net.URI") && n == 3) {
      String part = a.constantString(args.get(1));
      host = part == null ? null : hostOfAddress(scheme + ":" + part);
    } else {
      int index = owner.equals("java.net.URI") && n == 7 ? 2 : 1;
      String part = a.constantString(args.get(index));
      host = part == null ? null : hostOnly(part);
    }
    if (host == null) {
      return "an address whose host is not fixed";
    }
    return NETWORK_HOSTS.containsKey(host) ? null : "an address to a host outside NFR10.1: " + host;
  }

  private static String resolveProblem(JavaAnalysis a, TreePath call, TreePath text) {
    String constant = a.constantString(text);
    if (constant != null) {
      String host = hostOfAddress(constant);
      return host == null || NETWORK_HOSTS.containsKey(host)
          ? null
          : "an address to a host outside NFR10.1: " + host;
    }
    TreePath base = receiver(call);
    if (isDynamicAddress(a, call)
        || base != null && isEndpointBase(a, base) && isSafeRelative(a, text)) {
      return null;
    }
    return "resolves a value that is not a fixed relative path";
  }

  /** The address a call sends a request to, or null when it is no request. */
  private static TreePath requestTarget(JavaAnalysis a, TreePath call, ExecutableElement m) {
    String name = m.getSimpleName().toString();
    List<TreePath> args = arguments(call);
    if (typeName(m).equals("java.net.http.HttpRequest")
            && name.equals("newBuilder")
            && args.size() == 1
        || a.memberOf(m, "java.net.http.HttpRequest.Builder") && name.equals("uri")
        || typeName(m).equals("com.google.api.client.http.GenericUrl")
            && m.getKind() == ElementKind.CONSTRUCTOR
            && args.size() == 1
        || a.memberOf(m, "com.google.api.client.googleapis.services.AbstractGoogleClient.Builder")
            && (name.equals("setRootUrl") || name.equals("setServicePath"))) {
      return args.get(0);
    }
    if (a.memberOf(m, "java.net.URL")
        && (name.equals("openConnection") || name.equals("openStream"))) {
      return receiver(call);
    }
    return null;
  }

  // ---------------------------------------------------------------- the accepted patterns

  /** An endpoint record's URI accessor, or its {@code toString()}. */
  static boolean isEndpointBase(JavaAnalysis a, TreePath expression) {
    TreePath p = unparenthesized(expression);
    if (!(p.getLeaf() instanceof MethodInvocationTree)
        || !(a.element(p) instanceof ExecutableElement m)
        || m.getModifiers().contains(Modifier.STATIC)
        || !m.getParameters().isEmpty()) {
      return false;
    }
    if (m.getSimpleName().contentEquals("toString")) {
      TreePath base = receiver(p);
      return base != null && isEndpointBase(a, base);
    }
    return ENDPOINTS.contains(typeName(m)) && a.isA(m.getReturnType(), "java.net.URI");
  }

  /** {@code <endpoint> + "/..." + ...}, {@code "?..."} or {@code "#..."}. */
  private static boolean isEndpointSum(JavaAnalysis a, TreePath text) {
    List<TreePath> operands = sumOperands(text);
    if (operands.size() < 2 || !isEndpointBase(a, operands.get(0))) {
      return false;
    }
    String next = a.constantString(operands.get(1));
    return next != null && startsAPathQueryOrFragment(next);
  }

  /** {@code sb.toString()} of a local builder that starts from an endpoint. */
  private static boolean isEndpointBuilder(JavaAnalysis a, TreePath text) {
    TreePath p = unparenthesized(text);
    TreePath builder = receiver(p);
    if (!(p.getLeaf() instanceof MethodInvocationTree call)
        || !call.getArguments().isEmpty()
        || !(a.element(p) instanceof ExecutableElement m)
        || !m.getSimpleName().contentEquals("toString")
        || builder == null
        || !(builder.getLeaf() instanceof IdentifierTree)
        || !(a.element(builder) instanceof VariableElement local)
        || local.getKind() != ElementKind.LOCAL_VARIABLE
        || !a.isA(local.asType(), "java.lang.StringBuilder")
        || a.values(local).size() != 1) {
      return false;
    }
    TreePath start = unparenthesized(a.values(local).get(0));
    if (!(start.getLeaf() instanceof NewClassTree)
        || arguments(start).size() != 1
        || !isEndpointBase(a, arguments(start).get(0))) {
      return false;
    }
    ExecutableElement method = a.enclosingMethod(p);
    TreePath declaration = method == null ? null : a.declaration(method);
    if (declaration == null) {
      return false;
    }
    boolean[] onlyAppended = {true};
    TreePath[] firstAppend = {null};
    new TreePathScanner<Void, Void>() {
      @Override
      public Void visitIdentifier(IdentifierTree node, Void unused) {
        if (local.equals(a.element(getCurrentPath()))) {
          TreePath select = getCurrentPath().getParentPath();
          TreePath use = select.getParentPath();
          boolean receiverOfCall =
              select.getLeaf() instanceof MemberSelectTree
                  && use.getLeaf() instanceof MethodInvocationTree invocation
                  && invocation.getMethodSelect() == select.getLeaf();
          String name =
              receiverOfCall
                  ? ((MemberSelectTree) select.getLeaf()).getIdentifier().toString()
                  : "";
          if (name.equals("append")) {
            if (firstAppend[0] == null || a.start(use) < a.start(firstAppend[0])) {
              firstAppend[0] = use;
            }
          } else if (!name.equals("toString")) {
            onlyAppended[0] = false;
          }
        }
        return super.visitIdentifier(node, unused);
      }
    }.scan(declaration, null);
    if (!onlyAppended[0] || firstAppend[0] == null || arguments(firstAppend[0]).size() != 1) {
      return false;
    }
    String first = a.constantString(arguments(firstAppend[0]).get(0));
    return first != null && startsAPathQueryOrFragment(first);
  }

  /** A relative path whose constant start cannot become a scheme or an authority. */
  private static boolean isSafeRelative(JavaAnalysis a, TreePath text) {
    String start = a.constantString(sumOperands(text).get(0));
    if (start == null || start.isEmpty()) {
      return false;
    }
    if (start.startsWith("?") || start.startsWith("#")) {
      return true;
    }
    if (start.startsWith("/")) {
      return start.length() > 1 && start.charAt(1) != '/';
    }
    int end = indexOfAny(start, "/?#");
    int colon = start.indexOf(':');
    return end > 0 && (colon < 0 || colon > end);
  }

  private static boolean startsAPathQueryOrFragment(String text) {
    return !text.isEmpty() && "/?#".indexOf(text.charAt(0)) >= 0;
  }

  private static int indexOfAny(String text, String characters) {
    for (int i = 0; i < text.length(); i++) {
      if (characters.indexOf(text.charAt(i)) >= 0) {
        return i;
      }
    }
    return -1;
  }

  private static boolean isUriCreate(JavaAnalysis a, TreePath call) {
    return call.getLeaf() instanceof MethodInvocationTree
        && a.element(call) instanceof ExecutableElement m
        && typeName(m).equals("java.net.URI")
        && m.getSimpleName().contentEquals("create");
  }

  /**
   * {@code URI.create("http://" + host + "/callback")} in {@code LoopbackReceiver.redirectUri()},
   * {@code host} a private final field of that class set once, to {@code "127.0.0.1:" +
   * server.getAddress().getPort()} of the {@code HttpServer}.
   */
  static boolean isPinnedRedirect(JavaAnalysis a, TreePath call) {
    if (!isUriCreate(a, call)) {
      return false;
    }
    ExecutableElement method = a.enclosingMethod(call);
    if (method == null
        || !key(method).equals(LOOPBACK_RECEIVER + "#redirectUri")
        || !method.getParameters().isEmpty()) {
      return false;
    }
    List<TreePath> operands = sumOperands(arguments(call).get(0));
    return operands.size() == 3
        && "http://".equals(a.constantString(operands.get(0)))
        && "/callback".equals(a.constantString(operands.get(2)))
        && a.element(operands.get(1)) instanceof VariableElement host
        && isPinnedHost(a, host);
  }

  private static boolean isPinnedHost(JavaAnalysis a, VariableElement field) {
    if (field.getKind() != ElementKind.FIELD
        || !field.getModifiers().containsAll(Set.of(Modifier.PRIVATE, Modifier.FINAL))
        || field.getModifiers().contains(Modifier.STATIC)
        || !typeName(field).equals(LOOPBACK_RECEIVER)
        || a.values(field).size() != 1) {
      return false;
    }
    List<TreePath> operands = sumOperands(a.values(field).get(0));
    if (operands.size() != 2 || !(LOOPBACK_HOST + ":").equals(a.constantString(operands.get(0)))) {
      return false;
    }
    TreePath port = unparenthesized(operands.get(1));
    TreePath address = receiver(port);
    return port.getLeaf() instanceof MethodInvocationTree
        && a.element(port) instanceof ExecutableElement getPort
        && getPort.getSimpleName().contentEquals("getPort")
        && a.memberOf(getPort, "java.net.InetSocketAddress")
        && address != null
        && address.getLeaf() instanceof MethodInvocationTree
        && a.element(address) instanceof ExecutableElement getAddress
        && getAddress.getSimpleName().contentEquals("getAddress")
        && a.memberOf(getAddress, "com.sun.net.httpserver.HttpServer");
  }

  /** {@code URI.create(PPT_LINK_PREFIX + fileId + "/edit")} in {@code SlideWriter.checkedLink}. */
  static boolean isPptLink(JavaAnalysis a, TreePath call) {
    if (!isUriCreate(a, call)) {
      return false;
    }
    ExecutableElement method = a.enclosingMethod(call);
    if (method == null || !key(method).equals(SLIDE_WRITER + "#checkedLink")) {
      return false;
    }
    List<TreePath> operands = sumOperands(arguments(call).get(0));
    return operands.size() == 3
        && PPT_LINK_PREFIX.equals(a.constantString(operands.get(0)))
        && "/edit".equals(a.constantString(operands.get(2)))
        && a.element(operands.get(1)) instanceof VariableElement id
        && method.getParameters().contains(id);
  }

  /** A {@link #DYNAMIC_ADDRESSES} site, with the check that makes it safe still in place. */
  private static boolean isDynamicAddress(JavaAnalysis a, TreePath call) {
    String site = a.enclosingKey(call);
    if (!DYNAMIC_ADDRESSES.containsKey(site)) {
      return false;
    }
    if (site.equals(JDK_LOW_LEVEL_REQUEST + "#buildRequest")) {
      return isUriCreate(a, call)
          && a.element(arguments(call).get(0)) instanceof VariableElement url
          && url.getKind() == ElementKind.FIELD
          && url.getModifiers().containsAll(Set.of(Modifier.PRIVATE, Modifier.FINAL))
          && typeName(url).equals(JDK_LOW_LEVEL_REQUEST)
          && isConstructorUrl(a, url);
    }
    return isCheckedArchiveRedirect(a, call);
  }

  /** The request's {@code url} field is set only from its constructor's {@code url} parameter. */
  private static boolean isConstructorUrl(JavaAnalysis a, VariableElement field) {
    List<TreePath> given = a.values(field);
    return !given.isEmpty()
        && given.stream()
            .allMatch(
                value ->
                    a.element(unparenthesized(value)) instanceof VariableElement parameter
                        && parameter.getKind() == ElementKind.PARAMETER
                        && parameter.getSimpleName().contentEquals("url")
                        && parameter.getEnclosingElement().getKind() == ElementKind.CONSTRUCTOR
                        && typeName(parameter).equals(JDK_LOW_LEVEL_REQUEST)
                        && a.values(parameter).isEmpty());
  }

  /**
   * Why a {@code JdkLowLevelRequest} is built where its address may not come from the Google client
   * library, or null (review N9-04). Only {@code JdkHttpTransport.buildRequest}, the override of
   * {@code HttpTransport.buildRequest} the library calls, may build one, and it passes its own
   * {@code url} parameter, never changed, as the address.
   */
  private static String lowLevelRequestProblem(JavaAnalysis a, TreePath call, ExecutableElement m) {
    ExecutableElement method = a.enclosingMethod(call);
    boolean libraryOverride =
        method != null
            && key(method).equals(JDK_HTTP_TRANSPORT + "#buildRequest")
            && a.overridden(method).stream()
                .anyMatch(o -> typeName(o).equals("com.google.api.client.http.HttpTransport"));
    if (!libraryOverride) {
      return "builds JdkLowLevelRequest outside JdkHttpTransport.buildRequest, so its address"
          + " may not come from the Google client library";
    }
    VariableElement url =
        method.getParameters().stream()
            .filter(p -> p.getSimpleName().contentEquals("url"))
            .findFirst()
            .orElse(null);
    int index = -1;
    for (int i = 0; i < m.getParameters().size(); i++) {
      if (m.getParameters().get(i).getSimpleName().contentEquals("url")) {
        index = i;
      }
    }
    List<TreePath> args = arguments(call);
    boolean ownUrl =
        url != null
            && index >= 0
            && index < args.size()
            && url.equals(a.element(unparenthesized(args.get(index))))
            && a.values(url).isEmpty();
    return ownUrl
        ? null
        : "builds JdkLowLevelRequest with an address that is not buildRequest's own url parameter";
  }

  /**
   * {@code target = from.resolve(location)} in {@code LibrarySync.redirectTarget}, accepted only
   * when the method's body, after it, holds {@code if (!<endpoints>.isArchiveOrigin(target)) {
   * throw ...; }} and then {@code return target;}, and every return of the method returns that same
   * local variable, given no other value (review N9-03).
   */
  private static boolean isCheckedArchiveRedirect(JavaAnalysis a, TreePath call) {
    TreePath parent = call.getParentPath();
    Element assigned = null;
    if (parent.getLeaf() instanceof AssignmentTree assignment
        && assignment.getExpression() == call.getLeaf()) {
      assigned = a.element(JavaAnalysis.child(parent, assignment.getVariable()));
    } else if (parent.getLeaf() instanceof VariableTree variable
        && variable.getInitializer() == call.getLeaf()) {
      assigned = a.element(parent);
    }
    ExecutableElement method = a.enclosingMethod(call);
    if (!(assigned instanceof VariableElement target)
        || target.getKind() != ElementKind.LOCAL_VARIABLE
        || a.values(target).size() != 1
        || method == null
        || a.declaration(method) == null) {
      return false;
    }
    TreePath declaration = a.declaration(method);
    BlockTree body = ((MethodTree) declaration.getLeaf()).getBody();
    if (body == null) {
      return false;
    }
    TreePath bodyPath = JavaAnalysis.child(declaration, body);
    long guard = -1;
    long returned = -1;
    for (StatementTree statement : body.getStatements()) {
      TreePath here = JavaAnalysis.child(bodyPath, statement);
      if (guard < 0 && a.start(here) > a.start(call) && isArchiveGuard(a, here, target)) {
        guard = a.start(here);
      }
      if (guard >= 0
          && returned < 0
          && statement instanceof ReturnTree ret
          && ret.getExpression() != null
          && target.equals(a.element(JavaAnalysis.child(here, ret.getExpression())))) {
        returned = a.start(here);
      }
    }
    return guard >= 0
        && returned > guard
        && a.returns(method).stream().allMatch(r -> target.equals(a.element(unparenthesized(r))));
  }

  /** {@code if (!x.isArchiveOrigin(target)) { ... throw ...; }}, with no else. */
  private static boolean isArchiveGuard(
      JavaAnalysis a, TreePath statement, VariableElement target) {
    if (!(statement.getLeaf() instanceof IfTree check) || check.getElseStatement() != null) {
      return false;
    }
    TreePath condition = unparenthesized(JavaAnalysis.child(statement, check.getCondition()));
    if (!(condition.getLeaf() instanceof UnaryTree not)
        || not.getKind() != Tree.Kind.LOGICAL_COMPLEMENT) {
      return false;
    }
    TreePath test = unparenthesized(JavaAnalysis.child(condition, not.getExpression()));
    if (!(test.getLeaf() instanceof MethodInvocationTree)
        || !(a.element(test) instanceof ExecutableElement m)
        || !key(m).equals("autoppt.library.LibraryEndpoints#isArchiveOrigin")
        || arguments(test).size() != 1
        || !target.equals(a.element(unparenthesized(arguments(test).get(0))))) {
      return false;
    }
    StatementTree then = check.getThenStatement();
    if (then instanceof BlockTree block && !block.getStatements().isEmpty()) {
      then = block.getStatements().get(block.getStatements().size() - 1);
    }
    return then instanceof ThrowTree;
  }

  // ---------------------------------------------------------------- helpers

  /** The pinned constants: the loopback redirect's {@code "http://"} and the PPT link prefix. */
  private record Pinned(Set<Tree> redirects, Set<Tree> pptLinks) {}

  private static Pinned pinned(JavaAnalysis a) {
    Set<Tree> redirects = new HashSet<>();
    Set<Tree> pptLinks = new HashSet<>();
    a.scan(
        new TreePathScanner<>() {
          @Override
          public Void visitMethodInvocation(MethodInvocationTree node, Void unused) {
            if (isPinnedRedirect(a, getCurrentPath())) {
              redirects.add(sumOperands(arguments(getCurrentPath()).get(0)).get(0).getLeaf());
            }
            if (isPptLink(a, getCurrentPath())) {
              pptLinks.add(sumOperands(arguments(getCurrentPath()).get(0)).get(0).getLeaf());
            }
            return super.visitMethodInvocation(node, unused);
          }
        });
    return new Pinned(redirects, pptLinks);
  }

  /** The host of a constant address, or null when it has no authority (a relative address). */
  static String hostOfAddress(String address) {
    try {
      String authority = new URI(address).getRawAuthority();
      return authority == null ? null : hostOnly(authority);
    } catch (URISyntaxException e) {
      Matcher m = ADDRESS.matcher(address);
      if (m.find()) {
        return hostOnly(m.group(2));
      }
      if (address.startsWith("//")) {
        int end = indexOfAny(address.substring(2), "/?#");
        return hostOnly(end < 0 ? address.substring(2) : address.substring(2, end + 2));
      }
      return null;
    }
  }

  /** The host of an authority, without user information or port, in lower case. */
  static String hostOnly(String authority) {
    String host = authority.substring(authority.lastIndexOf('@') + 1);
    int colon = host.indexOf(':');
    return (colon < 0 ? host : host.substring(0, colon)).toLowerCase(Locale.ROOT);
  }

  /** Values that come from a fixed endpoint, or a constant with a host from the list. */
  private static final class NetworkTarget extends JavaAnalysis.ValueFlow {

    NetworkTarget(JavaAnalysis analysis) {
      super(analysis);
    }

    @Override
    boolean leaf(TreePath p) {
      String constant = a.constantString(p);
      if (constant != null) {
        String host = hostOfAddress(constant);
        return host != null && NETWORK_HOSTS.containsKey(host);
      }
      if (!(p.getLeaf() instanceof MethodInvocationTree || p.getLeaf() instanceof NewClassTree)
          || !(a.element(p) instanceof ExecutableElement m)) {
        return false;
      }
      if (isEndpointBase(a, p)) {
        return true;
      }
      String owner = typeName(m);
      String name = m.getSimpleName().toString();
      List<TreePath> args = arguments(p);
      TreePath base = receiver(p);
      if ((name.equals("toString") || name.equals("toURL") || name.equals("toURI"))
          && args.isEmpty()
          && base != null
          && (a.isA(a.trees.getTypeMirror(base), "java.net.URI")
              || a.isA(a.trees.getTypeMirror(base), "java.net.URL")
              || a.isA(a.trees.getTypeMirror(base), "com.google.api.client.http.GenericUrl"))) {
        return holds(base);
      }
      if (isStringAddress(a, m)) {
        return !isPinnedRedirect(a, p)
            && !isPptLink(a, p)
            && (isDynamicAddress(a, p)
                || isEndpointSum(a, args.get(0))
                || isEndpointBuilder(a, args.get(0)));
      }
      if (owner.equals("com.google.api.client.http.GenericUrl")
          && m.getKind() == ElementKind.CONSTRUCTOR
          && args.size() == 1) {
        return holds(args.get(0));
      }
      if (m.getKind() == ElementKind.CONSTRUCTOR
          && (owner.equals("java.net.URI") || owner.equals("java.net.URL"))) {
        return creationProblem(a, p, m) == null;
      }
      if (owner.equals("java.net.URI") && name.equals("resolve") && args.size() == 1) {
        if (!a.isA(m.getParameters().get(0).asType(), "java.lang.String")) {
          return base != null && holds(base) && holds(args.get(0));
        }
        String relative = a.constantString(args.get(0));
        if (relative != null && hostOfAddress(relative) != null) {
          return NETWORK_HOSTS.containsKey(hostOfAddress(relative));
        }
        return creationProblem(a, p, m) == null && base != null && holds(base);
      }
      return a.declaration(m) != null && everyReturnHolds(m);
    }
  }

  /** Reports every use of a type from a set: by name, {@code new}, supertype, lambda or value. */
  private static final class TypeUse extends TreePathScanner<Void, Void> {
    private final JavaAnalysis a;
    private final Set<String> banned;
    private final String what;
    private final Set<String> found;

    TypeUse(JavaAnalysis a, Set<String> banned, String what, Set<String> found) {
      this.a = a;
      this.banned = banned;
      this.what = what;
      this.found = found;
    }

    private void check(TypeMirror type) {
      for (String name : banned) {
        if (a.isA(type, name)) {
          found.add(a.where(getCurrentPath()) + ": " + what + ": " + name);
        }
      }
    }

    private void checkHere() {
      Element e = a.element(getCurrentPath());
      if (e instanceof TypeElement type) {
        check(type.asType());
      } else {
        check(a.trees.getTypeMirror(getCurrentPath()));
      }
    }

    @Override
    public Void visitIdentifier(IdentifierTree node, Void unused) {
      checkHere();
      return super.visitIdentifier(node, unused);
    }

    @Override
    public Void visitMemberSelect(MemberSelectTree node, Void unused) {
      checkHere();
      return super.visitMemberSelect(node, unused);
    }

    @Override
    public Void visitNewClass(NewClassTree node, Void unused) {
      checkHere();
      return super.visitNewClass(node, unused);
    }

    @Override
    public Void visitMethodInvocation(MethodInvocationTree node, Void unused) {
      checkHere();
      return super.visitMethodInvocation(node, unused);
    }

    @Override
    public Void visitLambdaExpression(LambdaExpressionTree node, Void unused) {
      checkHere();
      return super.visitLambdaExpression(node, unused);
    }

    @Override
    public Void visitMemberReference(MemberReferenceTree node, Void unused) {
      checkHere();
      return super.visitMemberReference(node, unused);
    }

    @Override
    public Void visitVariable(VariableTree node, Void unused) {
      checkHere();
      return super.visitVariable(node, unused);
    }

    @Override
    public Void visitClass(ClassTree node, Void unused) {
      if (a.element(getCurrentPath()) instanceof TypeElement type) {
        for (TypeMirror supertype : a.types.directSupertypes(type.asType())) {
          check(supertype);
        }
      }
      return super.visitClass(node, unused);
    }

    @Override
    public Void visitMethod(MethodTree node, Void unused) {
      if (a.element(getCurrentPath()) instanceof ExecutableElement m) {
        check(m.getReturnType());
      }
      return super.visitMethod(node, unused);
    }
  }
}
