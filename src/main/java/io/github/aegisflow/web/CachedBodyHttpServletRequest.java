package io.github.aegisflow.web;

import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import java.io.ByteArrayInputStream;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/** Servlet request wrapper that allows a bounded request body to be read repeatedly. */
public final class CachedBodyHttpServletRequest extends HttpServletRequestWrapper {
    private final byte[] body;

    /**
     * Wraps a request using a defensive copy of its cached body.
     *
     * @param request original request
     * @param body request body bytes to expose on subsequent reads
     */
    public CachedBodyHttpServletRequest(HttpServletRequest request, byte[] body) {
        super(request);
        this.body = Objects.requireNonNull(body, "body").clone();
    }

    /**
     * Returns a copy of the cached body bytes.
     *
     * @return defensive copy of the body
     */
    public byte[] getCachedBody() {
        return body.clone();
    }

    @Override
    public ServletInputStream getInputStream() {
        ByteArrayInputStream input = new ByteArrayInputStream(body);
        return new ServletInputStream() {
            @Override
            public boolean isFinished() {
                return input.available() == 0;
            }

            @Override
            public boolean isReady() {
                return true;
            }

            @Override
            public void setReadListener(ReadListener listener) {
                Objects.requireNonNull(listener, "listener");
                try {
                    if (input.available() > 0) {
                        listener.onDataAvailable();
                    }
                    if (input.available() == 0) {
                        listener.onAllDataRead();
                    }
                } catch (IOException failure) {
                    listener.onError(failure);
                }
            }

            @Override
            public int read() {
                return input.read();
            }
        };
    }

    @Override
    public BufferedReader getReader() throws IOException {
        String encoding = getCharacterEncoding();
        Charset charset = encoding == null ? StandardCharsets.UTF_8 : Charset.forName(encoding);
        return new BufferedReader(new InputStreamReader(getInputStream(), charset));
    }

    @Override
    public int getContentLength() {
        return body.length;
    }

    @Override
    public long getContentLengthLong() {
        return body.length;
    }
}
