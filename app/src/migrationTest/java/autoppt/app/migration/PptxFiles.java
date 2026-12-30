package autoppt.app.migration;

import java.awt.Rectangle;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.List;
import org.apache.poi.xslf.usermodel.SlideLayout;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xslf.usermodel.XSLFTextParagraph;
import org.apache.poi.xslf.usermodel.XSLFTextShape;

/**
 * Small PPTX files built with POI for the migration's tests, so no binary file is committed. A
 * paragraph holding {@code \n} gets a line break there, as Shift+Enter gives in PowerPoint.
 */
final class PptxFiles {

  /** A slide to build: a title, and the body paragraphs or a loose text box instead. */
  record SlideSpec(String title, List<String> body, boolean looseTextBox) {}

  private PptxFiles() {}

  /** A title and text slide with these paragraphs. */
  static SlideSpec slide(String title, String... paragraphs) {
    return new SlideSpec(title, List.of(paragraphs), false);
  }

  /** A slide whose text is in a text box of its own, not in the body placeholder. */
  static SlideSpec looseSlide(String title, String text) {
    return new SlideSpec(title, List.of(text), true);
  }

  static Path write(Path file, SlideSpec... slides) throws IOException {
    Files.createDirectories(file.getParent());
    try (XMLSlideShow show = new XMLSlideShow();
        OutputStream out = Files.newOutputStream(file)) {
      for (SlideSpec spec : slides) {
        add(show, spec);
      }
      show.write(out);
    }
    return file;
  }

  /** Writes the file and sets when it was last changed. */
  static Path write(Path file, Instant changed, SlideSpec... slides) throws IOException {
    write(file, slides);
    Files.setLastModifiedTime(file, FileTime.from(changed));
    return file;
  }

  private static void add(XMLSlideShow show, SlideSpec spec) {
    SlideLayout layout =
        spec.looseTextBox() ? SlideLayout.TITLE_ONLY : SlideLayout.TITLE_AND_CONTENT;
    XSLFSlide slide = show.createSlide(show.getSlideMasters().get(0).getLayout(layout));
    slide.getPlaceholder(0).setText(spec.title());
    XSLFTextShape box;
    if (spec.looseTextBox()) {
      box = slide.createTextBox();
      box.setAnchor(new Rectangle(50, 150, 600, 300));
    } else {
      box = slide.getPlaceholder(1);
    }
    box.clearText();
    for (String text : spec.body()) {
      XSLFTextParagraph paragraph = box.addNewTextParagraph();
      String[] lines = text.split("\n", -1);
      for (int i = 0; i < lines.length; i++) {
        if (i > 0) {
          paragraph.addLineBreak();
        }
        if (!lines[i].isEmpty()) {
          paragraph.addNewTextRun().setText(lines[i]);
        }
      }
    }
  }
}
