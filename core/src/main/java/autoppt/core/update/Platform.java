package autoppt.core.update;

import autoppt.core.model.Version;
import java.util.Optional;

/**
 * The three computers a release has a zip for, and this computer's zip name (NFR4.1, NFR10.1;
 * security-design S2 item 3). Added 2026-12-31, u7-packaging code-generation, Step 2.
 */
public enum Platform {
  WINDOWS_X64("windows-x64"),
  MACOS_ARM64("macos-arm64"),
  MACOS_X64("macos-x64");

  private final String id;

  Platform(String id) {
    this.id = id;
  }

  /** The computer's part of the zip name, also the key of its link in a release. */
  public String id() {
    return id;
  }

  /** This computer's zip name in a release, for example AutoPPT-1.0.0-macos-x64.zip. */
  public String zipName(Version version) {
    return "AutoPPT-" + version + "-" + id + ".zip";
  }

  /** The computer for these {@code os.name} and {@code os.arch} values; empty for any other. */
  public static Optional<Platform> of(String osName, String osArch) {
    if (osName == null || osArch == null) {
      return Optional.empty();
    }
    boolean x64 = osArch.equals("amd64") || osArch.equals("x86_64");
    if (osName.startsWith("Windows") && x64) {
      return Optional.of(WINDOWS_X64);
    }
    if (osName.startsWith("Mac")) {
      if (osArch.equals("aarch64")) {
        return Optional.of(MACOS_ARM64);
      }
      if (x64) {
        return Optional.of(MACOS_X64);
      }
    }
    return Optional.empty();
  }

  /** The computer this app runs on. */
  public static Optional<Platform> current() {
    return of(System.getProperty("os.name"), System.getProperty("os.arch"));
  }
}
