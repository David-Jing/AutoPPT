package autoppt.core.files;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryFlag;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.UserPrincipal;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Owner-only folders on Windows (security-design S1): an explicit access list with one entry for
 * the current user, inherited by files and folders. If any other entry is left, {@code icacls}
 * grants the user's SID full control and then removes inherited entries; the list is read again,
 * and if the SID has no entry, inheritance is restored so the app can still write, and a WARN line
 * is written. Files take the folder's owner-only access.
 */
public final class WindowsPermissions implements PlatformPermissions {

  private static final Logger LOG = LoggerFactory.getLogger(WindowsPermissions.class);
  private static final long PROCESS_LIMIT_SECONDS = 10;

  /** Runs a program with its arguments as a list, never through a shell. */
  public interface ProcessRunner {
    /** The standard output, or empty when the program failed or ran over its limit. */
    Optional<String> run(List<String> command);
  }

  private final ProcessRunner runner;
  private volatile String sid;

  public WindowsPermissions(ProcessRunner runner) {
    this.runner = runner;
  }

  @Override
  public void ownerOnlyFolder(Path folder) throws IOException {
    Files.createDirectories(folder);
    AclFileAttributeView view = Files.getFileAttributeView(folder, AclFileAttributeView.class);
    UserPrincipal user =
        folder
            .getFileSystem()
            .getUserPrincipalLookupService()
            .lookupPrincipalByName(System.getProperty("user.name"));
    try {
      view.setAcl(List.of(fullControl(user)));
    } catch (IOException | UnsupportedOperationException e) {
      LOG.warn("permissions acl view failed class={}", e.getClass().getName());
    }
    if (!isOwnerOnly(folder)) {
      icaclsFallback(folder, user);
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
    return !acl.isEmpty()
        && acl.stream().allMatch(e -> e.principal().equals(owner) || isCurrentUser(e.principal()));
  }

  private boolean isCurrentUser(UserPrincipal principal) {
    String name = principal.getName();
    String user = System.getProperty("user.name");
    return name.equalsIgnoreCase(user) || name.toLowerCase().endsWith("\\" + user.toLowerCase());
  }

  private void icaclsFallback(Path folder, UserPrincipal user) throws IOException {
    String userSid = currentSid().orElse(null);
    if (userSid == null) {
      LOG.warn("permissions no sid for icacls");
      return;
    }
    String target = folder.toString();
    runner.run(List.of("icacls", target, "/grant:r", "*" + userSid + ":(OI)(CI)F"));
    runner.run(List.of("icacls", target, "/inheritance:r"));
    if (!hasEntryFor(folder, userSid)) {
      runner.run(List.of("icacls", target, "/inheritance:e"));
      LOG.warn("permissions folder could not be limited to the current user");
    }
  }

  private boolean hasEntryFor(Path folder, String userSid) {
    return runner
        .run(List.of("icacls", folder.toString()))
        .map(out -> out.contains(userSid))
        .orElse(false);
  }

  /** The SID column of {@code whoami /user /fo csv /nh}, read once. */
  Optional<String> currentSid() {
    if (sid == null) {
      sid =
          runner
              .run(List.of("whoami", "/user", "/fo", "csv", "/nh"))
              .flatMap(WindowsPermissions::sidFromCsv)
              .orElse(null);
    }
    return Optional.ofNullable(sid);
  }

  static Optional<String> sidFromCsv(String csv) {
    String[] columns = csv.strip().split("\",\"");
    if (columns.length < 2) {
      return Optional.empty();
    }
    String value = columns[columns.length - 1].replace("\"", "").strip();
    return value.startsWith("S-") ? Optional.of(value) : Optional.empty();
  }

  private static AclEntry fullControl(UserPrincipal user) {
    return AclEntry.newBuilder()
        .setType(AclEntryType.ALLOW)
        .setPrincipal(user)
        .setPermissions(EnumSet.allOf(AclEntryPermission.class))
        .setFlags(AclEntryFlag.FILE_INHERIT, AclEntryFlag.DIRECTORY_INHERIT)
        .build();
  }

  /** Runs the program with a 10 s limit. */
  public static final class SystemProcessRunner implements ProcessRunner {
    @Override
    public Optional<String> run(List<String> command) {
      try {
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        if (!process.waitFor(PROCESS_LIMIT_SECONDS, TimeUnit.SECONDS)) {
          process.destroyForcibly();
          return Optional.empty();
        }
        String out = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        return process.exitValue() == 0 ? Optional.of(out) : Optional.empty();
      } catch (IOException e) {
        return Optional.empty();
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        return Optional.empty();
      }
    }
  }
}
