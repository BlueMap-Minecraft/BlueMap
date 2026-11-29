/*
 * This file is part of BlueMap, licensed under the MIT License (MIT).
 *
 * Copyright (c) Blue (Lukas Rieger) <https://bluecolored.de>
 * Copyright (c) contributors
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */
package de.bluecolored.bluemap.common.web.http;

import de.bluecolored.bluemap.core.util.stream.BoundedInputStream;
import de.bluecolored.bluemap.core.util.stream.LimitExceededException;
import de.bluecolored.bluemap.core.util.stream.LimitedInputStream;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.*;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class HttpRequestInputStream implements Closeable {

    private static final Pattern REQUEST_PATTERN = Pattern.compile("^(\\w+) (\\S+) (.+)$");

    private static final int MAX_HEAD_SIZE = 32 * 1024;
    private static final int MAX_BODY_SIZE = 1024 * 1024;
    private static final int MAX_CONTENT_LENGTH_DIGITS = 18;

    private final InetAddress source;
    private final LimitedInputStream in;

    private @Nullable HttpRequest request;

    public HttpRequestInputStream(InputStream in, InetAddress source) {
        this.source = source;
        this.in = new LimitedInputStream(in, MAX_HEAD_SIZE);
    }

    /**
     * Reads a {@link HttpRequest} from this stream.<br>
     * The returned HttpRequest will be closed before/when the next one is read!
     */
    public @NotNull HttpRequest read() throws IOException {
        if (request != null) request.close();

        try {
            in.setBudget(MAX_HEAD_SIZE);
            request = readRequest();
            readHeaders(request);
        } catch (LimitExceededException e) {
            throw new HttpRequestException(HttpStatusCode.REQUEST_HEADER_FIELDS_TOO_LARGE, "Exceeded maximum size for request header.");
        }

        in.setBudget(MAX_BODY_SIZE);
        prepareBody(request);
        return request;
    }

    private @NotNull HttpRequest readRequest() throws IOException {
        String requestLine = readLine();

        Matcher m = REQUEST_PATTERN.matcher(requestLine);
        if (!m.matches()) throw new HttpRequestException(HttpStatusCode.BAD_REQUEST, "Request-Pattern not matching '%s'".formatted(requestLine));

        try {
            return new HttpRequest(
                    source,
                    m.group(1),
                    m.group(2),
                    m.group(3)
            );
        } catch (IllegalArgumentException ex) {
            throw new HttpRequestException(HttpStatusCode.BAD_REQUEST, "Invalid request address '%s'".formatted(requestLine), ex);
        }
    }

    private void readHeaders(HttpRequest request) throws IOException {
        while (true) {
            String line = readLine();
            if (line.isEmpty()) break;

            String[] kv = line.split(":", 2);
            if (kv.length < 2) throw new HttpRequestException(HttpStatusCode.BAD_REQUEST, "invalid header");
            if (!isToken(kv[0])) throw new HttpRequestException(HttpStatusCode.BAD_REQUEST, "invalid header field name");

            request.addHeader(kv[0], kv[1].strip());
        }
    }

    private void prepareBody(HttpRequest request) throws IOException {
        HttpHeader transferEncodingHeader = request.getHeader("transfer-encoding");
        HttpHeader contentLengthHeader = request.getHeader("content-length");

        // both headers are not allowed: RFC 9112 §6.3
        if (transferEncodingHeader != null && contentLengthHeader != null)
            throw new HttpRequestException(HttpStatusCode.BAD_REQUEST, "both transfer-encoding and content-length are present");

        if (transferEncodingHeader != null) {
            if (!transferEncodingHeader.getValue().equalsIgnoreCase("chunked"))
                throw new HttpRequestException(HttpStatusCode.NOT_IMPLEMENTED, "unsupported transfer encoding");

            request.setBody(new ChunkedInputStream(in));
        } else {
            long contentLength = parseContentLength(contentLengthHeader);
            if (contentLength > 0)
                request.setBody(new BoundedInputStream(in, contentLength));
        }
    }

    private long parseContentLength(HttpHeader contentLengthHeader) throws HttpRequestException {
        long contentLength = 0;
        if (contentLengthHeader != null) {
            String value = contentLengthHeader.getValue();
            if (value.isEmpty() || value.length() > MAX_CONTENT_LENGTH_DIGITS || !value.chars().allMatch(c -> c >= '0' && c <= '9'))
                throw new HttpRequestException(HttpStatusCode.BAD_REQUEST, "invalid content-length value");

            contentLength = Long.parseLong(value);
        }

        if (contentLength > MAX_BODY_SIZE)
            throw new HttpRequestException(HttpStatusCode.CONTENT_TOO_LARGE, "Request body too large");

        return contentLength;
    }

    private String readLine() throws IOException {
        ByteArrayOutputStream line = new ByteArrayOutputStream(128);
        int b;
        boolean cr = false;
        while (true) {
            b = in.read();
            if (b == -1) throw new EOFException();
            if (b == '\n') break;
            if (cr) throw new HttpRequestException(HttpStatusCode.BAD_REQUEST, "Bare CR in request line or header");
            cr = b == '\r';
            if (!cr) line.write(b);
        }
        return line.toString(StandardCharsets.UTF_8);
    }

    @Override
    public void close() throws IOException {
        in.close();
    }

    /**
     * See: <a href="https://httpwg.org/specs/rfc9110.html#rfc.section.5.6.2">RFC 9110 §5.6.2</a>
     */
    private static boolean isToken(String s) {
        if (s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (!(
                    (c >= 'a' && c <= 'z') ||
                    (c >= 'A' && c <= 'Z') ||
                    (c >= '0' && c <= '9') ||
                    "!#$%&'*+-.^_`|~".indexOf(c) >= 0
            )) return false;
        }
        return true;
    }

}
