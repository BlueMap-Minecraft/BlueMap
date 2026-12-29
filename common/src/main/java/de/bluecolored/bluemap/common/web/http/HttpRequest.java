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

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NonNull;
import lombok.Setter;
import org.jetbrains.annotations.Nullable;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;

@Getter
@Setter
public class HttpRequest implements Closeable, HttpHeaderCarrier {

    private @NonNull InetAddress source;
    private @NonNull String version;
    private @NonNull String method;

    @Setter(AccessLevel.NONE) @Getter(AccessLevel.NONE)
    private @NonNull URI address;

    private final @NonNull Map<String, HttpHeader> headers = new LinkedHashMap<>();
    private @Nullable InputStream body = null;

    @Setter(AccessLevel.NONE)
    private boolean closed = false;

    public HttpRequest(@NonNull InetAddress source, @NonNull String method, @NonNull String address, @NonNull String version) {
        this.source = source;
        this.method = method;
        this.address = parse(address);
        this.version = version;
    }

    public String getPath() {
        return address.getPath();
    }

    public String getRawPath() {
        return address.getRawPath();
    }

    public void setRawPath(String rawPath) {
        this.address = parse(rawPath, address.getRawQuery());
    }

    public String getRawQueryString() {
        String rawQuery = address.getRawQuery();
        return rawQuery == null ? "" : rawQuery;
    }

    public boolean acceptsEncoding(String encoding) {
        HttpHeader header = getHeader("Accept-Encoding");
        if (header == null) return false;

        boolean wildcardAccepted = false;
        for (String value : header.getValues()) {
            String[] parts = value.split(";");
            String coding = parts[0].trim();

            if (coding.equalsIgnoreCase(encoding)) return parseQuality(parts, 1) > 0f;
            if (coding.equals("*")) wildcardAccepted = parseQuality(parts, 1) > 0f;
        }

        return wildcardAccepted;
    }

    private static float parseQuality(String[] params, int offset) {
        for (int i = offset; i < params.length; i++) {
            String param = params[i].trim();
            if (param.length() < 2 || !param.regionMatches(true, 0, "q=", 0, 2)) continue;
            try {
                return Float.parseFloat(param.substring(2).trim());
            } catch (NumberFormatException ex) {
                return 0f;
            }
        }
        return 1f;
    }

    private static URI parse(String rawPath, @Nullable String rawQuery) throws IllegalArgumentException {
        validatePath(rawPath);
        return URI.create(collapseLeadingSlashes(rawPath) + (rawQuery != null ? "?" + rawQuery : ""));
    }

    private static URI parse(String address) throws IllegalArgumentException {
        URI uri = URI.create(collapseLeadingSlashes(address));
        if (uri.isOpaque()) throw new IllegalArgumentException("uri is opaque");

        String rawPath = uri.getRawPath();
        if (rawPath == null) throw new IllegalArgumentException("uri has no path");
        if (rawPath.isEmpty()) rawPath = "/";

        return parse(rawPath, uri.getRawQuery());
    }

    private static String collapseLeadingSlashes(String string) {
        if (!string.startsWith("/")) return string;
        int start = 0;
        while (start < string.length() && string.charAt(start) == '/') start++;
        return "/" + string.substring(start);
    }

    public static void validatePath(String path) throws IllegalArgumentException {
        if (!path.startsWith("/")) throw new IllegalArgumentException("path is not absolute");
        if (path.indexOf('?') >= 0) throw new IllegalArgumentException("path contains query parameters");
        if (path.indexOf('#') >= 0) throw new IllegalArgumentException("path contains fragment identifier");
    }

    @Override
    public void close() throws IOException {
        if (closed) return;
        closed = true;
        if (body != null) body.close();
    }

}
