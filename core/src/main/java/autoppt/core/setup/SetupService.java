package autoppt.core.setup;

import autoppt.core.config.SafeParsing;
import autoppt.core.config.SchemaVersionReader;
import autoppt.core.log.Redactor;
import autoppt.core.ports.BibleSource;
import autoppt.core.ports.LibrarySyncPort;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.secrets.SecretStore;
import autoppt.core.secrets.SetupKeys;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Wizard step 1 and Replace setup file (functional-spec W2, R10, R11; security-design S2). The file
 * is parsed safely and every value in it is registered with the Redactor first. The CANDIDATE key
 * and token are checked before anything is saved; the keys are saved only when both checks pass, so
 * the old keys stay in use until then.
 */
public final class SetupService {

  private static final Logger LOG = LoggerFactory.getLogger(SetupService.class);
  private static final int KNOWN_VERSION = 1;

  private final BibleSource bible;
  private final LibrarySyncPort library;
  private final SecretStore secrets;
  private final Redactor redactor;
  private final SchemaVersionReader reader = new SchemaVersionReader();

  /** Checks candidates with {@code bible} and {@code library}; saves them in {@code secrets}. */
  public SetupService(
      BibleSource bible, LibrarySyncPort library, SecretStore secrets, Redactor redactor) {
    this.bible = bible;
    this.library = library;
    this.secrets = secrets;
    this.redactor = redactor;
  }

  /**
   * Reads and checks the setup file, and saves its keys when both checks pass.
   *
   * @throws PortFailure {@code Malformed} for a file that is not a setup file, {@code
   *     NeedsAppUpdate} for a too-new one, and {@code ConnectionLost} when the connection is lost
   *     during a check (the caller shows the cover)
   * @throws IOException when the keys cannot be saved
   */
  public SetupCheck acceptSetupFile(Path setupFile) throws PortFailure, IOException {
    SetupKeys candidate = read(setupFile);
    SetupCheck check =
        new SetupCheck(
            result(() -> bible.checkKey(candidate.esvKey())),
            result(
                () -> library.checkToken(candidate.libraryToken(), candidate.libraryRepository())));
    LOG.info("setup check scripture={} library={}", check.scripture(), check.library());
    if (check.passed()) {
      secrets.saveKeys(candidate);
    }
    return check;
  }

  /** Deletes the setup file permanently, never to the Trash (NFR9.8a). */
  public void deleteSetupFile(Path setupFile) throws IOException {
    Files.delete(setupFile);
  }

  private SetupKeys read(Path setupFile) throws PortFailure {
    String text;
    try {
      if (Files.size(setupFile) > SafeParsing.MAX_BYTES) {
        throw new PortFailure(Kind.Malformed, "SETUP_TOO_LARGE");
      }
      text = Files.readString(setupFile, StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new PortFailure(Kind.Malformed, "SETUP_UNREADABLE", e);
    }
    registerEveryValue(text);
    JsonNode root = reader.readYaml(text, KNOWN_VERSION);
    root.properties().forEach(e -> redactor.register(e.getValue().asText()));
    try {
      return new SetupKeys(
          root.path("googleClientId").asText(""),
          root.path("googleClientSecret").asText(""),
          root.path("esvKey").asText(""),
          root.path("libraryToken").asText(""),
          root.path("libraryRepository").asText(""));
    } catch (IllegalArgumentException e) {
      throw new PortFailure(Kind.Malformed, "SETUP_FIELD_MISSING", e);
    }
  }

  /**
   * Registers every word-like value of the raw text before parsing, so a parser error that quotes
   * the file can never log a value.
   */
  private void registerEveryValue(String text) {
    for (String line : text.split("\\R")) {
      int colon = line.indexOf(':');
      if (colon >= 0) {
        redactor.register(line.substring(colon + 1).strip().replaceAll("^[\"']|[\"',]+$", ""));
      }
    }
  }

  @FunctionalInterface
  private interface Check {
    void run() throws PortFailure;
  }

  private static SetupCheck.Result result(Check check) throws PortFailure {
    try {
      check.run();
      return SetupCheck.Result.PASSED;
    } catch (PortFailure failure) {
      return switch (failure.kind()) {
        case KeyRejected -> SetupCheck.Result.REJECTED;
        case TimedOut -> SetupCheck.Result.TIMED_OUT;
        case ConnectionLost -> throw failure;
        default -> SetupCheck.Result.FAILED;
      };
    }
  }
}
