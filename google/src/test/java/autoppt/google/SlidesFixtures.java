package autoppt.google;

import java.util.List;

/**
 * A small template as {@code presentations.get} returns it (Slides API shapes), with the tags of
 * contract C10 in the speaker notes. A copy of the template has the same object ids.
 *
 * <ul>
 *   <li>s1 {@code autoppt:title-text 2}: {@code {Title}} (600 x 80 pt, 40 pt Century Gothic),
 *       {@code {Text}} (720 x 360 pt in EMU, 28 pt Century Gothic), and a group with a picture and
 *       a caption
 *   <li>s2 and s3 {@code autoppt:hymn-background}: a {@code {Text}} with no font size
 *   <li>s4 {@code autoppt:schedule}: one table, as on the real template: {@code {Date}} in its
 *       first row's first cell, beside an empty cell, then the roles. No shape holds {@code {Date}}
 *       (Changed 2026-12-25, u4-service-builder code-generation, Step 20 demo fix).
 *   <li>s5: no notes at all
 *   <li>s6 {@code autoppt:title-text 2} again, so the tag is not unique
 * </ul>
 */
final class SlidesFixtures {

  private SlidesFixtures() {}

  static String template() {
    return """
        {"presentationId": "t1", "slides": [
          {"objectId": "s1",
           "pageElements": [
             %s,
             %s,
             {"objectId": "grp1", "elementGroup": {"children": [
               {"objectId": "logo1", "size": %s, "image": {}},
               %s]}}],
           "slideProperties": %s},
          {"objectId": "s2", "pageElements": [%s], "slideProperties": %s},
          {"objectId": "s3", "pageElements": [%s], "slideProperties": %s},
          {"objectId": "s4",
           "pageElements": [
             {"objectId": "tbl4", "table": {"rows": 4, "columns": 2, "tableRows": [
               {"tableCells": [%s, %s]},
               {"tableCells": [%s, %s]},
               {"tableCells": [%s, %s]},
               {"tableCells": [%s, %s]}]}}],
           "slideProperties": %s},
          {"objectId": "s5", "pageElements": []},
          {"objectId": "s6", "pageElements": [], "slideProperties": %s}
        ]}
        """
        .formatted(
            shape("title1", size(600, 80, "PT"), "{Title}\\n", 40.0, "Century Gothic"),
            shape("body1", size(9_144_000, 4_572_000, "EMU"), "{Text}\\n", 28.0, "Century Gothic"),
            size(100, 100, "PT"),
            shape("cap1", size(200, 40, "PT"), "Church\\n", 12.0, "Arial"),
            notes("n1", "autoppt:title-text 2\\nSay hello\\n"),
            shape("body2", size(700, 300, "PT"), "{Text}\\n", null, null),
            notes("n2", "autoppt:hymn-background\\n"),
            shape("body3", size(700, 300, "PT"), "{Text}\\n", null, null),
            notes("n3", "autoppt:hymn-background\\n"),
            cell(0, 0, "Next week {Date}\\n"),
            cell(0, 1, ""),
            cell(1, 0, "Preacher\\n"),
            cell(1, 1, "{Preacher}\\n"),
            cell(2, 0, "Worship Leader\\n"),
            cell(2, 1, "{Worship Leader}\\n"),
            cell(3, 0, "Notes\\n"),
            cell(3, 1, "none\\n"),
            notes("n4", "autoppt:schedule\\n"),
            notes("n6", "  autoppt:title-text 2  \\n"));
  }

  /**
   * A presentation with one slide tagged {@code autoppt:title-text 2} whose {@code {Text}} shape is
   * a placeholder with the given parent, plus the given layouts and masters (JSON arrays' items).
   */
  static String inheriting(String textShape, String layouts, String masters) {
    return """
        {"presentationId": "t1",
         "slides": [{"objectId": "s1", "pageElements": [%s], "slideProperties": %s}],
         "layouts": [{"objectId": "l1", "pageType": "LAYOUT", "pageElements": [%s]}],
         "masters": [{"objectId": "m1", "pageType": "MASTER", "pageElements": [%s]}]}
        """
        .formatted(textShape, notes("n1", "autoppt:title-text 2\\n"), layouts, masters);
  }

  /**
   * A slide's {@code {Text}} placeholder shape: BODY index 1 whose parent is {@code parentId} (none
   * when null), with one run in the given style.
   */
  static String childPlaceholder(String id, String size, String parentId, String runStyle) {
    return childPlaceholder(id, size, parentId, runStyle, "{}");
  }

  /** As {@link #childPlaceholder(String, String, String, String)}, with a paragraph style. */
  static String childPlaceholder(
      String id, String size, String parentId, String runStyle, String paragraphStyle) {
    String parent = parentId == null ? "" : ", \"parentObjectId\": \"" + parentId + "\"";
    return """
        {"objectId": "%s", "size": %s,
         "transform": {"scaleX": 1, "scaleY": 1, "unit": "EMU"},
         "shape": {"shapeType": "TEXT_BOX",
           "placeholder": {"type": "BODY", "index": 1%s},
           "text": {"textElements": [
             {"endIndex": 7, "paragraphMarker": {"style": %s}},
             {"endIndex": 7, "textRun": {"content": "{Text}\\n", "style": %s}}]}}}"""
        .formatted(id, size, parent, paragraphStyle, runStyle);
  }

  /** A paragraph style with only {@code lineSpacing} (percent) set; null leaves it unset. */
  static String lineSpacing(Double percent) {
    return percent == null ? "{}" : "{\"lineSpacing\": " + percent + "}";
  }

  /**
   * A layout or master placeholder as the Slides API returns it: one paragraph marker and one
   * newline run per list level, the run of level n styled with {@code levelStyles[n]}.
   */
  static String parentPlaceholder(String id, String parentId, String... levelStyles) {
    return parentPlaceholder(id, parentId, new String[0], levelStyles);
  }

  /**
   * As {@link #parentPlaceholder(String, String, String...)}, the paragraph marker of level n
   * styled with {@code paragraphStyles[n]} ({@code {}} past the end of the array). A zero index or
   * level is left out, as the API does (Changed 2026-12-25, u4-service-builder code-generation,
   * Step 20 review fixes).
   */
  static String parentPlaceholder(
      String id, String parentId, String[] paragraphStyles, String... levelStyles) {
    String parent = parentId == null ? "" : ", \"parentObjectId\": \"" + parentId + "\"";
    StringBuilder elements = new StringBuilder();
    for (int level = 0; level < levelStyles.length; level++) {
      if (level > 0) {
        elements.append(",\n");
      }
      String start = level == 0 ? "" : "\"startIndex\": " + level + ", ";
      elements
          .append('{')
          .append(start)
          .append("\"endIndex\": ")
          .append(level + 1)
          .append(", \"paragraphMarker\": {\"style\": ")
          .append(level < paragraphStyles.length ? paragraphStyles[level] : "{}")
          .append(", \"bullet\": {")
          .append(level == 0 ? "" : "\"nestingLevel\": " + level)
          .append("}}},\n{")
          .append(start)
          .append("\"endIndex\": ")
          .append(level + 1)
          .append(", \"textRun\": {\"content\": \"\\n\", \"style\": ")
          .append(levelStyles[level])
          .append("}}");
    }
    return """
        {"objectId": "%s", "size": %s,
         "shape": {"shapeType": "TEXT_BOX",
           "placeholder": {"type": "BODY", "index": 1%s},
           "text": {"textElements": [%s]}}}"""
        .formatted(id, size(10_607_200, 4_069_200, "EMU"), parent, elements);
  }

  /** A text style with only the given fields set; null leaves a field unset (inherited). */
  static String style(Double fontSize, String family, Boolean bold) {
    List<String> fields = new java.util.ArrayList<>();
    if (fontSize != null) {
      fields.add("\"fontSize\": {\"magnitude\": " + fontSize + ", \"unit\": \"PT\"}");
    }
    if (family != null) {
      fields.add("\"fontFamily\": \"" + family + "\"");
    }
    if (bold != null) {
      fields.add("\"bold\": " + bold);
    }
    return "{" + String.join(", ", fields) + "}";
  }

  /**
   * A text style with a {@code weightedFontFamily} (family and weight) and the other given fields;
   * null leaves a field unset (inherited).
   */
  static String weightedStyle(Double fontSize, String family, int weight, Boolean bold) {
    List<String> fields = new java.util.ArrayList<>();
    if (fontSize != null) {
      fields.add("\"fontSize\": {\"magnitude\": " + fontSize + ", \"unit\": \"PT\"}");
    }
    fields.add(
        "\"weightedFontFamily\": {\"fontFamily\": \"" + family + "\", \"weight\": " + weight + "}");
    if (bold != null) {
      fields.add("\"bold\": " + bold);
    }
    return "{" + String.join(", ", fields) + "}";
  }

  /**
   * The {@code {Text}} slide of the v3 "Source Worship Slide - Regular" template, shaped from its
   * PowerPoint export: positions and styles only, no slide text. Slide 3's body placeholder (box
   * 9777600 x 3889800 EMU) sets 30 pt bold on its run and no font; layout 2 ("OBJECT") leaves its
   * body placeholder's level styles empty; master 1's body placeholder sets Century Gothic, 22 pt,
   * not bold at level 0 (20, 18, then 16 pt deeper). The object ids follow the export's "Google
   * Shape;297;p39", ";25;p3" and ";12;p1" names. How Google's import stores the master's level
   * styles is assumed to follow the Slides API's parent placeholder shape.
   */
  static String sourceWorshipRegular() {
    String master =
        parentPlaceholder(
            "p1_i12",
            null,
            style(22.0, "Century Gothic", false),
            style(20.0, "Century Gothic", false),
            style(18.0, "Century Gothic", false),
            style(16.0, "Century Gothic", false),
            style(16.0, "Century Gothic", false),
            style(16.0, "Century Gothic", false),
            style(16.0, "Century Gothic", false),
            style(16.0, "Century Gothic", false));
    String layout =
        parentPlaceholder("p3_i25", "p1_i12", "{}", "{}", "{}", "{}", "{}", "{}", "{}", "{}");
    String text =
        childPlaceholder(
            "p39_i297",
            size(9_777_600, 3_889_800, "EMU"),
            "p3_i25",
            style(30.0, null, true),
            // The export's lnSpc spcPct 105000 on the slide's paragraph (manual test 2026-12-05).
            lineSpacing(105.0));
    return inheriting(text, layout, master);
  }

  /** The size JSON of a page element. */
  static String sizeOf(double width, double height, String unit) {
    return size(width, height, unit);
  }

  /** The copy after its notes were cleared: the same slides, every notes shape empty. */
  static String copyAfterClearing() {
    return template()
        .replaceAll("\"content\": \"\\s*autoppt:[^\"]*\"", "\"content\": \"\"")
        .replace("\"presentationId\": \"t1\"", "\"presentationId\": \"copy1\"");
  }

  static String slideIds(String... ids) {
    StringBuilder slides = new StringBuilder();
    for (String id : ids) {
      if (!slides.isEmpty()) {
        slides.append(',');
      }
      slides.append("{\"objectId\": \"").append(id).append("\"}");
    }
    return "{\"slides\": [" + slides + "]}";
  }

  private static String size(double width, double height, String unit) {
    return """
        {"width": {"magnitude": %s, "unit": "%s"}, "height": {"magnitude": %s, "unit": "%s"}}"""
        .formatted(width, unit, height, unit);
  }

  private static String shape(
      String id, String size, String content, Double fontSize, String family) {
    StringBuilder style = new StringBuilder("{");
    if (fontSize != null) {
      style.append("\"fontSize\": {\"magnitude\": ").append(fontSize).append(", \"unit\": \"PT\"}");
    }
    if (family != null) {
      if (style.length() > 1) {
        style.append(", ");
      }
      style.append("\"fontFamily\": \"").append(family).append('"');
    }
    style.append('}');
    return """
        {"objectId": "%s", "size": %s,
         "transform": {"scaleX": 1, "scaleY": 1, "unit": "EMU"},
         "shape": {"shapeType": "TEXT_BOX", "text": {"textElements": [
           {"endIndex": 1, "paragraphMarker": {}},
           {"textRun": {"content": "%s", "style": %s}}]}}}"""
        .formatted(id, size, content, style);
  }

  private static String text(String content) {
    return "{\"textElements\": [{\"textRun\": {\"content\": \"" + content + "\"}}]}";
  }

  /**
   * A table cell with its location, as the API returns it: a zero index is left out, so the first
   * cell's location is empty (Changed 2026-12-25, u4-service-builder code-generation, Step 20
   * review fixes). An empty content gives no text.
   */
  private static String cell(int row, int column, String content) {
    String text = content.isEmpty() ? "" : ", \"text\": " + text(content);
    String columnIndex = column == 0 ? "" : "\"columnIndex\": " + column;
    String rowIndex = row == 0 ? "" : "\"rowIndex\": " + row;
    String separator = rowIndex.isEmpty() || columnIndex.isEmpty() ? "" : ", ";
    return """
        {"location": {%s}%s}"""
        .formatted(rowIndex + separator + columnIndex, text);
  }

  private static String notes(String id, String content) {
    return """
        {"notesPage": {"objectId": "%sp", "notesProperties": {"speakerNotesObjectId": "%s"},
          "pageElements": [{"objectId": "%s", "shape": {"text": %s}}]}}"""
        .formatted(id, id, id, text(content));
  }
}
