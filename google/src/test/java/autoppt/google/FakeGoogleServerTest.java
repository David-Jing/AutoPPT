package autoppt.google;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import autoppt.core.testing.U2;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import org.junit.jupiter.api.Test;

/**
 * The fake Google server is the only listener on the address its tests dial (the flaky 401 in
 * TemplateReaderTest, 2026-12-05).
 */
@U2
class FakeGoogleServerTest {

  @Test
  void itsAddressesNameTheLoopbackAddressNotLocalhost() {
    try (FakeGoogleServer google = new FakeGoogleServer()) {
      GoogleEndpoints endpoints = google.endpoints();
      for (URI address :
          new URI[] {
            endpoints.authorization(),
            endpoints.token(),
            endpoints.slidesRoot(),
            endpoints.driveRoot(),
            endpoints.connectivity(),
            URI.create(google.url("/x"))
          }) {
        assertThat(address.getHost()).as(address.toString()).isEqualTo("127.0.0.1");
        assertThat(address.getPort()).isEqualTo(google.wire.port());
      }
    }
  }

  @Test
  void noOtherSocketCanTakeItsAddressAndPort() {
    try (FakeGoogleServer google = new FakeGoogleServer()) {
      assertThatThrownBy(
              () -> {
                try (ServerSocket other = new ServerSocket()) {
                  other.setReuseAddress(true);
                  other.bind(new InetSocketAddress("127.0.0.1", google.wire.port()));
                }
              })
          .isInstanceOf(java.net.BindException.class);
    }
  }
}
