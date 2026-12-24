package io.github.aegisflow.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;

class CidrMatcherTest {
    @Test
    void matchesIpv4NetworksAndExactAddresses() {
        assertThat(new CidrMatcher("10.2.3.4").matches("10.2.3.4")).isTrue();
        assertThat(new CidrMatcher("10.2.3.4").matches("10.2.3.5")).isFalse();
        assertThat(new CidrMatcher("10.0.0.0/8").matches("10.255.1.2")).isTrue();
        assertThat(new CidrMatcher("192.168.1.0/24").matches("192.168.2.5")).isFalse();
    }

    @Test
    void matchesIpv6NetworksAndRejectsDifferentAddressFamilies() {
        assertThat(new CidrMatcher("2001:db8::/32").matches("2001:db8:1::1")).isTrue();
        assertThat(new CidrMatcher("2001:db8::/32").matches("2001:db9::1")).isFalse();
        assertThat(new CidrMatcher("::1").matches("127.0.0.1")).isFalse();
    }

    @Test
    void rejectsHostnamesMalformedAddressesAndInvalidPrefixes() {
        assertThatIllegalArgumentException().isThrownBy(() -> new CidrMatcher("example.com"));
        assertThatIllegalArgumentException().isThrownBy(() -> new CidrMatcher("10.0.0.0/33"));
        assertThatIllegalArgumentException().isThrownBy(() -> new CidrMatcher("2001:db8::/129"));
    }
}
