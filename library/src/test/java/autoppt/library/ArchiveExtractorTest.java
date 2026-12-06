package autoppt.library;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.testing.U2;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.zip.GZIPOutputStream;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream;
import org.apache.commons.compress.archivers.tar.TarConstants;
import org.junit.jupiter.api.Test;

/** The library archive is read with Commons Compress (S3, changed 2026-12-06, simplification). */
@U2
class ArchiveExtractorTest {

  private static final String TOP = "owner-AutoPPTData-abc1234/";

  private static String text(byte[] bytes) {
    return new String(bytes, StandardCharsets.UTF_8);
  }

  @Test
  void theTopFolderIsStrippedAndTheConfigAndHymnFilesAreKept() throws Exception {
    byte[] archive =
        new TestArchive()
            .paxGlobalHeader("abc1234")
            .folder(TOP)
            .folder(TOP + "config/")
            .file(TOP + "config/app.yaml", "schemaVersion: 1\n")
            .file(TOP + "hymns/a.md", "A")
            .gzipped();

    Map<String, byte[]> files = ArchiveExtractor.extract(archive);

    assertThat(files).containsOnlyKeys("config/app.yaml", "hymns/a.md");
    assertThat(text(files.get("config/app.yaml"))).isEqualTo("schemaVersion: 1\n");
    assertThat(text(files.get("hymns/a.md"))).isEqualTo("A");
  }

  @Test
  void otherFilesAndEntriesThatAreNotRegularFilesAreSkipped() throws Exception {
    byte[] archive =
        new TestArchive()
            .folder(TOP)
            .file(TOP + "README.md", "readme")
            .file(TOP + "docs/notes.md", "notes")
            .symlink(TOP + "hymns/link.md", "a.md")
            .file(TOP + "hymns/a.md", "A")
            .gzipped();

    assertThat(ArchiveExtractor.extract(archive)).containsOnlyKeys("hymns/a.md");
  }

  @Test
  void aLongNameWrittenAsAPaxHeaderIsRead() throws Exception {
    String hymn = "hymns/" + "a-very-long-hymn-title-".repeat(6) + "x.md";
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try (TarArchiveOutputStream tar = new TarArchiveOutputStream(new GZIPOutputStream(out))) {
      tar.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX);
      tar.putArchiveEntry(new TarArchiveEntry(TOP, TarConstants.LF_DIR));
      tar.closeArchiveEntry();
      byte[] content = "Long".getBytes(StandardCharsets.UTF_8);
      TarArchiveEntry entry = new TarArchiveEntry(TOP + hymn);
      entry.setSize(content.length);
      tar.putArchiveEntry(entry);
      tar.write(content);
      tar.closeArchiveEntry();
    }

    Map<String, byte[]> files = ArchiveExtractor.extract(out.toByteArray());

    assertThat(files).containsOnlyKeys(hymn);
    assertThat(text(files.get(hymn))).isEqualTo("Long");
  }

  @Test
  void bytesThatAreNotAnArchiveAreMalformed() throws IOException {
    PortFailure failure =
        catchThrowableOfType(
            PortFailure.class, () -> ArchiveExtractor.extract("not an archive".getBytes()));

    assertThat(failure.kind()).isEqualTo(Kind.Malformed);
    assertThat(failure.code()).isEqualTo("LIBRARY_ARCHIVE_MALFORMED");
  }
}
