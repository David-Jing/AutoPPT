package autoppt.app.migration;

import static autoppt.app.migration.PptxFiles.looseSlide;
import static autoppt.app.migration.PptxFiles.slide;
import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.model.HymnBlock;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ArchiveReaderTest {

  @TempDir Path archive;

  private final ByteArrayOutputStream printed = new ByteArrayOutputStream();

  @Test
  void readsEveryPptButTheOtherVariantsAndListsAFolderWithNone() throws IOException {
    Path june = archive.resolve("2024.6.2");
    PptxFiles.write(june.resolve("Regular.pptx"), slide("AMAZING GRACE (1/1)", "old words"));
    PptxFiles.write(june.resolve("Regular-Stream.pptx"), slide("FROM STREAM (1/1)", "x"));
    PptxFiles.write(june.resolve("PROJECTED.pptx"), slide("FROM PROJECTED (1/1)", "x"));
    Path july = archive.resolve("2024.7.7");
    PptxFiles.write(
        july.resolve("Worship-2024.7.7.pptx"), slide("AMAZING GRACE (1/1)", "new words"));
    PptxFiles.write(july.resolve("Announcements v2.pptx"), slide("FROM NOTICES (1/1)", "x"));
    PptxFiles.write(july.resolve("~$Worship-2024.7.7.pptx"), slide("FROM LOCK (1/1)", "x"));
    Path august = archive.resolve("2024.8.4");
    PptxFiles.write(august.resolve("streaming copy.pptx"), slide("FROM STREAMING (1/1)", "x"));
    PptxFiles.write(august.resolve("for the projector.pptx"), slide("FROM PROJECTOR (1/1)", "x"));
    PptxFiles.write(august.resolve("Projection.pptx"), slide("FROM PROJECTION (1/1)", "x"));
    PptxFiles.write(archive.resolve("OBS").resolve("Regular.pptx"), slide("FROM OBS (1/1)", "x"));
    PptxFiles.write(archive.resolve("Template.pptx"), slide("FROM TEMPLATE (1/1)", "x"));

    ArchiveReader.Archive read = ArchiveReader.read(archive, console());

    assertThat(read.hymns())
        .containsExactly(
            new HymnCollection.CollectedHymn(
                "AMAZING GRACE",
                blocks("new words"),
                LocalDate.of(2024, 7, 7),
                List.of("AMAZING GRACE"),
                List.of(LocalDate.of(2024, 6, 2))));
    assertThat(read.foldersWithNoPpt()).containsExactly("2024.8.4");
    assertThat(read.couldNotRead()).isEmpty();
    assertThat(printed.toString(StandardCharsets.UTF_8).lines())
        .containsExactly(
            "Looking for hymn titles in every PPT, then reading the lyrics by folder.",
            "2024.6.2: 1 PPT read, 1 hymn",
            "2024.7.7: 1 PPT read, 1 hymn",
            "2024.8.4: 0 PPTs read, 0 hymns",
            "Total: 3 Sunday folders, 2 PPTs read, 1 hymn");
  }

  @Test
  void aBrokenPptAndAnUnreadableSlideAreListedWhileTheRestGoOn() throws IOException {
    Path folder = archive.resolve("2024.7.7");
    PptxFiles.write(
        folder.resolve("Regular.pptx"),
        slide("WELCOME", "Please keep silent"),
        looseSlide("AMAZING GRACE (1/2)", "in a text box"),
        slide("AMAZING GRACE (2/2)", "Twas grace"));
    Files.writeString(folder.resolve("Regular 2.pptx"), "not a PPT");

    ArchiveReader.Archive read = ArchiveReader.read(archive, console());

    assertThat(read.couldNotRead())
        .containsExactly("2024.7.7/Regular 2.pptx", "2024.7.7/Regular.pptx, slide 2");
    assertThat(read.hymns())
        .extracting(HymnCollection.CollectedHymn::blocks)
        .containsExactly(blocks("Twas grace"));
    assertThat(read.foldersWithNoPpt()).isEmpty();
  }

  @Test
  void findsHymnsWhereverTheyAreAndBareTitlesSeenWithACounterElsewhere() throws IOException {
    // The order of the service changed in mid-2024; a one-slide hymn has no counter.
    PptxFiles.write(
        archive.resolve("2024.6.2").resolve("Regular.pptx"),
        slide("DOXOLOGY", "Praise God"),
        slide("NEVER COUNTED", "not found"),
        slide("OPENING PASSAGE", "John 8:12"),
        slide("AMAZING GRACE (1/1)", "Amazing grace"));
    PptxFiles.write(
        archive.resolve("2024.7.7").resolve("Regular.pptx"),
        slide("BE THOU MY VISION (1/1)", "Be thou my vision"),
        slide("SERMON", "Not a hymn"),
        slide("CATECHISM", "Q and A"),
        slide("DOXOLOGY (1/1)", "Praise God from whom"));

    ArchiveReader.Archive read = ArchiveReader.read(archive, console());

    assertThat(read.hymns())
        .extracting(HymnCollection.CollectedHymn::title)
        .containsExactly("DOXOLOGY", "AMAZING GRACE", "BE THOU MY VISION");
    assertThat(read.hymns().get(0).blocks()).isEqualTo(blocks("Praise God from whom"));
    assertThat(read.hymns().get(0).differingDates()).containsExactly(LocalDate.of(2024, 6, 2));
  }

  @Test
  void ofTwoPptsInOneFolderTheOneChangedLastWins() throws IOException {
    Path folder = archive.resolve("2024.7.7");
    PptxFiles.write(
        folder.resolve("Regular.pptx"),
        Instant.parse("2024-07-06T10:00:00Z"),
        slide("AMAZING GRACE (1/1)", "corrected words"));
    PptxFiles.write(
        folder.resolve("Regular 2.pptx"),
        Instant.parse("2024-07-05T10:00:00Z"),
        slide("AMAZING GRACE (1/1)", "first words"));

    ArchiveReader.Archive read = ArchiveReader.read(archive, console());

    assertThat(read.hymns())
        .extracting(HymnCollection.CollectedHymn::blocks)
        .containsExactly(blocks("corrected words"));
    assertThat(printed.toString(StandardCharsets.UTF_8)).contains("2024.7.7: 2 PPTs read, 1 hymn");
  }

  private PrintStream console() {
    return new PrintStream(printed, true, StandardCharsets.UTF_8);
  }

  private static List<HymnBlock> blocks(String line) {
    return List.of(new HymnBlock(List.of(line)));
  }
}
