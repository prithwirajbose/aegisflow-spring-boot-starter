package io.github.aegisflow.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class CachedBodyHttpServletRequestTest {
    @Test
    void allowsRepeatedStreamAndReaderReads() throws Exception {
        byte[] body = "payload".getBytes(StandardCharsets.UTF_8);
        MockHttpServletRequest original = new MockHttpServletRequest();
        CachedBodyHttpServletRequest request = new CachedBodyHttpServletRequest(original, body);

        assertThat(request.getInputStream().readAllBytes()).containsExactly(body);
        assertThat(request.getInputStream().readAllBytes()).containsExactly(body);
        assertThat(request.getReader().readLine()).isEqualTo("payload");
        assertThat(request.getContentLengthLong()).isEqualTo(body.length);
    }
}
