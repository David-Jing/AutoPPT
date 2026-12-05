package autoppt.library;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPOutputStream;

/**
 * Builds a small gzipped tar archive in the shape the file service sends: POSIX ustar headers and a
 * pax global header first. Test-only; it writes names of at most 100 bytes.
 */
final class TestArchive {

  private final ByteArrayOutputStream tar = new ByteArrayOutputStream();

  /** The pax global header the file service writes first, holding the commit. */
  TestArchive paxGlobalHeader(String commit) {
    String body = " comment=" + commit + "\n";
    int length = body.length() + 2;
    String record = length + body;
    if (record.length() != length) {
      record = (length + 1) + body;
    }
    return entry("pax_global_header", 'g', record.getBytes(StandardCharsets.UTF_8), "");
  }

  TestArchive folder(String name) {
    return entry(name, '5', new byte[0], "");
  }

  TestArchive file(String name, String content) {
    return entry(name, '0', content.getBytes(StandardCharsets.UTF_8), "");
  }

  TestArchive symlink(String name, String target) {
    return entry(name, '2', new byte[0], target);
  }

  /** A file whose name is given by a pax extended header, with a short name in its own header. */
  TestArchive paxNamedFile(String paxName, String headerName, String content) {
    return entry("PaxHeaders/file", 'x', TarGzReaderTest.pax("path", paxName), "")
        .file(headerName, content);
  }

  /** A file whose name is given by a GNU long-name record, with a short name in its own header. */
  TestArchive gnuNamedFile(String longName, String headerName, String content) {
    return entry("././@LongLink", 'L', (longName + "\0").getBytes(StandardCharsets.UTF_8), "")
        .file(headerName, content);
  }

  /** The archive, closed with two zero blocks and gzipped. */
  byte[] gzipped() {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try (GZIPOutputStream gzip = new GZIPOutputStream(out)) {
      gzip.write(tar.toByteArray());
      gzip.write(new byte[1024]);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return out.toByteArray();
  }

  private TestArchive entry(String name, char type, byte[] content, String link) {
    byte[] header = new byte[512];
    put(header, 0, 100, name);
    put(header, 100, 8, "0000644");
    put(header, 108, 8, "0000000");
    put(header, 116, 8, "0000000");
    put(header, 124, 12, String.format("%011o", content.length));
    put(header, 136, 12, String.format("%011o", 1_700_000_000L));
    header[156] = (byte) type;
    put(header, 157, 100, link);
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
    tar.writeBytes(header);
    tar.writeBytes(content);
    int padding = (512 - content.length % 512) % 512;
    tar.writeBytes(new byte[padding]);
    return this;
  }

  private static void put(byte[] header, int offset, int length, String value) {
    byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
    if (bytes.length > length) {
      throw new IllegalArgumentException("too long for the header field: " + value);
    }
    System.arraycopy(bytes, 0, header, offset, bytes.length);
  }
}
