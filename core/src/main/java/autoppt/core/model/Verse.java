package autoppt.core.model;

import java.util.Objects;

/**
 * One verse of a passage: its chapter, its number and its text. A new chapter within a passage
 * starts a new slide; the layout finds it by comparing chapters.
 *
 * @param chapter the chapter, taken from the ESV verse id BBCCCVVV; at least 1
 */
public record Verse(int chapter, int number, String text) {
  public Verse {
    if (chapter < 1) {
      throw new IllegalArgumentException("chapter must be at least 1");
    }
    Objects.requireNonNull(text, "text");
  }
}
