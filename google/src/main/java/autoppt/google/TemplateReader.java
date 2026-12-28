package autoppt.google;

import autoppt.core.model.TemplateInfo;
import autoppt.core.ports.PortFailure;
import autoppt.core.ports.PortFailure.Kind;
import autoppt.core.ports.TemplateReaderPort;
import com.google.api.services.drive.model.File;
import jakarta.inject.Inject;

/**
 * Reads the template (contracts C1, C10, C11). {@link #checkAccess} asks Drive whether the template
 * can be read and copied, on every call: nothing here is cached, so a changed share is seen at once
 * (functional-spec R16). {@link #read} reads the presentation with {@code presentations.get}, whose
 * reply includes the layouts and masters; each placeholder's font size, family and bold are
 * resolved through its parent placeholders as {@link PresentationReading} describes (TextStyle
 * inheritance:
 * https://developers.google.com/workspace/slides/api/reference/rest/v1/presentations.pages/text#TextStyle,
 * "Inherited styles": https://developers.google.com/workspace/slides/api/concepts/text).
 *
 * <p>Error mapping (C11): 403 is {@code AccessDenied} and 404 is {@code NotFound}, except a 403 for
 * insufficient scope, which is {@code SignInExpired}; a template that does not allow copying is
 * {@code AccessDenied}; 401 is {@code SignInExpired}; 429 is {@code RateLimited}; 5xx is {@code
 * ServerBusy}; a reply over 10 MB is {@code Malformed}; past 30 s is {@code TimedOut}.
 */
public final class TemplateReader implements TemplateReaderPort {

  private final GoogleClients clients;

  @Inject
  public TemplateReader(GoogleClients clients) {
    this.clients = clients;
  }

  @Override
  public void checkAccess(String templateId) throws PortFailure {
    clients.run(
        "DRIVE_TEMPLATE_ACCESS",
        () -> {
          File file =
              clients
                  .drive()
                  .files()
                  .get(templateId)
                  .setFields("id,capabilities(canCopy)")
                  .setSupportsAllDrives(true)
                  .execute();
          boolean canCopy =
              file.getCapabilities() != null
                  && Boolean.TRUE.equals(file.getCapabilities().getCanCopy());
          if (!canCopy) {
            throw new PortFailure(Kind.AccessDenied, "DRIVE_TEMPLATE_NO_COPY");
          }
          return null;
        });
  }

  /** Drive leaves {@code copyRequiresWriterPermission} out when it is false, its default. */
  @Override
  public boolean viewersMayCopy(String templateId) throws PortFailure {
    return clients.run(
        "DRIVE_TEMPLATE_COPY_SETTING",
        () -> {
          File file =
              clients
                  .drive()
                  .files()
                  .get(templateId)
                  .setFields("copyRequiresWriterPermission")
                  .setSupportsAllDrives(true)
                  .execute();
          return !Boolean.TRUE.equals(file.getCopyRequiresWriterPermission());
        });
  }

  @Override
  public TemplateInfo read(String templateId) throws PortFailure {
    return clients.run(
        "SLIDES_TEMPLATE_READ",
        () ->
            PresentationReading.templateInfo(
                templateId, clients.slides().presentations().get(templateId).execute()));
  }
}
