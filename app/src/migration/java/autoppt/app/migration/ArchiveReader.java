package autoppt.app.migration;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.openxml4j.opc.PackageAccess;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFSlide;

/**
 * Reads the archive of past services: the Sunday folders in date order, and in each every PPT the
 * tool reads (FR8.1, FR8.2; functional-spec W9 steps 3 and 4). One PPT is open at a time and only
 * its hymns are kept (NFR3.4). The archive is only read. Added 2026-12-30, u5-hymns-and-sharing
 * code-generation, Step 19.
 */
final class ArchiveReader {

  /**
   * What the archive holds: its hymns, the PPTs and slides that could not be read, the Sunday
   * folders with no PPT to read, and the hymns a PPT holds in two or more separate places.
   */
  record Archive(
      List<HymnCollection.CollectedHymn> hymns,
      List<String> couldNotRead,
      List<String> foldersWithNoPpt,
      List<String> hymnsInSeparatePlaces) {}

  private record SundayFolder(Path path, LocalDate date) {

    String name() {
      return path.getFileName().toString();
    }
  }

  /** One PPT's slides, and the numbers of the slides that could not be read. */
  private record Ppt(List<HymnSlides.SlideText> slides, List<Integer> unreadable) {}

  /** A PPT whose name holds one of these, in any case, is not read; "stream" covers "Streaming". */
  private static final List<String> NOT_READ =
      List.of("stream", "projected", "projection", "projector", "announcements");

  private static final DateTimeFormatter FOLDER_NAME =
      DateTimeFormatter.ofPattern("uuuu.M.d").withResolverStyle(ResolverStyle.STRICT);

  private ArchiveReader() {}

  /** Reads the whole archive and prints one line for each Sunday folder and one with the totals. */
  static Archive read(Path archive, PrintStream console) throws IOException {
    List<SundayFolder> folders = sundayFolders(archive);
    console.println("Looking for hymn titles in every PPT, then reading the lyrics by folder.");
    Set<String> countedTitles = countedTitles(folders);

    HymnCollection hymns = new HymnCollection();
    List<String> couldNotRead = new ArrayList<>();
    List<String> foldersWithNoPpt = new ArrayList<>();
    List<String> separatePlaces = new ArrayList<>();
    int pptsRead = 0;
    for (SundayFolder folder : folders) {
      List<Path> files = pptFiles(folder.path());
      if (files.isEmpty()) {
        foldersWithNoPpt.add(folder.name());
      }
      Set<String> folderHymns = new HashSet<>();
      int read = 0;
      for (Path file : files) {
        String name = folder.name() + "/" + file.getFileName();
        Optional<Ppt> ppt = open(file);
        if (ppt.isEmpty()) {
          couldNotRead.add(name);
          continue;
        }
        read++;
        HymnSlides.Found found = HymnSlides.find(ppt.get().slides(), countedTitles);
        Stream.concat(ppt.get().unreadable().stream(), found.slidesWithoutLyrics().stream())
            .sorted()
            .forEach(slide -> couldNotRead.add(name + ", slide " + slide));
        found
            .titlesInSeparatePlaces()
            .forEach(title -> separatePlaces.add(name + ": " + TitleCase.of(title)));
        for (HymnSlides.PptHymn hymn : found.hymns()) {
          hymns.add(hymn, folder.date(), Files.getLastModifiedTime(file).toInstant());
          folderHymns.add(hymn.key());
        }
      }
      pptsRead += read;
      console.println(
          folder.name()
              + ": "
              + count(read, "PPT")
              + " read, "
              + count(folderHymns.size(), "hymn"));
    }
    List<HymnCollection.CollectedHymn> collected = hymns.hymns();
    console.println(
        "Total: "
            + count(folders.size(), "Sunday folder")
            + ", "
            + count(pptsRead, "PPT")
            + " read, "
            + count(collected.size(), "hymn"));
    return new Archive(
        collected,
        List.copyOf(couldNotRead),
        List.copyOf(foldersWithNoPpt),
        List.copyOf(separatePlaces));
  }

  /** The folders named year.month.day, oldest first. Every other entry is skipped. */
  private static List<SundayFolder> sundayFolders(Path archive) throws IOException {
    try (Stream<Path> entries = Files.list(archive)) {
      return entries
          .filter(Files::isDirectory)
          .flatMap(path -> date(path).map(date -> new SundayFolder(path, date)).stream())
          .sorted(Comparator.comparing(SundayFolder::date).thenComparing(SundayFolder::path))
          .toList();
    }
  }

  private static Optional<LocalDate> date(Path folder) {
    try {
      return Optional.of(LocalDate.parse(folder.getFileName().toString(), FOLDER_NAME));
    } catch (DateTimeParseException e) {
      return Optional.empty();
    }
  }

  private static List<Path> pptFiles(Path folder) throws IOException {
    try (Stream<Path> entries = Files.list(folder)) {
      return entries.filter(Files::isRegularFile).filter(ArchiveReader::isRead).sorted().toList();
    }
  }

  /** Every .pptx but the Office lock files and the variants of the week's PPT. */
  private static boolean isRead(Path file) {
    String name = file.getFileName().toString().toLowerCase(Locale.ROOT);
    return name.endsWith(".pptx")
        && !name.startsWith("~$")
        && NOT_READ.stream().noneMatch(name::contains);
  }

  /** The first pass, for the bare titles of M2. The second pass reports what cannot be read. */
  private static Set<String> countedTitles(List<SundayFolder> folders) throws IOException {
    Set<String> titles = new HashSet<>();
    for (SundayFolder folder : folders) {
      for (Path file : pptFiles(folder.path())) {
        open(file).ifPresent(ppt -> titles.addAll(HymnSlides.countedTitles(ppt.slides())));
      }
    }
    return titles;
  }

  /** The PPT's slides, or empty when the file cannot be read. It is opened read only. */
  private static Optional<Ppt> open(Path file) {
    try (OPCPackage pack = OPCPackage.open(file.toFile(), PackageAccess.READ)) {
      List<HymnSlides.SlideText> slides = new ArrayList<>();
      List<Integer> unreadable = new ArrayList<>();
      int number = 0;
      for (XSLFSlide slide : new XMLSlideShow(pack).getSlides()) {
        number++;
        try {
          slides.add(HymnSlides.read(slide, number));
        } catch (RuntimeException e) {
          unreadable.add(number);
        }
      }
      return Optional.of(new Ppt(slides, unreadable));
    } catch (Exception e) {
      // A damaged file can fail in many ways inside POI; the report lists it and the rest go on.
      return Optional.empty();
    }
  }

  private static String count(int number, String thing) {
    return number + " " + thing + (number == 1 ? "" : "s");
  }
}
