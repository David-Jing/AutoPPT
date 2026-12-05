package autoppt.google;

import static org.assertj.core.api.Assertions.assertThat;

import autoppt.core.log.Redactor;
import autoppt.core.ports.GoogleAuthPort;
import autoppt.core.ports.SlideWriterPort;
import autoppt.core.ports.TemplateCopyPort;
import autoppt.core.secrets.SecretStore;
import autoppt.core.testing.TestTimeLimits;
import autoppt.core.testing.U2;
import autoppt.core.time.TimeLimits;
import com.google.inject.AbstractModule;
import com.google.inject.Guice;
import com.google.inject.Injector;
import java.net.URI;
import java.time.Clock;
import org.junit.jupiter.api.Test;

/**
 * The adapters that keep state between calls are one instance each under the natural bindings
 * (review R6-03): the copy {@link SlideWriter} made ready is the one that writes rows, and every
 * user of the sign-in shares one {@link GoogleAuth}.
 */
@U2
class GoogleWiringTest {

  private final Injector injector =
      Guice.createInjector(
          new AbstractModule() {
            @Override
            protected void configure() {
              bind(TemplateCopyPort.class).to(SlideWriter.class);
              bind(SlideWriterPort.class).to(SlideWriter.class);
              bind(GoogleAuthPort.class).to(GoogleAuth.class);
              bind(SecretStore.class).toInstance(new MemorySecretStore());
              bind(Redactor.class).toInstance(new Redactor());
              bind(BrowserOpener.class).toInstance(address -> {});
              // Nothing is called; the addresses only have to exist.
              URI unused = URI.create("http://127.0.0.1:9/");
              bind(GoogleEndpoints.class)
                  .toInstance(new GoogleEndpoints(unused, unused, unused, unused, unused));
              bind(TimeLimits.class).toInstance(TestTimeLimits.scaled(0.05));
              bind(Clock.class).toInstance(Clock.systemUTC());
            }
          });

  @Test
  void theTemplateCopyAndTheSlideWriterAreTheSameSlideWriter() {
    TemplateCopyPort copier = injector.getInstance(TemplateCopyPort.class);
    SlideWriterPort writer = injector.getInstance(SlideWriterPort.class);

    assertThat(copier).isInstanceOf(SlideWriter.class).isSameAs(writer);
  }

  @Test
  void everyUserOfTheSignInSharesOneGoogleAuth() {
    GoogleAuthPort first = injector.getInstance(GoogleAuthPort.class);
    GoogleAuthPort second = injector.getInstance(GoogleAuthPort.class);

    assertThat(first).isInstanceOf(GoogleAuth.class).isSameAs(second);
  }
}
