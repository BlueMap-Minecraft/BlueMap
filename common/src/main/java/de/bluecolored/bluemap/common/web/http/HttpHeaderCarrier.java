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

import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.Map;

public interface HttpHeaderCarrier {

    Map<String, HttpHeader> getHeaders();

    default void setHeader(HttpHeader header) {
        getHeaders().put(header.getKey().toLowerCase(Locale.ROOT), header);
    }

    default void setHeader(String name, String... values) {
        getHeaders().put(name.toLowerCase(Locale.ROOT), new HttpHeader(name, values));
    }

    default void addHeader(String name, String... values) {
        getHeaders().computeIfAbsent(name.toLowerCase(Locale.ROOT), HttpHeader::new).add(values);
    }

    default void setHeaderIfAbsent(String name, String... values) {
        getHeaders().putIfAbsent(name.toLowerCase(Locale.ROOT), new HttpHeader(name, values));
    }

    default void removeHeader(String name) {
        getHeaders().remove(name.toLowerCase(Locale.ROOT));
    }

    default @Nullable HttpHeader getHeader(String name) {
        return getHeaders().get(name.toLowerCase(Locale.ROOT));
    }

    default boolean hasHeaderValue(String name, String value) {
        HttpHeader header = getHeader(name);
        if (header == null) return false;
        return header.contains(value);
    }

}
