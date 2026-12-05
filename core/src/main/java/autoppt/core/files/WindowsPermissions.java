package autoppt.core.files;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryFlag;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.UserPrincipal;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Owner-only folders on Windows (security-design S1).
 *
 * <p>First an explicit access list with one entry for the folder's owner (this process just created
 * the folder, so the owner is the current user), inherited by files and folders. If the access-list
 * view is missing, fails, or leaves another entry, {@code icacls} grants the current user's SID
 * full control and only then removes inherited entries. The access list is read again with {@code
 * icacls}, which lists entries by account name (or by SID when a name cannot be resolved); if it
 * does not show the current user as the only, non-inherited entry, inheritance is restored so the
 * app can still write its own folder, and a WARN line is written. Every {@code icacls} exit code is
 * checked. Files take the folder's owner-only access.
 */
public final class WindowsPermissions implements PlatformPermissions {

  private static final long PROCESS_LIMIT_SECONDS = 10;

  /** {@code NAME:(flags)(rights)} on one line of {@code icacls} output. */
  private static final Pattern ENTRY = Pattern.compile("^(.+?):((?:\\([^)]*\\))+)$");

  /** The exit code and output of a program, or empty when it could not start or ran too long. */
  public record ProcessResult(int exitCode, String output) {
    /** True when the program exited with 0. */
    public boolean succeeded() {
      return exitCode == 0;
    }
  }

  /** Runs a program with its arguments as a list, never through a shell. */
  public interface ProcessRunner {
    /** The result, or empty when the program could not start or ran over its limit. */
    Optional<ProcessResult> run(List<String> command);
  }

  /** The current user as {@code whoami} names it: the account name and its SID. */
  record Identity(String name, String sid) {}

  private final ProcessRunner runner;
  private final boolean aclViewEnabled;
  private volatile Identity identity;

  /** Windows permissions that run {@code whoami} and {@code icacls} through {@code runner}. */
  public WindowsPermissions(ProcessRunner runner) {
    this(runner, true);
  }

  /** Tests switch the access-list view off to exercise the {@code icacls} path on any system. */
  WindowsPermissions(ProcessRunner runner, boolean aclViewEnabled) {
    this.runner = runner;
    this.aclViewEnabled = aclViewEnabled;
  }

  @Override
  public OwnerOnlyResult ownerOnlyFolder(Path folder) throws IOException {
    Files.createDirectories(folder);
    if (limitWithAclView(folder) || icaclsFallback(folder)) {
      return OwnerOnlyResult.LIMITED;
    }
    return OwnerOnlyResult.INHERITED_ACCESS;
  }

  /** True when the access-list view limited the folder to its owner. Never throws. */
  private boolean limitWithAclView(Path folder) {
    if (!aclViewEnabled) {
      return false;
    }
    try {
      AclFileAttributeView view = Files.getFileAttributeView(folder, AclFileAttributeView.class);
      if (view == null) {
        log().warn("permissions no acl view, using icacls");
        return false;
      }
      UserPrincipal owner = Files.getOwner(folder);
      view.setAcl(List.of(fullControl(owner)));
      return isOwnerOnly(folder);
    } catch (IOException | UnsupportedOperationException | SecurityException e) {
      log().warn("permissions acl view failed class={}", e.getClass().getName());
      return false;
    }
  }

  @Override
  public void createOwnerOnlyFile(Path file) throws IOException {
    Files.createFile(file);
  }

  @Override
  public boolean isOwnerOnly(Path path) throws IOException {
    AclFileAttributeView view = Files.getFileAttributeView(path, AclFileAttributeView.class);
    if (view == null) {
      return false;
    }
    List<AclEntry> acl = view.getAcl();
    UserPrincipal owner = Files.getOwner(path);
    return !acl.isEmpty() && acl.stream().allMatch(e -> e.principal().equals(owner));
  }

  /** True when {@code icacls} limited the folder to the current user; WARNs otherwise. */
  private boolean icaclsFallback(Path folder) {
    Identity user = currentIdentity().orElse(null);
    if (user == null) {
      log().warn("permissions no sid for icacls, folder keeps its inherited access");
      return false;
    }
    String target = folder.toString();
    if (!succeeded(List.of("icacls", target, "/grant:r", "*" + user.sid() + ":(OI)(CI)F"))) {
      // Inheritance is left alone: removing it now could leave the user with no access.
      log().warn("permissions icacls grant failed, folder keeps its inherited access");
      return false;
    }
    boolean removed = succeeded(List.of("icacls", target, "/inheritance:r"));
    if (removed && icaclsShowsOwnerOnly(folder, user)) {
      return true;
    }
    if (!succeeded(List.of("icacls", target, "/inheritance:e"))) {
      log().warn("permissions icacls could not restore inheritance");
    }
    log().warn("permissions folder could not be limited to the current user");
    return false;
  }

  /**
   * The logger, fetched only when a line is written: loading this class at start must not start
   * logging before the owner-only folders exist (review R8-01).
   */
  private static Logger log() {
    return LoggerFactory.getLogger(WindowsPermissions.class);
  }

  private boolean succeeded(List<String> command) {
    return runner.run(command).map(ProcessResult::succeeded).orElse(false);
  }

  /** Reads the folder's access list with {@code icacls} and checks it holds only the user. */
  private boolean icaclsShowsOwnerOnly(Path folder, Identity user) {
    return runner
        .run(List.of("icacls", folder.toString()))
        .filter(ProcessResult::succeeded)
        .map(result -> showsOnlyUser(result.output(), folder.toString(), user))
        .orElse(false);
  }

  /**
   * True when the {@code icacls <folder>} output lists at least one entry, every entry is the
   * current user (by account name or by SID), and none is inherited ({@code (I)}).
   */
  static boolean showsOnlyUser(String icaclsOutput, String folder, Identity user) {
    List<String> principals = new ArrayList<>();
    for (String raw : icaclsOutput.split("\\R")) {
      String line = raw.strip();
      if (line.startsWith(folder)) {
        line = line.substring(folder.length()).strip();
      }
      if (line.isEmpty() || line.startsWith("Successfully processed")) {
        continue;
      }
      Matcher matcher = ENTRY.matcher(line);
      if (!matcher.matches()) {
        return false;
      }
      if (matcher.group(2).contains("(I)")) {
        return false;
      }
      principals.add(matcher.group(1).strip());
    }
    return !principals.isEmpty() && principals.stream().allMatch(p -> isUser(p, user));
  }

  private static boolean isUser(String principal, Identity user) {
    String p = principal.toLowerCase(Locale.ROOT);
    return p.equals(user.name().toLowerCase(Locale.ROOT))
        || p.equals(user.sid().toLowerCase(Locale.ROOT))
        || p.equals("*" + user.sid().toLowerCase(Locale.ROOT));
  }

  /** The SID of {@code whoami /user /fo csv /nh}, read once. */
  Optional<String> currentSid() {
    return currentIdentity().map(Identity::sid);
  }

  /** The account name and SID of {@code whoami /user /fo csv /nh}, read once. */
  Optional<Identity> currentIdentity() {
    if (identity == null) {
      identity =
          runner
              .run(List.of("whoami", "/user", "/fo", "csv", "/nh"))
              .filter(ProcessResult::succeeded)
              .flatMap(result -> identityFromCsv(result.output()))
              .orElse(null);
    }
    return Optional.ofNullable(identity);
  }

  static Optional<String> sidFromCsv(String csv) {
    return identityFromCsv(csv).map(Identity::sid);
  }

  static Optional<Identity> identityFromCsv(String csv) {
    String[] columns = csv.strip().split("\",\"");
    if (columns.length < 2) {
      return Optional.empty();
    }
    String name = columns[0].replace("\"", "").strip();
    String value = columns[columns.length - 1].replace("\"", "").strip();
    return value.startsWith("S-") && !name.isEmpty()
        ? Optional.of(new Identity(name, value))
        : Optional.empty();
  }

  private static AclEntry fullControl(UserPrincipal user) {
    return AclEntry.newBuilder()
        .setType(AclEntryType.ALLOW)
        .setPrincipal(user)
        .setPermissions(EnumSet.allOf(AclEntryPermission.class))
        .setFlags(AclEntryFlag.FILE_INHERIT, AclEntryFlag.DIRECTORY_INHERIT)
        .build();
  }

  /** Runs the program with a 10 s limit and reads its output in the console's character set. */
  public static final class SystemProcessRunner implements ProcessRunner {
    @Override
    public Optional<ProcessResult> run(List<String> command) {
      try {
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        if (!process.waitFor(PROCESS_LIMIT_SECONDS, TimeUnit.SECONDS)) {
          process.destroyForcibly();
          return Optional.empty();
        }
        String out = new String(process.getInputStream().readAllBytes(), consoleCharset());
        return Optional.of(new ProcessResult(process.exitValue(), out));
      } catch (IOException e) {
        return Optional.empty();
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        return Optional.empty();
      }
    }

    private static Charset consoleCharset() {
      String name = System.getProperty("native.encoding");
      try {
        return name == null ? Charset.defaultCharset() : Charset.forName(name);
      } catch (IllegalArgumentException e) {
        return Charset.defaultCharset();
      }
    }
  }
}
