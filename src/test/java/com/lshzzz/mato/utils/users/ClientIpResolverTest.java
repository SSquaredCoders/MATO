package com.lshzzz.mato.utils.users;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class ClientIpResolverTest {
    @Test
    void followsProxyPrecedenceAndFallsBackToRemoteAddress() {
        var request = new MockHttpServletRequest();
        request.setRemoteAddr("192.0.2.3");
        assertThat(ClientIpResolver.resolve(request)).isEqualTo("192.0.2.3");
        request.addHeader("X-Forwarded-For", "198.51.100.1, 192.0.2.3");
        assertThat(ClientIpResolver.resolve(request)).isEqualTo("198.51.100.1");
        request.addHeader("CF-Connecting-IP", "203.0.113.1");
        assertThat(ClientIpResolver.resolve(request)).isEqualTo("203.0.113.1");
    }

    @Test
    void equivalentIpv6AndMappedIpv4AddressesHaveIdenticalBanKeys() {
        assertThat(ClientIpResolver.normalize("2001:DB8::1"))
            .isEqualTo(ClientIpResolver.normalize("2001:db8:0:0:0:0:0:1"));
        assertThat(ClientIpResolver.normalize("::ffff:192.0.2.1")).isEqualTo("192.0.2.1");
    }
}
