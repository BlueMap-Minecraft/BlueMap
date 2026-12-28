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

import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.Nullable;

import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Set;

@RequiredArgsConstructor
public class HttpResponseValidation implements HttpRequestHandler {

    private static final Set<String> NOT_MODIFIED_REMOVED_HEADERS = Set.of(
            "content-type",
            "content-encoding",
            "content-language",
            "content-length",
            "content-range",
            "content-disposition",
            "transfer-encoding"
    );

    private final HttpRequestHandler handler;

    @Override
    public HttpResponse handle(HttpRequest request) {
        HttpResponse response = handler.handle(request);

        if (isNotModified(request, response)) {
            response.setStatusCode(HttpStatusCode.NOT_MODIFIED);
            response.clearBody();
            response.getHeaders().keySet().removeAll(NOT_MODIFIED_REMOVED_HEADERS);
        }

        if ("HEAD".equalsIgnoreCase(request.getMethod())) {
            response.clearBody();
        } else if (response.getBody() == null) {
            int code = response.getStatusCode().getCode();
            if (code >= 200 && code != 204 && code != 304)
                response.setHeaderIfAbsent("Content-Length", "0");
        }

        return response;
    }

    private boolean isNotModified(HttpRequest request, HttpResponse response) {
        if (response.getStatusCode() != HttpStatusCode.OK) return false;

        String method = request.getMethod();
        if (!"GET".equalsIgnoreCase(method) && !"HEAD".equalsIgnoreCase(method)) return false;

        // If-None-Match
        HttpHeader ifNoneMatch = request.getHeader("If-None-Match");
        if (ifNoneMatch != null) {
            if ("*".equals(ifNoneMatch.getValue().trim())) return true;

            HttpHeader eTag = response.getHeader("ETag");
            if (eTag == null) return false;

            try {
                ETag responseTag = ETag.of(eTag.getValue());
                List<ETag> requestTags = ETag.parse(ifNoneMatch.getValue());
                return requestTags.stream().anyMatch(responseTag::weakCompare);
            } catch (IllegalArgumentException ex) {
                return false;
            }
        }

        // If-Modified-Since
        HttpHeader ifModifiedSince = request.getHeader("If-Modified-Since");
        HttpHeader lastModifiedHeader = response.getHeader("Last-Modified");
        if (ifModifiedSince != null && lastModifiedHeader != null) {
            Instant since = parseHttpDate(ifModifiedSince.getValue());
            if (since == null) return false;

            Instant lastModified = parseHttpDate(lastModifiedHeader.getValue());
            if (lastModified == null) return false;

            return !lastModified.isAfter(since);
        }

        return false;
    }

    private static @Nullable Instant parseHttpDate(String value) {
        try {
            return Instant.from(DateTimeFormatter.RFC_1123_DATE_TIME.parse(value.trim()));
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    @Override
    public void close() {
        handler.close();
    }
}
