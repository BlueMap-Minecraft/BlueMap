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

import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public record ETag(String value, boolean weak) {

    public ETag {
        Objects.requireNonNull(value, "value");
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '"' || c <= 0x20 || c == 0x7F || c > 0xFF)
                throw new IllegalArgumentException("Invalid character in value: " + value);
        }
    }

    public ETag(String value) {
        this(value, false);
    }

    public boolean weakCompare(ETag other) {
        return value.equals(other.value);
    }

    public boolean strongCompare(ETag other) {
        return !weak && this.equals(other);
    }

    @Override
    public @NotNull String toString() {
        String strong = '"' + value + '"';
        return weak ? "W/" + strong : strong;
    }

    public static ETag of(String value) throws IllegalArgumentException {
        List<ETag> tags = parse(value);
        if (tags.size() != 1) throw new IllegalArgumentException("Invalid tag format");
        return tags.getFirst();
    }

    public static List<ETag> parse(String value) throws IllegalArgumentException {
        List<ETag> tags = new ArrayList<>();
        int i = 0, length = value.length();
        boolean expectSeparator = false;

        while (i < length) {
            char c = value.charAt(i);
            if (c == ' ' || c == '\t') { i++; continue; }
            if (c == ',') { i++; expectSeparator = false; continue; }

            if (expectSeparator) throw new IllegalArgumentException("Missing ',' between tags");

            boolean weak = value.startsWith("W/", i);
            if (weak) i += 2;

            if (i >= length || value.charAt(i) != '"')
                throw new IllegalArgumentException("Invalid tag format");

            int end = value.indexOf('"', i + 1);
            if (end < 0) throw new IllegalArgumentException("Invalid tag format");

            tags.add(new ETag(value.substring(i + 1, end), weak));
            i = end + 1;
            expectSeparator = true;
        }
        return tags;
    }

}
