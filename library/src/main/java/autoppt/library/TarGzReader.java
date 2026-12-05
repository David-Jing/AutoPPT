package autoppt.library;

import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import java.io.ByteArrayInputStream;
import java.io.EOFException;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;

/**
 * A small reader of the gzipped tar archive the full download fetches (contract C11). It reads the
 * POSIX ustar layout that the file service writes: the name with its prefix, pax extended headers
 * for long paths, GNU long-name records ({@code L}, for the next entry only; {@code K} link targets
 * are read past), and the pax global header, which is skipped. The archive must end with two zero
 * blocks, and only zero padding may follow them up to the end of the gzip stream, which is read to
 * its end so its trailer is checked and every byte counts. It returns every entry's name and type,
 * and the content of every regular file whatever its size: the caller decides whether a file is too
 * large to read (review R7-03). The decompressed archive is limited to {@code maxTotalBytes}. A
 * corrupt or cut-off archive is {@code Malformed}. Nothing is written to disk here.
 */
final class TarGzReader {

  /** The type of one archive entry. */
  enum Type {
    FILE,
    FOLDER,
    LINK,
    OTHER
  }

  /**
   * One archive entry.
   *
   * @param content the file's bytes, or null for an entry that is not a regular file
   */
  record Entry(String name, Type type, long size, byte[] content) {}

  private static final int BLOCK = 512;

  private TarGzReader() {}

  static List<Entry> read(byte[] archive, long maxTotalBytes) throws PortFailure {
    try (InputStream in =
        new LimitedStream(new GZIPInputStream(new ByteArrayInputStream(archive)), maxTotalBytes)) {
      return entries(in);
    } catch (TooLarge e) {
      throw new PortFailure(Kind.Malformed, "LIBRARY_ARCHIVE_TOO_LARGE", e);
    } catch (IOException | RuntimeException e) {
      throw new PortFailure(Kind.Malformed, "LIBRARY_ARCHIVE_MALFORMED", e);
    }
  }

  private static List<Entry> entries(InputStream in) throws IOException {
    List<Entry> entries = new ArrayList<>();
    String longName = null; // from a pax or GNU long-name record, for the next entry only
    byte[] header = new byte[BLOCK];
    while (true) {
      if (!readBlock(in, header)) {
        throw new EOFException("tar archive without its end blocks");
      }
      if (isZero(header)) {
        if (!readBlock(in, header) || !isZero(header)) {
          throw new EOFException("tar archive with one end block");
        }
        drainZeroPadding(in);
        return entries;
      }
      checkSum(header);
      long size = octal(header, 124, 12);
      char flag = (char) header[156];
      if (flag == 'g') {
        skip(in, padded(size));
        continue;
      }
      if (flag == 'x') {
        String path = paxPath(readContent(in, size));
        if (path != null) {
          longName = path;
        }
        skip(in, padded(size) - size);
        continue;
      }
      if (flag == 'L' || flag == 'K') {
        // GNU long name (L) or long link target (K); link targets are never used.
        String value = gnuName(readContent(in, size));
        if (flag == 'L' && longName == null) {
          longName = value;
        }
        skip(in, padded(size) - size);
        continue;
      }
      String name = longName != null ? longName : name(header);
      longName = null;
      Type type = type(flag);
      byte[] content = null;
      if (type == Type.FILE) {
        // Kept whatever its size (the archive cap bounds it), so the caller can judge it.
        content = readContent(in, size);
        skip(in, padded(size) - size);
      } else {
        skip(in, padded(size));
      }
      entries.add(new Entry(name, type, size, content));
    }
  }

  private static Type type(char flag) {
    return switch (flag) {
      case '0', '\0', '7' -> Type.FILE;
      case '5' -> Type.FOLDER;
      case '1', '2' -> Type.LINK;
      default -> Type.OTHER;
    };
  }

  private static String name(byte[] header) {
    String name = text(header, 0, 100);
    boolean ustar = text(header, 257, 6).startsWith("ustar");
    String prefix = ustar ? text(header, 345, 155) : "";
    return prefix.isEmpty() ? name : prefix + "/" + name;
  }

  /**
   * The {@code path} record of a pax extended header ("length key=value\n" records). The length is
   * a count of bytes, so the records are cut by byte offset and each one is decoded only after it
   * has been cut out.
   */
  private static String paxPath(byte[] records) throws IOException {
    String path = null;
    int at = 0;
    while (at < records.length) {
      int space = at;
      while (space < records.length && records[space] != ' ') {
        space++;
      }
      int length = paxLength(records, at, space);
      int end = at + length;
      if (space >= records.length || end > records.length || end <= space + 1) {
        throw new IOException("bad pax record");
      }
      if (records[end - 1] != '\n') {
        throw new IOException("bad pax record");
      }
      String record = new String(records, space + 1, end - space - 2, StandardCharsets.UTF_8);
      if (record.startsWith("path=")) {
        path = record.substring("path=".length());
      }
      at = end;
    }
    return path;
  }

  private static int paxLength(byte[] records, int from, int to) throws IOException {
    if (to == from || to - from > 9) {
      throw new IOException("bad pax record");
    }
    int length = 0;
    for (int i = from; i < to; i++) {
      if (records[i] < '0' || records[i] > '9') {
        throw new IOException("bad pax record");
      }
      length = length * 10 + (records[i] - '0');
    }
    return length;
  }

  /** The name in a GNU long-name record: its content up to the first NUL. */
  private static String gnuName(byte[] content) {
    int end = 0;
    while (end < content.length && content[end] != 0) {
      end++;
    }
    return new String(content, 0, end, StandardCharsets.UTF_8);
  }

  private static void checkSum(byte[] header) throws IOException {
    long expected = octal(header, 148, 8);
    long sum = 0;
    for (int i = 0; i < BLOCK; i++) {
      sum += (i >= 148 && i < 156) ? ' ' : (header[i] & 0xff);
    }
    if (sum != expected) {
      throw new IOException("bad tar header");
    }
  }

  private static long octal(byte[] header, int offset, int length) throws IOException {
    if ((header[offset] & 0x80) != 0) {
      throw new IOException("unsupported tar number");
    }
    String text = text(header, offset, length).trim();
    if (text.isEmpty()) {
      return 0;
    }
    try {
      return Long.parseLong(text, 8);
    } catch (NumberFormatException e) {
      throw new IOException("bad tar number", e);
    }
  }

  private static String text(byte[] header, int offset, int length) {
    int end = offset;
    while (end < offset + length && header[end] != 0) {
      end++;
    }
    return new String(header, offset, end - offset, StandardCharsets.UTF_8);
  }

  private static boolean isZero(byte[] block) {
    for (byte b : block) {
      if (b != 0) {
        return false;
      }
    }
    return true;
  }

  private static long padded(long size) {
    return (size + BLOCK - 1) / BLOCK * BLOCK;
  }

  private static boolean readBlock(InputStream in, byte[] block) throws IOException {
    int read = in.readNBytes(block, 0, BLOCK);
    if (read == 0) {
      return false;
    }
    if (read < BLOCK) {
      throw new EOFException("cut-off tar header");
    }
    return true;
  }

  private static byte[] readContent(InputStream in, long size) throws IOException {
    if (size > Integer.MAX_VALUE) {
      throw new IOException("tar entry too large");
    }
    byte[] content = in.readNBytes((int) size);
    if (content.length < size) {
      throw new EOFException("cut-off tar entry");
    }
    return content;
  }

  /**
   * Reads the rest of the stream after the two end blocks. Every byte passes the counting limit, so
   * zero padding cannot hide a decompression bomb, and reading to the end makes the gzip stream
   * check its trailer. Anything but zero bytes there is not a tar archive.
   */
  private static void drainZeroPadding(InputStream in) throws IOException {
    byte[] buffer = new byte[8 * BLOCK];
    int read;
    while ((read = in.read(buffer)) >= 0) {
      for (int i = 0; i < read; i++) {
        if (buffer[i] != 0) {
          throw new IOException("data after the tar end blocks");
        }
      }
    }
  }

  private static void skip(InputStream in, long count) throws IOException {
    in.skipNBytes(count);
  }

  /** Thrown when the decompressed archive passes its limit. */
  private static final class TooLarge extends IOException {
    private static final long serialVersionUID = 1L;

    TooLarge() {
      super("archive over its limit");
    }
  }

  /** Counts the decompressed bytes and stops at the limit. */
  private static final class LimitedStream extends FilterInputStream {
    private final long limit;
    private long count;

    LimitedStream(InputStream in, long limit) {
      super(in);
      this.limit = limit;
    }

    @Override
    public int read() throws IOException {
      int b = super.read();
      if (b >= 0) {
        add(1);
      }
      return b;
    }

    @Override
    public int read(byte[] buffer, int offset, int length) throws IOException {
      int read = super.read(buffer, offset, length);
      if (read > 0) {
        add(read);
      }
      return read;
    }

    @Override
    public long skip(long n) throws IOException {
      long skipped = super.skip(n);
      add(skipped);
      return skipped;
    }

    private void add(long bytes) throws TooLarge {
      count += bytes;
      if (count > limit) {
        throw new TooLarge();
      }
    }
  }
}
