package autoppt.app.migration;

import static autoppt.app.migration.PptxFiles.looseSlide;
import static autoppt.app.migration.PptxFiles.slide;
import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.model.HymnBlock;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.apache.poi.xslf.usermodel.SlideLayout;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HymnSlidesTest {

  @TempDir Path temp;

  @Test
  void aSlidesBodyGivesABlockForEachPartBetweenEmptyParagraphs() throws IOException {
    HymnSlides.Found found =
        find(
            slide(
                "LOVE INCARNATE (1/1)",
                "  Love incarnate,  ",
                "love divine\nfrom above (x2)\u00a0",
                "",
                "Praise His name"));

    assertThat(found.hymns())
        .containsExactly(
            new HymnSlides.PptHymn(
                "loveincarnate",
                "LOVE INCARNATE",
                List.of(
                    block("Love incarnate,", "love divine", "from above (x2)"),
                    block("Praise His name"))));
  }

  @Test
  void aWrongCounterOnFiveSlidesStillGivesOneHymnWithEveryChorus() throws IOException {
    HymnSlides.Found found =
        find(
            slide("HE WILL HOLD ME FAST (1/1)", "Verse one"),
            slide("HE WILL HOLD ME FAST (1/1)", "Chorus"),
            slide("He will hold me fast! (1/1)", "Verse two"),
            slide("HE WILL HOLD ME FAST (1/1)", "Chorus"),
            slide("HE WILL HOLD ME FAST ( 5 / 5 )", "Chorus"));

    assertThat(found.hymns()).hasSize(1);
    assertThat(found.hymns().get(0).title()).isEqualTo("HE WILL HOLD ME FAST");
    assertThat(found.hymns().get(0).blocks())
        .containsExactly(
            block("Verse one"),
            block("Chorus"),
            block("Verse two"),
            block("Chorus"),
            block("Chorus"));
  }

  @Test
  void twoHymnsOnAdjacentSlidesStayTwo() throws IOException {
    HymnSlides.Found found =
        find(
            slide("WELCOME", "Please keep silent"),
            slide("AMAZING GRACE (1/2)", "Amazing grace"),
            slide("AMAZING GRACE (2/2)", "Twas grace"),
            slide("BE THOU MY VISION (1/1)", "Be thou my vision"),
            slide("SERMON", "Not a hymn"));

    assertThat(found.hymns())
        .extracting(HymnSlides.PptHymn::title)
        .containsExactly("AMAZING GRACE", "BE THOU MY VISION");
    assertThat(found.hymns().get(0).blocks())
        .containsExactly(block("Amazing grace"), block("Twas grace"));
  }

  @Test
  void aBareTitleIsAHymnOnlyWhenItHasACounterSomewhere() throws IOException {
    List<HymnSlides.SlideText> slides =
        read(slide("DOXOLOGY", "Praise God"), slide("BENEDICTION", "The Lord bless you"));

    HymnSlides.Found found = HymnSlides.find(slides, Set.of("doxology"));

    assertThat(found.hymns()).extracting(HymnSlides.PptHymn::title).containsExactly("DOXOLOGY");
    assertThat(HymnSlides.countedTitles(slides)).isEmpty();
  }

  @Test
  void aHymnSlideWithNoLyricsIsListed() throws IOException {
    HymnSlides.Found found =
        find(slide("AMAZING GRACE (1/2)", "Amazing grace"), looseSlide("AMAZING GRACE (2/2)", ""));

    assertThat(found.slidesWithoutLyrics()).containsExactly(2);
    assertThat(found.hymns().get(0).blocks()).containsExactly(block("Amazing grace"));
  }

  /** As a slide exported from Google Slides: a title placeholder, and no body placeholder. */
  @Test
  void withNoBodyTheLyricsAreTheTextBoxWithTheMostText() throws IOException {
    try (XMLSlideShow show = new XMLSlideShow()) {
      XSLFSlide slide =
          show.createSlide(show.getSlideMasters().get(0).getLayout(SlideLayout.TITLE_ONLY));
      slide.getPlaceholder(0).setText("WHAT A BEAUTIFUL NAME (1/8)");
      slide.createTextBox().setText("Hillsong");
      slide.createTextBox().setText("You were the Word at the beginning\nOne with God");

      HymnSlides.SlideText text = HymnSlides.read(slide, 1);
      HymnSlides.Found found = HymnSlides.find(List.of(text), Set.of());

      assertThat(found.hymns().get(0).blocks())
          .containsExactly(block("You were the Word at the beginning", "One with God"));
      assertThat(found.slidesWithoutLyrics()).isEmpty();
    }
  }

  @Test
  void aChorusSungAgainLaterDoesNotReplaceTheHymn() throws IOException {
    HymnSlides.Found found =
        find(
            slide("AMAZING GRACE (1/2)", "Amazing grace"),
            slide("AMAZING GRACE (2/2)", "Twas grace"),
            slide("SERMON", "Not a hymn"),
            slide("AMAZING GRACE (1/1)", "Twas grace"));

    assertThat(found.hymns()).hasSize(1);
    assertThat(found.hymns().get(0).blocks())
        .containsExactly(block("Amazing grace"), block("Twas grace"));
  }

  @Test
  void aFullWidthCounterCountsAsAPlainOne() throws IOException {
    HymnSlides.Found found =
        find(
            slide("奇異恩典\uFF081/2\uFF09", "奇異恩典"),
            slide("奇異恩典 \uFF08\uFF12\uFF0F\uFF12\uFF09", "何等甘甜"));

    assertThat(found.hymns())
        .containsExactly(
            new HymnSlides.PptHymn("奇異恩典", "奇異恩典", List.of(block("奇異恩典"), block("何等甘甜"))));
  }

  @Test
  void aTitleSungInTwoSeparatePlacesIsNamed() throws IOException {
    HymnSlides.Found found =
        find(
            slide("AMAZING GRACE (1/2)", "Amazing grace"),
            slide("BE THOU MY VISION (1/1)", "Be thou my vision"),
            slide("Amazing Grace! (2/2)", "Twas grace"));

    assertThat(found.titlesInSeparatePlaces()).containsExactly("Amazing Grace!");
    assertThat(
            find(slide("DOXOLOGY (1/2)", "Praise"), slide("DOXOLOGY (2/2)", "Amen"))
                .titlesInSeparatePlaces())
        .isEmpty();
  }

  private HymnSlides.Found find(PptxFiles.SlideSpec... specs) throws IOException {
    List<HymnSlides.SlideText> slides = read(specs);
    return HymnSlides.find(slides, HymnSlides.countedTitles(slides));
  }

  /** Builds the PPT and reads its slides back. */
  private List<HymnSlides.SlideText> read(PptxFiles.SlideSpec... specs) throws IOException {
    Path file = PptxFiles.write(temp.resolve("Regular.pptx"), specs);
    List<HymnSlides.SlideText> slides = new ArrayList<>();
    try (InputStream in = Files.newInputStream(file);
        XMLSlideShow show = new XMLSlideShow(in)) {
      for (XSLFSlide slide : show.getSlides()) {
        slides.add(HymnSlides.read(slide, slides.size() + 1));
      }
    }
    return slides;
  }

  private static HymnBlock block(String... lines) {
    return new HymnBlock(List.of(lines));
  }
}
