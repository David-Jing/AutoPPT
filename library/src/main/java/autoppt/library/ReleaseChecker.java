package autoppt.library;

import autoppt.core.model.ReleaseInfo;
import autoppt.core.model.Version;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.ports.ReleaseCheckerPort;
import autoppt.core.startup.StartupTimeLimit;
import autoppt.core.update.Platform;
import autoppt.core.update.ReleaseChoice;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.inject.Inject;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BiConsumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;

/**
 * The update check (FR16.3, FR16.5; NFR9.1, NFR10.1; security-design S1 to S3): one request with no
 * key to the public latest-release address, within the start-up short limit. It reads the tag and
 * the files of the reply and lets {@link ReleaseChoice} decide; it keeps only links under the
 * release download address. Every check logs one line. Replaces U2's fake. Added 2026-12-31,
 * u7-packaging code-generation, Step 4.
 */
public final class ReleaseChecker implements ReleaseCheckerPort {

  /** The public latest-release address of AutoPPT's own releases (NFR10.1). */
  static final URI LATEST =
      URI.create("https://api.github.com/repos/David-Jing/AutoPPT/releases/latest");

  /** Only download links that start with this are used (NFR10.1). */
  static final String LINK_PREFIX = "https://github.com/David-Jing/AutoPPT/releases/download/";

  private static final Logger LOG = LoggerFactory.getLogger(ReleaseChecker.class);
  private static final Duration LIMIT = StartupTimeLimit.SHORT_CALL;
  private static final String CODE = "RELEASE";

  private final URI address;
  private final Optional<Platform> platform;
  private final BiConsumer<Level, String> log;
  private final HttpClient client;

  @Inject
  public ReleaseChecker() {
    this(LATEST, Platform.current(), (level, line) -> LOG.atLevel(level).log("{}", line));
  }

  /** For tests: another address, a chosen computer and a sink for the log line. */
  ReleaseChecker(URI address, Optional<Platform> platform, BiConsumer<Level, String> log) {
    this.address = address;
    this.platform = platform;
    this.log = log;
    this.client =
        HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER)
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(LIMIT)
            .build();
  }

  @Override
  public Optional<ReleaseInfo> newerThan(Version currentVersion) throws PortFailure {
    ReleaseChoice choice;
    try {
      choice = fetch(currentVersion);
    } catch (PortFailure failure) {
      log.accept(
          Level.INFO,
          "update check result=failed version=none kind="
              + failure.kind()
              + " code="
              + failure.code());
      throw failure;
    }
    return switch (choice) {
      case ReleaseChoice.Newer newer -> {
        log.accept(Level.INFO, "update check result=newer version=" + newer.release().version());
        yield Optional.of(newer.release());
      }
      case ReleaseChoice.NotNewer notNewer -> {
        log.accept(Level.INFO, "update check result=not-newer version=" + notNewer.latest());
        yield Optional.empty();
      }
      case ReleaseChoice.NoZip noZip -> {
        log.accept(Level.INFO, "update check result=no-zip version=" + noZip.latest());
        yield Optional.empty();
      }
      case ReleaseChoice.BadTag ignored -> {
        log.accept(
            Level.INFO,
            "update check result=failed version=none kind=Malformed code=RELEASE_TAG_INVALID");
        throw new PortFailure(Kind.Malformed, "RELEASE_TAG_INVALID");
      }
    };
  }

  /** Sends the one request and reads the tag and the files of a 200 reply. */
  private ReleaseChoice fetch(Version currentVersion) throws PortFailure {
    HttpRequest request =
        HttpRequest.newBuilder(address)
            .timeout(LIMIT)
            .header("User-Agent", "AutoPPT/" + currentVersion)
            .header("Accept", "application/vnd.github+json")
            .GET()
            .build();
    HttpResponse<byte[]> response = send(request);
    int status = response.statusCode();
    if (status != 200) {
      throw new PortFailure(status >= 500 ? Kind.ServerBusy : Kind.Unexpected, CODE + "_" + status);
    }
    JsonNode root = FileService.object(CODE, response.body());
    Map<String, URI> assets = new HashMap<>();
    for (JsonNode asset : root.path("assets")) {
      String name = asset.path("name").asText("");
      String link = asset.path("browser_download_url").asText("");
      try {
        assets.put(name, URI.create(link));
      } catch (IllegalArgumentException notALink) {
        // A link that is not an address is not used.
      }
    }
    return ReleaseChoice.choose(
        currentVersion, root.path("tag_name").asText(""), assets, platform, LINK_PREFIX);
  }

  /** Sends within the whole-call limit; the request is cancelled when the time is up. */
  private HttpResponse<byte[]> send(HttpRequest request) throws PortFailure {
    CompletableFuture<HttpResponse<byte[]>> future =
        client.sendAsync(request, HttpResponse.BodyHandlers.ofByteArray());
    try {
      return future.get(LIMIT.toMillis(), TimeUnit.MILLISECONDS);
    } catch (TimeoutException e) {
      future.cancel(true);
      throw new PortFailure(Kind.TimedOut, CODE + "_TIMED_OUT", e);
    } catch (InterruptedException e) {
      future.cancel(true);
      Thread.currentThread().interrupt();
      throw new PortFailure(Kind.TimedOut, CODE + "_CANCELLED");
    } catch (ExecutionException e) {
      Throwable cause = e.getCause();
      if (cause instanceof HttpTimeoutException) {
        throw new PortFailure(Kind.TimedOut, CODE + "_TIMED_OUT", cause);
      }
      if (cause instanceof IOException) {
        throw new PortFailure(Kind.ConnectionLost, CODE + "_NETWORK", cause);
      }
      throw new PortFailure(Kind.Unexpected, CODE + "_UNEXPECTED", cause);
    }
  }
}
