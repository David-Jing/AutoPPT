package autoppt.core.ports;

import autoppt.core.model.TemplateInfo;

/**
 * Implemented in google (TemplateReader). Used by MakeSlidesRun, HymnLayout, SimpleSlideLayout,
 * TemplateChecker and the Schedule editor.
 */
public interface TemplateReaderPort {
  /**
   * Checks the template can be read and copied. AccessDenied or NotFound gives the
   * share-the-template message (FR12.6). Run before the first run and after a failed copy. Time
   * limit 30 s. Never cached.
   */
  void checkAccess(String templateId) throws PortFailure;

  /**
   * Tags, placeholders, fonts in placeholder boxes, schedule roles and the hymn-background pool.
   * Time limit 30 s.
   */
  TemplateInfo read(String templateId) throws PortFailure;
}
