package autoppt.google;

/**
 * A small template as {@code presentations.get} returns it (Slides API shapes), with the tags of
 * contract C10 in the speaker notes. A copy of the template has the same object ids.
 *
 * <ul>
 *   <li>s1 {@code autoppt:title-text 2}: {@code {Title}} (600 x 80 pt, 40 pt Century Gothic),
 *       {@code {Text}} (720 x 360 pt in EMU, 28 pt Century Gothic), and a group with a picture and
 *       a caption
 *   <li>s2 and s3 {@code autoppt:hymn-background}: a {@code {Text}} with no font size
 *   <li>s4 {@code autoppt:schedule}: {@code {Date}} and a table of roles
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
             %s,
             {"objectId": "tbl4", "table": {"rows": 3, "columns": 2, "tableRows": [
               {"tableCells": [{"text": %s}, {"text": %s}]},
               {"tableCells": [{"text": %s}, {"text": %s}]},
               {"tableCells": [{"text": %s}, {"text": %s}]}]}}],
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
            shape("date4", size(300, 40, "PT"), "Next week {Date}\\n", 20.0, "Century Gothic"),
            text("Preacher\\n"),
            text("{Preacher}\\n"),
            text("Worship Leader\\n"),
            text("{Worship Leader}\\n"),
            text("Notes\\n"),
            text("none\\n"),
            notes("n4", "autoppt:schedule\\n"),
            notes("n6", "  autoppt:title-text 2  \\n"));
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

  private static String notes(String id, String content) {
    return """
        {"notesPage": {"objectId": "%sp", "notesProperties": {"speakerNotesObjectId": "%s"},
          "pageElements": [{"objectId": "%s", "shape": {"text": %s}}]}}"""
        .formatted(id, id, id, text(content));
  }
}
