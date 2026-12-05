package autoppt.library;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.testing.U2;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.Test;

/**
 * The archive reader against cut-off, oversized and long-name archives (review R7-01 and R7-02).
 * The first probes are the Step 7 reviewer's, kept as written apart from the caps.
 */
@U2
class TarGzReaderTest {

  private static final int BLOCK = 512;
  private static final long CAP = 50L * 1024 * 1024;
  private static final long SMALL_CAP = 64 * 1024;

  // ------------------------------------------------------------------ R7-01: archive end

  @Test
  void rejectsTarThatEndsWithoutTwoZeroBlocks() {
    byte[] raw = entry("root/hymns/a.md", '0', bytes("x"));

    assertMalformed(gzip(raw), CAP, "LIBRARY_ARCHIVE_MALFORMED");
  }

  @Test
  void rejectsTarThatEndsAfterOneZeroBlock() {
    byte[] raw = concat(entry("root/hymns/a.md", '0', bytes("x")), new byte[BLOCK]);

    assertMalformed(gzip(raw), CAP, "LIBRARY_ARCHIVE_MALFORMED");
  }

  @Test
  void acceptsTwoZeroBlocksAndTheZeroPaddingAfterThem() throws Exception {
    byte[] file = entry("root/hymns/a.md", '0', bytes("x"));

    List<TarGzReader.Entry> closed = read(gzip(concat(file, new byte[2 * BLOCK])), CAP);
    // GNU tar pads the archive to a 10 KB record with more zero blocks.
    List<TarGzReader.Entry> padded = read(gzip(concat(file, new byte[20 * BLOCK])), CAP);

    assertThat(closed)
        .singleElement()
        .satisfies(e -> assertThat(e.name()).isEqualTo("root/hymns/a.md"));
    assertThat(padded).hasSize(1);
  }

  @Test
  void rejectsNonZeroContentAfterTheEndBlocks() {
    byte[] trailing = new byte[BLOCK];
    trailing[100] = 'x';
    byte[] raw = concat(entry("root/hymns/a.md", '0', bytes("x")), new byte[2 * BLOCK], trailing);

    assertMalformed(gzip(raw), CAP, "LIBRARY_ARCHIVE_MALFORMED");
  }

  @Test
  void rejectsAGzipStreamWithItsTrailerCutOff() {
    byte[] whole = gzip(concat(entry("root/hymns/a.md", '0', bytes("x")), new byte[2 * BLOCK]));
    byte[] cut = Arrays.copyOf(whole, whole.length - 4);

    assertMalformed(cut, CAP, "LIBRARY_ARCHIVE_MALFORMED");
  }

  @Test
  void countsTrailingDecompressedBytesAgainstArchiveCap() {
    byte[] raw = new byte[50 * 1024 * 1024 + 1];

    assertMalformed(gzip(raw), CAP, "LIBRARY_ARCHIVE_TOO_LARGE");
  }

  @Test
  void aCompressedBombPastTheCapAfterTheEndBlocksIsTooLarge() {
    byte[] file = entry("root/hymns/a.md", '0', bytes("x"));
    byte[] raw = concat(file, new byte[(int) SMALL_CAP - file.length + 1]);

    assertMalformed(gzip(raw), SMALL_CAP, "LIBRARY_ARCHIVE_TOO_LARGE");
  }

  @Test
  void anArchiveOfExactlyTheCapIsAccepted() throws Exception {
    byte[] file = entry("root/hymns/a.md", '0', bytes("x"));
    byte[] raw = concat(file, new byte[(int) SMALL_CAP - file.length]);
    assertThat(raw).hasSize((int) SMALL_CAP);

    assertThat(read(gzip(raw), SMALL_CAP)).hasSize(1);
  }

  @Test
  void anArchiveOfExactlyFiftyMegabytesIsAcceptedWithTheRealCap() throws Exception {
    byte[] file = entry("root/hymns/a.md", '0', bytes("x"));
    byte[] raw = concat(file, new byte[(int) CAP - file.length]);

    assertThat(read(gzip(raw), CAP)).hasSize(1);
  }

  // ------------------------------------------------------------------ R7-02: long names

  @Test
  void anAsciiPaxPathNamesTheFollowingEntry() throws Exception {
    String longName = "root/hymns/" + "a-very-long-folder-name/".repeat(6) + "hymn.md";
    byte[] raw =
        concat(
            entry("PaxHeaders/hymn.md", 'x', pax("mtime", "1700000000", "path", longName)),
            entry("root/hymns/truncated.md", '0', bytes("x")),
            entry("root/hymns/next.md", '0', bytes("y")),
            new byte[2 * BLOCK]);

    assertThat(read(gzip(raw), CAP))
        .extracting(TarGzReader.Entry::name)
        .containsExactly(longName, "root/hymns/next.md");
  }

  @Test
  void aNonAsciiPaxPathIsSlicedByBytesAndDecodedWhole() throws Exception {
    String longName = "root/hymns/" + "Großer Gott, wir loben dich é ü ö/".repeat(4) + "hymn.md";
    byte[] raw =
        concat(
            entry("PaxHeaders/hymn.md", 'x', pax("path", longName, "comment", "naïve café")),
            entry("root/hymns/truncated.md", '0', bytes("x")),
            new byte[2 * BLOCK]);

    assertThat(read(gzip(raw), CAP))
        .singleElement()
        .satisfies(e -> assertThat(e.name()).isEqualTo(longName));
  }

  @Test
  void aPaxRecordLongerThanItsHeaderIsMalformed() {
    byte[] records = bytes("99 path=root/hymns/a.md\n");
    byte[] raw =
        concat(
            entry("PaxHeaders/a.md", 'x', records),
            entry("root/hymns/a.md", '0', bytes("x")),
            new byte[2 * BLOCK]);

    assertMalformed(gzip(raw), CAP, "LIBRARY_ARCHIVE_MALFORMED");
  }

  @Test
  void appliesGnuLongNameToTheFollowingEntry() throws Exception {
    String longName = "root/config/" + "segment/".repeat(15) + "app.yaml";
    ByteArrayOutputStream tar = new ByteArrayOutputStream();
    tar.writeBytes(entry("././@LongLink", 'L', bytes(longName + "\0")));
    tar.writeBytes(entry("root/config/truncated", '0', bytes("schemaVersion: 1\n")));
    tar.writeBytes(new byte[1024]);

    List<TarGzReader.Entry> entries = read(gzip(tar.toByteArray()), CAP);

    assertThat(entries)
        .anyMatch(e -> e.type() == TarGzReader.Type.FILE && e.name().equals(longName));
  }

  @Test
  void aGnuLongNameAppliesOnlyToTheNextEntryAndLongLinkRecordsAreNotListed() throws Exception {
    String longName = "root/hymns/" + "long-segment/".repeat(10) + "a.md";
    String longTarget = "../" + "elsewhere/".repeat(12) + "secrets.json";
    byte[] raw =
        concat(
            entry("././@LongLink", 'L', bytes(longName + "\0")),
            entry("root/hymns/truncated-a.md", '0', bytes("a")),
            entry("root/hymns/b.md", '0', bytes("b")),
            entry("././@LongLink", 'K', bytes(longTarget + "\0")),
            entry("root/hymns/link.md", '2', new byte[0]),
            entry("root/hymns/c.md", '0', bytes("c")),
            new byte[2 * BLOCK]);

    List<TarGzReader.Entry> entries = read(gzip(raw), CAP);

    assertThat(entries)
        .extracting(TarGzReader.Entry::name, TarGzReader.Entry::type)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple(longName, TarGzReader.Type.FILE),
            org.assertj.core.groups.Tuple.tuple("root/hymns/b.md", TarGzReader.Type.FILE),
            org.assertj.core.groups.Tuple.tuple("root/hymns/link.md", TarGzReader.Type.LINK),
            org.assertj.core.groups.Tuple.tuple("root/hymns/c.md", TarGzReader.Type.FILE));
  }

  // ------------------------------------------------------------------ helpers

  /** Pax extended-header records; each record's length counts its own bytes. */
  static byte[] pax(String... keysAndValues) {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    for (int i = 0; i < keysAndValues.length; i += 2) {
      int body = bytes(" " + keysAndValues[i] + "=" + keysAndValues[i + 1] + "\n").length;
      int length = body + Integer.toString(body).length();
      if (Integer.toString(length).length() != Integer.toString(body).length()) {
        length++;
      }
      out.writeBytes(bytes(length + " " + keysAndValues[i] + "=" + keysAndValues[i + 1] + "\n"));
    }
    return out.toByteArray();
  }

  private static List<TarGzReader.Entry> read(byte[] archive, long cap) throws PortFailure {
    return TarGzReader.read(archive, cap);
  }

  private static void assertMalformed(byte[] archive, long cap, String code) {
    PortFailure failure = catchThrowableOfType(PortFailure.class, () -> read(archive, cap));
    assertThat(failure).as("the archive is refused").isNotNull();
    assertThat(failure.kind()).isEqualTo(Kind.Malformed);
    assertThat(failure.code()).isEqualTo(code);
  }

  static byte[] bytes(String text) {
    return text.getBytes(StandardCharsets.UTF_8);
  }

  static byte[] concat(byte[]... parts) {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    for (byte[] part : parts) {
      out.writeBytes(part);
    }
    return out.toByteArray();
  }

  /** One tar entry: a ustar header and its content padded to whole blocks. */
  static byte[] entry(String name, char type, byte[] content) {
    byte[] header = new byte[BLOCK];
    put(header, 0, 100, name);
    put(header, 100, 8, "0000644");
    put(header, 108, 8, "0000000");
    put(header, 116, 8, "0000000");
    put(header, 124, 12, String.format("%011o", content.length));
    put(header, 136, 12, String.format("%011o", 1_700_000_000L));
    header[156] = (byte) type;
    put(header, 257, 6, "ustar");
    put(header, 263, 2, "00");
    for (int i = 148; i < 156; i++) {
      header[i] = ' ';
    }
    long sum = 0;
    for (byte b : header) {
      sum += b & 0xff;
    }
    put(header, 148, 8, String.format("%06o", sum));
    header[155] = ' ';
    return concat(header, content, new byte[(BLOCK - content.length % BLOCK) % BLOCK]);
  }

  private static void put(byte[] target, int offset, int length, String value) {
    byte[] bytes = bytes(value);
    if (bytes.length > length) {
      throw new IllegalArgumentException("too long");
    }
    System.arraycopy(bytes, 0, target, offset, bytes.length);
  }

  static byte[] gzip(byte[] raw) {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try (GZIPOutputStream gzip = new GZIPOutputStream(out)) {
      gzip.write(raw);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return out.toByteArray();
  }
}
