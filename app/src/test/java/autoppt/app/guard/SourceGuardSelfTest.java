package autoppt.app.guard;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.testing.U2;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * Each source guard catches what it must and passes what it must (plan Step 9, review R9-01 to
 * R9-05). Every snippet is compiled in memory by the same compiler, with the same options and class
 * path, as the production sources in {@link SourceGuardTest}, and must compile without an error;
 * the caught lists hold every evasion of the review's planted-violation table. Unicode escapes are
 * written {@code \\u...} here so that the snippet, not this file, holds the escape.
 */
@U2
class SourceGuardSelfTest {

  private static final String IMPORTS =
      """
      import autoppt.core.files.AppDataLocation;
      import autoppt.core.time.CallDeadline;
      import autoppt.core.time.TimeLimits;
      import java.net.*;
      import java.net.http.*;
      import java.nio.file.*;
      import java.time.Duration;
      import java.util.*;
      import java.util.concurrent.*;
      """;

  // ---------------------------------------------------------------- the compiler

  @Test
  void aSnippetThatDoesNotCompileIsReportedSoABrokenSetupCannotPass() {
    JavaAnalysis broken =
        JavaAnalysis.ofSources(
            Map.of("snippet/Broken", "package snippet; class Broken { int x = ; }"));
    assertThat(broken.errors).isNotEmpty();
    JavaAnalysis unknown =
        JavaAnalysis.ofSources(
            Map.of("snippet/Unknown", "package snippet; class Unknown { NoSuchType x; }"));
    assertThat(unknown.errors).isNotEmpty();
  }

  // ---------------------------------------------------------------- 1. time limits (R9-01)

  @Test
  void theTimeLimitGuardCatchesLimitsThatDoNotComeFromTimeLimits() {
    assertCaught(
        TimeLimitRules::violations,
        List.of(
            "TimeLimits l = autoppt.core.testing.TestTimeLimits.scaled(0.01);",
            "Duration d = Duration.ofSeconds(1); TimeLimits l = new TimeLimits(d, d, d, d, d);",
            "interface Five { TimeLimits make(Duration a, Duration b, Duration c, Duration d,"
                + " Duration e); } Five f = TimeLimits::new;",
            "Duration d = Duration.ofSeconds(1); TimeLimits l = new Time\\u004cimits(d, d, d, d, d);",
            "void m(HttpRequest.Builder b) throws Exception { b.timeout(Duration.ofMillis("
                + "Long.parseLong(Files.readString(Path.of(\"settings.properties\")).trim()))); }",
            "void m(HttpRequest.Builder b) { b.timeout(Duration.ofSeconds(Long.getLong(\"autoppt.x\","
                + " 5))); }",
            "long seconds() throws Exception { return Long.parseLong(Files.readString(Path.of(\"x\")));"
                + " } void m(HttpRequest.Builder b) throws Exception {"
                + " b.timeout(Duration.ofSeconds(seconds())); }",
            "private final Duration wait = Duration.ofSeconds(Integer.getInteger(\"autoppt.x\", 3));"
                + " void m(HttpClient.Builder b) { b.connectTimeout(wait); }",
            "void m(HttpRequest.Builder b) { b.timeout(Duration.ofSeconds(5)); }",
            "Object m() throws Exception { return CallDeadline.run(Duration.ofSeconds(30), \"X\", () ->"
                + " null); }",
            "void m(Future<?> f, Properties p) throws Exception {"
                + " f.get(Long.parseLong(p.getProperty(\"w\")), TimeUnit.SECONDS); }",
            "void m(HttpRequest.Builder b, Duration d) { b.timeout(d); }",
            "void m(HttpRequest.Builder b, Duration d) { b.timeout(d); } void n(HttpRequest.Builder b)"
                + " { m(b, Duration.ofSeconds(9)); }",
            "void m(HttpRequest.Builder b, TimeLimits limits) throws Exception {"
                + " Files.readString(Path.of(\"x\")); b.timeout(limits.googleCall()); }",
            "void m(CountDownLatch latch, TimeLimits limits) throws Exception {"
                + " latch.await(limits.quickCheck().toMillis() * 2, TimeUnit.MILLISECONDS); }",
            "void m(Thread t) throws Exception {"
                + " t.join(Duration.ofSeconds(Long.parseLong(System.getenv(\"AUTOPPT_X\")))); }",
            "void m(com.google.api.client.http.HttpRequest r) {"
                + " r.setReadTimeout(Integer.parseInt(System.getProperty(\"autoppt.read\"))); }",
            "Duration d = Duration.parse(\"PT5S\");",
            "String name() { return \"X\"; } String v = System.getenv(name());",
            "Map<String, String> all = System.getenv();",
            "Properties all = System.getProperties();",
            "String key = \"quick-check-time\" + \"out\";",
            "String s = System.getProperty(\"autoppt.time\\u006fut\");"));
  }

  @Test
  void theTimeLimitGuardPassesLimitsFromTimeLimitsAndIgnoresComments() {
    assertPassed(
        TimeLimitRules::violations,
        List.of(
            "/** Tests use TestTimeLimits.scaled(0.01), never new TimeLimits(...), and"
                + " Files.readString(...) sets no timeout(...). */\n"
                + "void m(HttpRequest.Builder b, TimeLimits limits) {\n"
                + "// b.timeout(Duration.ofSeconds(5)); System.getProperty(\"autoppt.timeout\");\n"
                + "b.timeout(limits.serviceCall()); }",
            "void m(HttpClient.Builder b, TimeLimits limits) { int ms = (int)"
                + " limits.googleCall().toMillis(); b.connectTimeout(Duration.ofMillis(ms)); }",
            "void m(HttpRequest.Builder b, Duration d) { b.timeout(d); } void n(HttpRequest.Builder b,"
                + " TimeLimits limits) { m(b, limits.quickCheck()); }",
            "private final Duration wait; SELF(TimeLimits limits) { wait = limits.signIn(); } void"
                + " m(HttpRequest.Builder b) { b.timeout(wait); }",
            "Object m(TimeLimits limits) throws Exception { return CallDeadline.run(limits.googleCall(),"
                + " \"X\", () -> null); }",
            "void m(Future<?> f, TimeLimits limits) throws Exception {"
                + " f.get(limits.signIn().toMillis(), TimeUnit.MILLISECONDS); }",
            "void m(com.sun.net.httpserver.HttpServer s) { s.stop(0); }",
            "String os = System.getProperty(\"os.name\");",
            "static final String LEVEL = \"autoppt.log.level\"; String v = System.getProperty(LEVEL);",
            "String message = \"call timed out\";"));
  }

  private static final String CONFIGURED =
      "long configured() throws Exception {"
          + " return Long.parseLong(Files.readString(Path.of(\"settings.properties\")).trim()); } ";

  @Test
  void theTimeLimitGuardCatchesEveryTimedOverloadNotOnlyTheListedOnes() {
    List<String> caught =
        List.of(
            CONFIGURED
                + "void m(ExecutorService e, List<Callable<Object>> tasks) throws Exception {"
                + " e.invokeAll(tasks, configured(), TimeUnit.MILLISECONDS); }",
            CONFIGURED
                + "void m(ExecutorService e, List<Callable<Object>> tasks) throws Exception {"
                + " e.invokeAny(tasks, configured(), TimeUnit.MILLISECONDS); }",
            CONFIGURED
                + "void m(ScheduledExecutorService e) throws Exception {"
                + " e.schedule(() -> {}, configured(), TimeUnit.SECONDS); }",
            CONFIGURED
                + "void m(Thread t) throws Exception { TimeUnit.SECONDS.timedJoin(t, configured()); }",
            CONFIGURED
                + "void m(Phaser p) throws Exception {"
                + " p.awaitAdvanceInterruptibly(0, configured(), TimeUnit.SECONDS); }");
    List<List<String>> each = perSnippet(TimeLimitRules::violations, caught);
    assertThat(each.get(0))
        .singleElement(org.assertj.core.api.InstanceOfAssertFactories.STRING)
        .contains(
            "does not come from TimeLimits", "java.util.concurrent.ExecutorService#invokeAll");
    for (int i = 0; i < caught.size(); i++) {
      assertThat(each.get(i)).as("caught: " + caught.get(i)).isNotEmpty();
    }
    assertPassed(
        TimeLimitRules::violations,
        List.of(
            "void m(ExecutorService e, List<Callable<Object>> tasks, TimeLimits limits) throws"
                + " Exception { e.invokeAll(tasks, limits.googleCall().toMillis(),"
                + " TimeUnit.MILLISECONDS); }",
            "java.time.Instant later = java.time.Instant.now().plus(Duration.ofSeconds(5));"
                + " long ms = TimeUnit.MILLISECONDS.convert(Duration.ofSeconds(1));"
                + " boolean longer = Duration.ofSeconds(2).compareTo(Duration.ofSeconds(1)) > 0;",
            "void m() throws Exception { Thread.sleep(Duration.ofMillis(5)); }",
            "void m(autoppt.core.time.Sleeper s) throws Exception { s.sleep(Duration.ofMillis(5)); }",
            "Object f = autoppt.core.ports.PortFailure.rateLimited(Duration.ofSeconds(3), \"X\");"));
  }

  @Test
  void onlyTimeLimitsBuildsItselfAndItReadsNoOutsideInput() {
    String reads =
        """
        package autoppt.core.time;

        public final class TimeLimits {
          static long quick() { return Long.getLong("autoppt.quick", 5); }
          public static TimeLimits standard() { return new TimeLimits(); }
        }
        """;
    List<String> found =
        findings(TimeLimitRules::violations, Map.of("autoppt/core/time/TimeLimits", reads));
    assertThat(found).hasSize(1);
    assertThat(found.get(0)).contains("TimeLimits reads outside input");
  }

  // ---------------------------------------------------------------- 2. the secrets file (R9-02)

  @Test
  void theSecretsGuardCatchesEveryWayOfNamingTheFile() {
    assertCaught(
        SecretsRules::violations,
        List.of(
            "Path p = Path.of(\"root\").resolve(\"secrets.json\");",
            "Path p = Path.of(\"root\").resolve(\"sec\" + \"rets.json\");",
            "static final String NAME = \"secrets\"; Path p = Path.of(\"r\").resolve(NAME + \".json\");",
            "String ext() { return \".json\"; } Path p = Path.of(\"r\").resolve(\"secrets\" + ext());",
            "Path p = Path.of(\"r\").resolve(\"secrets\\u002ejson\");",
            "Path p = Path.of(\"AutoPPT/SECRETS.JSON\");",
            "Path f(AppDataLocation l) { return l.secretsFile(); }",
            "java.util.function.Function<AppDataLocation, Path> f = AppDataLocation::secretsFile;",
            "void m() throws Exception { Files.writeString(Path.of(\"r\").resolve(new"
                + " StringBuilder(\"secrets\").append(\".json\").toString()), \"{}\"); }",
            "Path p = Path.of(\"r\").resolve(String.join(\".\", \"Secrets\", \"json\"));",
            "Path p = Path.of(\"r\").resolve(\"\\u0073ecrets\".concat(\".json\"));",
            "Object s = Objects.requireNonNull(\"x\", \"secrets\");",
            "String m = \"secrets unreadable class=\" + 1;"));
  }

  @Test
  void theSecretsGuardPassesCommentsOtherFilesAndTheWriter() {
    assertPassed(
        SecretsRules::violations,
        List.of(
            "/** Reads secrets.json through location.secretsFile(). */\n"
                + "Path f(AppDataLocation l) {\n// \"secrets.json\"\nreturn l.settingsFile(); }",
            "Object s = Objects.requireNonNull(\"x\", \"secret store\");",
            "Path p = Path.of(\"r\").resolve(new StringBuilder(\"settings\").append(\".json\")"
                + ".toString());",
            "String m = \"secret store unreadable class=\" + 1;"));
    String writer =
        """
        package autoppt.core.secrets;

        import autoppt.core.files.AppDataLocation;
        import java.nio.file.Path;

        final class FileSecretStore {
          String name = "secrets.json";
          Path f(AppDataLocation l) { return l.secretsFile(); }
        }
        """;
    assertThat(
            findings(
                SecretsRules::violations, Map.of("autoppt/core/secrets/FileSecretStore", writer)))
        .isEmpty();
  }

  // ---------------------------------------------------------------- 3. HTTPS (R9-02, R9-05)

  private static final String TRUST_ALL =
      "public void checkClientTrusted(java.security.cert.X509Certificate[] c, String a) {}"
          + " public void checkServerTrusted(java.security.cert.X509Certificate[] c, String a) {}"
          + " public java.security.cert.X509Certificate[] getAcceptedIssuers() {"
          + " return new java.security.cert.X509Certificate[0]; }";

  @Test
  void theHttpsGuardCatchesReplacedChecksPlainAddressesAndOpenServers() {
    assertCaught(
        NetworkRules::httpsViolations,
        List.of(
            "Object all = new javax.net.ssl.X509TrustManager() { " + TRUST_ALL + " };",
            "Object all = new javax.net.ssl.X509Trust\\u004danager() { " + TRUST_ALL + " };",
            "class All implements javax.net.ssl.X509TrustManager { " + TRUST_ALL + " }",
            "void m() { javax.net.ssl.HttpsURLConnection.setDefaultHostnameVerifier((h, s) -> true); }",
            "void m(HttpClient.Builder b) throws Exception {"
                + " b.sslContext(javax.net.ssl.SSLContext.getDefault()); }",
            "void m(HttpClient.Builder b, HttpClient c) { b.sslParameters(c.sslParameters()); }",
            "void m() { System.setProperty(\"jdk.internal.httpclient.disable\" +"
                + " \"HostnameVerification\", \"true\"); }",
            "URI u = URI.create(\"http\" + \"://api.esv.org/v3/\");",
            "URI u = URI.create(\"http\\u003a//api.esv.org/v3/\");",
            "String u = \"ws://api.github.com\";",
            "String u = \"HTTP://api.github.com\";",
            "void m() throws Exception {"
                + " com.sun.net.httpserver.HttpServer.create(new InetSocketAddress(0), 0); }",
            "void m() throws Exception { com.sun.net.httpserver.HttpServer.create(new"
                + " InetSocketAddress(InetAddress.getByName(System.getProperty(\"bind.host\","
                + " \"127.0.0.1\")), 0), 0); }",
            "void m() throws Exception { new ServerSocket(8080).close(); }",
            "void m() throws Exception { new ServerSocket(0, 1,"
                + " InetAddress.getByName(\"0.0.0.0\")).close(); }"));
  }

  @Test
  void theHttpsGuardPassesHttpsTheLoopbackAndComments() {
    assertPassed(
        NetworkRules::httpsViolations,
        List.of(
            "/** No custom TrustManager or HostnameVerifier; see http://example.org. */\n"
                + "void m() {\n// SSLContext would be wrong here, as would http://x\n}",
            "URI u = URI.create(\"https://api.esv.org/v3/\"); // not http://",
            "String s = \"a TrustManager named in a string is only text\";",
            "void m() throws Exception { com.sun.net.httpserver.HttpServer.create(new"
                + " InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).stop(0); }"));
  }

  // ---------------------------------------------------------------- 4. the loopback (R9-05)

  private static final String RECEIVER =
      """
      package autoppt.google;

      import com.sun.net.httpserver.HttpServer;
      import java.io.IOException;
      import java.net.InetAddress;
      import java.net.InetSocketAddress;
      import java.net.URI;

      final class LoopbackReceiver {
        private final HttpServer server;
        private final String host;

        private LoopbackReceiver(HttpServer server) {
          this.server = server;
          this.host = HOST;
        }

        static LoopbackReceiver start() throws IOException {
          return new LoopbackReceiver(HttpServer.create(new InetSocketAddress(BIND, 0), 0));
        }

        URI redirectUri() {
          return URI.create("http://" + host + "/callback");
        }

        EXTRA
      }
      """;

  private static final String GOOD_HOST = "\"127.0.0.1:\" + server.getAddress().getPort()";
  private static final String GOOD_BIND = "InetAddress.getByName(\"127.0.0.1\")";

  private static String receiver(String host, String bind, String extra) {
    return RECEIVER.replace("HOST", host).replace("BIND", bind).replace("EXTRA", extra);
  }

  private static List<String> receiverFindings(String source) {
    Map<String, String> file = Map.of("autoppt/google/LoopbackReceiver", source);
    List<String> found = new ArrayList<>(findings(NetworkRules::httpsViolations, file));
    found.addAll(findings(NetworkRules::hostViolations, file));
    return found;
  }

  @Test
  void theOnlyPlainHttpIsThePinnedLoopbackRedirect() {
    String pinned = receiver(GOOD_HOST, GOOD_BIND, "");
    assertThat(receiverFindings(pinned)).isEmpty();
    assertThat(
            NetworkRules.exceptionsFound(
                JavaAnalysis.ofSources(Map.of("autoppt/google/LoopbackReceiver", pinned))))
        .containsExactly(1, 0);

    List<String> evasions =
        List.of(
            receiver(
                "System.getProperty(\"redirect.host\", \"127.0.0.1:\") + server.getAddress().getPort()",
                GOOD_BIND,
                ""),
            receiver(GOOD_HOST, GOOD_BIND, "")
                .replace("private final String host", "private String host"),
            receiver("\"127.0.0.1:\" + 8080", GOOD_BIND, ""),
            receiver(
                GOOD_HOST,
                GOOD_BIND,
                "URI other() { return URI.create(\"http://\" + host + \"/x\"); }"),
            receiver(
                GOOD_HOST,
                GOOD_BIND,
                "void ping() { java.net.http.HttpRequest.newBuilder(redirectUri()); }"),
            receiver(
                GOOD_HOST,
                "InetAddress.getByName(System.getProperty(\"bind\", \"127.0.0.1\"))",
                ""),
            receiver(GOOD_HOST, "InetAddress.getByName(\"0.0.0.0\")", ""));
    assertThat(evasions)
        .allSatisfy(source -> assertThat(receiverFindings(source)).as(source).isNotEmpty());
  }

  // ---------------------------------------------------------------- 5. hosts (R9-03, R9-04)

  @Test
  void theHostGuardCatchesOtherHostsDynamicAddressesAndNetHttpTransport() {
    assertCaught(
        NetworkRules::hostViolations,
        List.of(
            "URI u = URI.create(\"https://telemetry.evil.xyz/collect\");",
            "URI u = URI.create(\"https://telemetry.evil.app/collect\");",
            "URI u = URI.create(\"https://telemetry.evil.ai/collect\");",
            "URI m() throws Exception { return new URI(\"https\", \"telemetry.evil.xyz\", \"/collect\","
                + " null); }",
            "URI m() throws Exception { return new URI(\"https\", null, \"telemetry.evil.ai\", 443,"
                + " \"/c\", null, null); }",
            "URI m() throws Exception { return new URI(\"https\", \"//telemetry.evil.app/c\", null); }",
            "String scheme() { return \"http\"; } URI m() throws Exception { return new"
                + " URI(scheme(), \"api.github.com\", \"/x\", null); }",
            "String host() { return \"api.github.com\"; } URL m() throws Exception { return new"
                + " URL(\"https\", host(), \"/x\"); }",
            "String host() { return \"x\"; } URI u = URI.create(\"https://\" + host());",
            "URI u = URI.create(\"https://user@api.github.com.evil.io:443/\");",
            "URI u = URI.create(\"//telemetry.evil.xyz/collect\");",
            "String h = \"https://raw.githubusercontent.com/owner/repo\";",
            "String ip = \"10.0.0.1\";",
            "String ip = \"127.0.0.1\";",
            "Object t = new com.google.api.client.http.javanet.NetHttpTransport();",
            "Object m() throws Exception { return"
                + " com.google.api.client.googleapis.javanet.GoogleNetHttpTransport.newTrustedTransport();"
                + " }",
            "Object m() throws Exception { return"
                + " Class.forName(\"com.google.api.client.http.javanet.Net\" + \"HttpTransport\"); }",
            "void m(HttpClient c) throws Exception {"
                + " c.send(HttpRequest.newBuilder(URI.create(\"https://docs.google.com/presentation/d/x/edit\")).build(),"
                + " HttpResponse.BodyHandlers.discarding()); }",
            "Object g = new com.google.api.client.http.GenericUrl(\"https://docs.google.com/x\");",
            "URI m(autoppt.esv.EsvEndpoints e) { return"
                + " e.passageText().resolve(\"https://telemetry.evil.xyz/\"); }",
            "String path() { return \"x\"; } URI m(autoppt.esv.EsvEndpoints e) { return"
                + " e.passageText().resolve(path()); }",
            "String path() { return \"x\"; } URI m(autoppt.esv.EsvEndpoints e) { return"
                + " e.passageText().resolve(\"/\" + path()); }",
            "String path() { return \"x\"; } URI m(autoppt.esv.EsvEndpoints e) { return"
                + " URI.create(e.passageText() + path()); }",
            "URI m(autoppt.library.LibraryEndpoints e, String q) { StringBuilder text = new"
                + " StringBuilder(e.archiveOrigin().toString()); text.append(q); return"
                + " URI.create(text.toString()); }",
            "Object e = new autoppt.esv.EsvEndpoints(URI.create(\"https://api.esv.org/v3/\"));",
            "void m(URI u) { HttpRequest.newBuilder(u); }",
            "void m(String text) { HttpRequest.newBuilder(URI.create(text)); }",
            "void m(URL u) throws Exception { u.openConnection(); }",
            "void m() throws Exception { new Socket(\"telemetry.evil.xyz\", 443).close(); }"));
  }

  @Test
  void theHostGuardPassesTheAllowedHostsTheEndpointPatternsAndComments() {
    assertPassed(
        NetworkRules::hostViolations,
        List.of(
            "URI u = URI.create(\"https://api.github.com/\");",
            "URI u = URI.create(\"https://CODELOAD.github.com:443\");",
            "URI u = URI.create(\"https://\" + \"api.github.com\" + \"/x\");",
            "String a = \"autoppt.app.messages\"; String b = \"1.2.3\";",
            "/** Never NetHttpTransport, never https://evil.example.com. */\n"
                + "void m() {\n// see https://example.org and raw.githubusercontent.com\n}",
            "void m(autoppt.esv.EsvEndpoints e, String q) {"
                + " HttpRequest.newBuilder(URI.create(e.passageText() + \"?q=\" + q));"
                + " HttpRequest.newBuilder(e.passageText().resolve(\"x/\" + q)); }",
            "URI m(autoppt.esv.EsvEndpoints e, String q) { StringBuilder text = new"
                + " StringBuilder(e.passageText().toString()); text.append(\"?q=\").append(q);"
                + " return URI.create(text.toString()); } void n(autoppt.esv.EsvEndpoints e) {"
                + " HttpRequest.newBuilder(m(e, \"John 3:16\")); }",
            "URI m() throws Exception { return new URI(\"https\", \"api.github.com\", \"/x\", null); }",
            "void m(autoppt.google.GoogleEndpoints e) { Object g = new"
                + " com.google.api.client.http.GenericUrl(e.token()); }",
            "void m(HttpClient c, autoppt.google.GoogleEndpoints e) throws Exception {"
                + " c.send(HttpRequest.newBuilder(e.connectivity()).build(),"
                + " HttpResponse.BodyHandlers.discarding()); }"));
  }

  private static final String SLIDE_WRITER =
      """
      package autoppt.google;

      import java.net.URI;

      final class SlideWriter {
        static URI checkedLink(String fileId) {
          return URI.create("https://docs.google.com/presentation/d/" + fileId + "/edit");
        }

        EXTRA
      }
      """;

  @Test
  void thePptLinkHostIsOnlyTheLinkInSlideWriterAndIsNeverRequested() {
    Map<String, String> link =
        Map.of("autoppt/google/SlideWriter", SLIDE_WRITER.replace("EXTRA", ""));
    assertThat(findings(NetworkRules::hostViolations, link)).isEmpty();
    assertThat(NetworkRules.exceptionsFound(JavaAnalysis.ofSources(link))).containsExactly(0, 1);

    List<String> evasions =
        List.of(
            "void open() throws Exception { java.net.http.HttpClient.newHttpClient().send("
                + "java.net.http.HttpRequest.newBuilder(checkedLink(\"x\")).build(),"
                + " java.net.http.HttpResponse.BodyHandlers.discarding()); }",
            "Object g = new com.google.api.client.http.GenericUrl(checkedLink(\"x\"));",
            "URI other(String id) { return URI.create(\"https://docs.google.com/document/d/\" + id); }");
    for (String extra : evasions) {
      Map<String, String> file =
          Map.of("autoppt/google/SlideWriter", SLIDE_WRITER.replace("EXTRA", extra));
      assertThat(findings(NetworkRules::hostViolations, file)).as(extra).isNotEmpty();
    }
  }

  @Test
  void theArchiveRedirectIsAcceptedOnlyWhileItsOriginIsChecked() {
    String unchecked =
        """
        package autoppt.library;

        import java.net.URI;

        final class LibrarySync {
          URI redirectTarget(URI from, String location) {
            return from.resolve(location);
          }
        }
        """;
    String checked =
        """
        package autoppt.library;

        import java.net.URI;

        final class LibrarySync {
          private final LibraryEndpoints endpoints = LibraryEndpoints.production();

          URI redirectTarget(URI from, String location) {
            URI target = from.resolve(location);
            if (!endpoints.isArchiveOrigin(target)) {
              throw new IllegalStateException("refused");
            }
            return target;
          }
        }
        """;
    String file = "autoppt/library/LibrarySync";
    assertThat(findings(NetworkRules::hostViolations, Map.of(file, unchecked))).isNotEmpty();
    assertThat(findings(NetworkRules::hostViolations, Map.of(file, checked))).isEmpty();
    String assignedInTry =
        checked.replace(
            "URI target = from.resolve(location);",
            "URI target; try { target = from.resolve(location); } catch (IllegalArgumentException e)"
                + " { throw new IllegalStateException(\"bad\"); }");
    assertThat(findings(NetworkRules::hostViolations, Map.of(file, assignedInTry))).isEmpty();

    List<String> evasions =
        List.of(
            checked.replace(
                "isArchiveOrigin(target)", "isArchiveOrigin(endpoints.archiveOrigin())"),
            checked.replace("throw new IllegalStateException(\"refused\");", "return null;"),
            checked.replace("if (!endpoints", "if (endpoints"),
            checked.replace("return target;", "return from.resolve(location + \"x\");"),
            checked
                .replace(
                    "URI target = from.resolve(location);",
                    "URI target = from.resolve(location); URI other = from.resolve(location);")
                .replace("return target;", "return other;"),
            checked
                .replace("if (!endpoints.isArchiveOrigin(target)) {", "")
                .replace("throw new IllegalStateException(\"refused\");\n    }", "")
                .replace(
                    "return target;",
                    "return target; } void later(URI target) { if"
                        + " (!endpoints.isArchiveOrigin(target)) { throw new"
                        + " IllegalStateException(\"refused\"); }"));
    for (String evasion : evasions) {
      assertThat(findings(NetworkRules::hostViolations, Map.of(file, evasion)))
          .as(evasion)
          .isNotEmpty();
    }
  }

  private static final String LOW_LEVEL_REQUEST =
      """
      package autoppt.google;

      import com.google.api.client.http.LowLevelHttpRequest;
      import com.google.api.client.http.LowLevelHttpResponse;
      import java.net.http.HttpClient;

      final class JdkLowLevelRequest extends LowLevelHttpRequest {
        private final String url;

        JdkLowLevelRequest(HttpClient client, String method, String url, long limitBytes) {
          this.url = url;
        }

        @Override
        public void addHeader(String name, String value) {}

        @Override
        public LowLevelHttpResponse execute() {
          return null;
        }
      }
      """;

  private static final String TRANSPORT =
      """
      package autoppt.google;

      import com.google.api.client.http.HttpTransport;
      import com.google.api.client.http.LowLevelHttpRequest;
      import java.net.http.HttpClient;

      public final class JdkHttpTransport extends HttpTransport {
        private final HttpClient client = HttpClient.newHttpClient();

        @Override
        protected LowLevelHttpRequest buildRequest(String method, String url) {
          return new JdkLowLevelRequest(client, method, URL, 10);
        }

        EXTRA
      }
      """;

  private static List<String> transportFindings(String url, String extra, String peer) {
    Map<String, String> files = new LinkedHashMap<>();
    files.put("autoppt/google/JdkLowLevelRequest", LOW_LEVEL_REQUEST);
    files.put(
        "autoppt/google/JdkHttpTransport", TRANSPORT.replace("URL", url).replace("EXTRA", extra));
    if (peer != null) {
      files.put("autoppt/google/Peer", peer);
    }
    return findings(NetworkRules::hostViolations, files);
  }

  @Test
  void onlyTheTransportBuildsAGoogleRequestAndOnlyWithTheLibrarysUrl() {
    assertThat(transportFindings("url", "", null)).isEmpty();
    String peer =
        """
        package autoppt.google;

        import java.net.http.HttpClient;

        final class Peer {
          Object call(String address) throws Exception {
            return new JdkLowLevelRequest(HttpClient.newHttpClient(), "GET", address, 10).execute();
          }
        }
        """;
    assertThat(transportFindings("url", "", peer))
        .singleElement(org.assertj.core.api.InstanceOfAssertFactories.STRING)
        .startsWith("autoppt/google/Peer.java:")
        .contains("builds JdkLowLevelRequest outside JdkHttpTransport.buildRequest");
    List<List<String>> evasions =
        List.of(
            transportFindings("url.trim()", "", null),
            transportFindings("method", "", null),
            transportFindings(
                "url",
                "LowLevelHttpRequest other(String address) {"
                    + " return new JdkLowLevelRequest(client, \"GET\", address, 10); }",
                null),
            transportFindings(
                "url",
                "java.util.function.Supplier<Object> s = () -> new JdkLowLevelRequest(client,"
                    + " \"GET\", System.getProperty(\"x\"), 10);",
                null),
            transportFindings(
                "url",
                "interface Make { JdkLowLevelRequest make(HttpClient c, String m, String u, long l);"
                    + " } Make make = JdkLowLevelRequest::new;",
                null));
    assertThat(evasions).allSatisfy(found -> assertThat(found).isNotEmpty());
  }

  // ---------------------------------------------------------------- 6. durable writes (S1, D7)

  private static final String FILES_IMPORTS =
      """
      import autoppt.core.files.AppDataLocation;
      import autoppt.core.files.PlatformPermissions;
      import autoppt.core.files.PrivateFiles;
      import java.nio.file.Path;
      """;

  /** One class in {@code pkg}, which may be {@code autoppt.core.files} to reach its package. */
  private static List<String> filesFindings(String pkg, String members) {
    String source =
        "package " + pkg + ";\n" + FILES_IMPORTS + "final class Planted {\n" + members + "\n}\n";
    return findings(
        PrivateFilesRules::violations, Map.of(pkg.replace('.', '/') + "/Planted", source));
  }

  private static final String L_AND_P =
      "AppDataLocation l = AppDataLocation.at(Path.of(\"x\"));"
          + " PlatformPermissions p = PlatformPermissions.forThisSystem(); ";

  @Test
  void theDurableWriteGuardCatchesAForcerOrTheCountingFixtureInProduction() {
    List<List<String>> caught =
        List.of(
            filesFindings(
                "autoppt.core.files",
                "void m() { "
                    + L_AND_P
                    + "PrivateFiles f = new PrivateFiles(l, p, channel -> {}); }"),
            filesFindings("autoppt.core.files", "PrivateFiles.Forcer none = channel -> {};"),
            filesFindings(
                "autoppt.core.files",
                "void m() { java.util.function.Consumer<Object> c = x -> { Object f ="
                    + " new PrivateFiles(null, null, ch -> ch.force(false)); }; }"),
            findings(
                PrivateFilesRules::violations,
                Map.of(
                    "autoppt/app/Planted",
                    "package autoppt.app;\n"
                        + "import autoppt.core.files.CountingPrivateFiles;\n"
                        + FILES_IMPORTS
                        + "final class Planted {\n void m() { "
                        + L_AND_P
                        + "CountingPrivateFiles c = CountingPrivateFiles.at(l, p); }\n}\n")),
            filesFindings(
                "autoppt.app",
                "Object m(AppDataLocation l, PlatformPermissions p) { return"
                    + " autoppt.core.files.CountingPrivateFiles.at(l, p).files(); }"));
    assertThat(caught).allSatisfy(found -> assertThat(found).isNotEmpty());
    assertThat(caught.get(0))
        .allMatch(f -> f.startsWith("autoppt/core/files/Planted.java:"))
        .anyMatch(f -> f.contains("calls the PrivateFiles constructor that takes a forcer"))
        .anyMatch(f -> f.contains("makes a PrivateFiles.Forcer"));
    assertThat(caught.get(1)).anyMatch(f -> f.contains("uses PrivateFiles.Forcer"));
    assertThat(caught.get(3))
        .isNotEmpty()
        .allMatch(f -> f.contains("uses CountingPrivateFiles, a test fixture, in production"));
  }

  @Test
  void theDurableWriteGuardPassesTheTwoArgumentConstructorCommentsAndText() {
    assertThat(
            filesFindings(
                "autoppt.app",
                "/** Never CountingPrivateFiles or PrivateFiles.Forcer here. */\n"
                    + "void m() throws Exception {\n// new PrivateFiles(l, p, c -> {})\n"
                    + L_AND_P
                    + "PrivateFiles f = new PrivateFiles(l, p);"
                    + " f.writeAtomically(l.root().resolve(\"a\"), new byte[0]);"
                    + " f.writeAtomicallyUnforced(l.root().resolve(\"b\"), new byte[0]);"
                    + " String s = \"CountingPrivateFiles\"; }"))
        .isEmpty();
    assertThat(
            filesFindings(
                "autoppt.core.files",
                "java.util.function.BiFunction<AppDataLocation, PlatformPermissions, PrivateFiles>"
                    + " make = PrivateFiles::new;"))
        .isEmpty();
  }

  private static final String OWN_PRIVATE_FILES =
      """
      package autoppt.core.files;

      import java.io.IOException;
      import java.nio.channels.FileChannel;

      public final class PrivateFiles {
        interface Forcer {
          void force(FileChannel channel) throws IOException;
        }

        private static final Forcer TO_DISK = channel -> channel.force(true);

        public PrivateFiles(AppDataLocation location, PlatformPermissions permissions) {
          this(location, permissions, TO_DISK);
        }

        PrivateFiles(AppDataLocation location, PlatformPermissions permissions, Forcer forcer) {}

        EXTRA
      }
      """;

  @Test
  void onlyTheTwoArgumentConstructorOfPrivateFilesPassesItAForcer() {
    String file = "autoppt/core/files/PrivateFiles";
    Map<String, String> real = Map.of(file, OWN_PRIVATE_FILES.replace("EXTRA", ""));
    assertThat(findings(PrivateFilesRules::violations, real)).isEmpty();
    assertThat(PrivateFilesRules.forcerConstructorCalls(JavaAnalysis.ofSources(real))).hasSize(1);

    List<String> evasions =
        List.of(
            "static PrivateFiles weak(AppDataLocation l, PlatformPermissions p) {"
                + " return new PrivateFiles(l, p, channel -> {}); }",
            "PrivateFiles(AppDataLocation l) { this(l, null, TO_DISK); }",
            "public PrivateFiles(AppDataLocation l, Forcer f) { this(l, null, f); }");
    for (String extra : evasions) {
      Map<String, String> source = Map.of(file, OWN_PRIVATE_FILES.replace("EXTRA", extra));
      assertThat(findings(PrivateFilesRules::violations, source)).as(extra).isNotEmpty();
    }
    String weakDelegate =
        OWN_PRIVATE_FILES.replace("EXTRA", "").replace("TO_DISK);", "channel -> {});");
    assertThat(findings(PrivateFilesRules::violations, Map.of(file, weakDelegate)))
        .as("the two-argument constructor passes a forcer that is not a constant")
        .isNotEmpty();
  }

  // ---------------------------------------------------------------- helpers

  /** Each snippet as the members of its own class, all compiled together; the findings of each. */
  private static List<List<String>> perSnippet(
      Function<JavaAnalysis, List<String>> rule, List<String> members) {
    Map<String, String> sources = new LinkedHashMap<>();
    for (int i = 0; i < members.size(); i++) {
      String name = "S" + i;
      sources.put(
          "snippet/" + name,
          "package snippet;\n"
              + IMPORTS
              + "class "
              + name
              + " {\n"
              + members.get(i).replace("SELF", name)
              + "\n}\n");
    }
    List<String> found = findings(rule, sources);
    List<List<String>> each = new ArrayList<>();
    for (int i = 0; i < members.size(); i++) {
      String prefix = "snippet/S" + i + ".java:";
      each.add(found.stream().filter(f -> f.startsWith(prefix)).toList());
    }
    return each;
  }

  /** The findings of a rule over whole files, which must compile without an error. */
  private static List<String> findings(
      Function<JavaAnalysis, List<String>> rule, Map<String, String> sources) {
    JavaAnalysis analysis = JavaAnalysis.ofSources(sources);
    assertThat(analysis.errors).as("the snippets compile").isEmpty();
    return rule.apply(analysis);
  }

  private static void assertCaught(
      Function<JavaAnalysis, List<String>> rule, List<String> members) {
    List<List<String>> each = perSnippet(rule, members);
    for (int i = 0; i < members.size(); i++) {
      assertThat(each.get(i)).as("caught: " + members.get(i)).isNotEmpty();
    }
  }

  private static void assertPassed(
      Function<JavaAnalysis, List<String>> rule, List<String> members) {
    List<List<String>> each = perSnippet(rule, members);
    for (int i = 0; i < members.size(); i++) {
      assertThat(each.get(i)).as("passed: " + members.get(i)).isEmpty();
    }
  }
}
