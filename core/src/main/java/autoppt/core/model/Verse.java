package autoppt.core.model;

import java.util.Objects;

/**
 * One verse of a passage: its number and its text (contract C5).
 *
 * @param startsChapter true when the verse is the first of a new chapter within its passage, so it
 *     starts a new slide (functional-spec R20, changed 2026-12-05); never true for a passage's
 *     first verse
 */
public record Verse(int number, String text, boolean startsChapter) {
  public Verse {
    Objects.requireNonNull(text, "text");
  }

  /** A verse in the same chapter as the one before it. */
  public Verse(int number, String text) {
    this(number, text, false);
  }
}
