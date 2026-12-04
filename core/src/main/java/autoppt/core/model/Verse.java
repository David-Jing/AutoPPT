package autoppt.core.model;

import java.util.Objects;

/** One verse of a passage: its number and its text (contract C5). */
public record Verse(int number, String text) {
  public Verse {
    Objects.requireNonNull(text, "text");
  }
}
