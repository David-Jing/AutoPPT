package autoppt.core.update;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.model.Version;
import org.junit.jupiter.api.Test;

/**
 * This computer's zip name (NFR4.1, NFR10.1; security-design S2 item 3). Written before {@link
 * Platform} (u7-packaging code-generation, Step 2).
 */
class PlatformTest {

  @Test
  void windowsOn64BitIntelOrAmdIsWindowsX64() {
    assertThat(Platform.of("Windows 11", "amd64")).contains(Platform.WINDOWS_X64);
    assertThat(Platform.of("Windows 10", "x86_64")).contains(Platform.WINDOWS_X64);
  }

  @Test
  void aMacWithAppleSiliconIsMacosArm64() {
    assertThat(Platform.of("Mac OS X", "aarch64")).contains(Platform.MACOS_ARM64);
  }

  @Test
  void anIntelMacIsMacosX64() {
    assertThat(Platform.of("Mac OS X", "x86_64")).contains(Platform.MACOS_X64);
  }

  @Test
  void anyOtherComputerHasNoZip() {
    assertThat(Platform.of("Linux", "amd64")).isEmpty();
    assertThat(Platform.of("Windows 10", "x86")).isEmpty();
    assertThat(Platform.of("Windows 11", "aarch64")).isEmpty();
  }

  @Test
  void theZipNameHoldsTheVersionAndTheComputer() {
    Version version = new Version(1, 0, 0);

    assertThat(Platform.WINDOWS_X64.zipName(version)).isEqualTo("AutoPPT-1.0.0-windows-x64.zip");
    assertThat(Platform.MACOS_ARM64.zipName(version)).isEqualTo("AutoPPT-1.0.0-macos-arm64.zip");
    assertThat(Platform.MACOS_X64.zipName(version)).isEqualTo("AutoPPT-1.0.0-macos-x64.zip");
  }

  @Test
  void theCurrentComputerIsReadFromTheSystemProperties() {
    assertThat(Platform.current())
        .isEqualTo(Platform.of(System.getProperty("os.name"), System.getProperty("os.arch")));
  }
}
