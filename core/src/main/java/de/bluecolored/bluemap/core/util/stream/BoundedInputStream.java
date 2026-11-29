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
package de.bluecolored.bluemap.core.util.stream;

import lombok.Getter;
import org.jetbrains.annotations.NotNull;

import java.io.EOFException;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Objects;

/**
 * An {@link InputStream} exposing exactly the next {@code length} bytes of the underlying stream.
 * Throwing an {@link EOFException} if the underlying stream ends early.
 */
public class BoundedInputStream extends FilterInputStream {

    @Getter
    private long remaining;
    private boolean closed;

    public BoundedInputStream(InputStream in, long length) {
        super(in);
        if (length < 0) throw new IllegalArgumentException("length can not be negative");
        this.remaining = length;
    }

    @Override
    public int read() throws IOException {
        ensureOpen();
        if (remaining <= 0) return -1;
        int b = in.read();
        if (b == -1) throw new EOFException("Stream ended " + remaining + " bytes before the expected boundary");
        remaining--;
        return b;
    }

    @Override
    public int read(byte @NotNull [] b, int off, int len) throws IOException {
        Objects.checkFromIndexSize(off, len, b.length);
        ensureOpen();
        if (len == 0) return 0;
        if (remaining <= 0) return -1;
        int bytesRead = in.read(b, off, (int) Math.min(len, remaining));
        if (bytesRead == -1) throw new EOFException("Stream ended " + remaining + " bytes before the expected boundary");
        remaining -= bytesRead;
        return bytesRead;
    }

    @Override
    public long skip(long n) throws IOException {
        ensureOpen();
        if (n <= 0) return 0;
        long skipped = in.skip(Math.min(n, remaining));
        remaining -= skipped;
        return skipped;
    }

    @Override
    public int available() throws IOException {
        ensureOpen();
        return (int) Math.min(in.available(), remaining);
    }

    @Override
    public boolean markSupported() {
        return false;
    }

    @Override
    public synchronized void mark(int readlimit) {}

    @Override
    public synchronized void reset() throws IOException {
        throw new IOException("mark/reset not supported");
    }

    /**
     * Skips all remaining bytes up to the boundary, but does not close the underlying stream.
     * @throws EOFException if the underlying stream ends before the boundary is reached
     */
    @Override
    public void close() throws IOException {
        if (closed) return;
        closed = true;
        if (remaining > 0) {
            long toSkip = remaining;
            remaining = 0;
            in.skipNBytes(toSkip);
        }
    }

    private void ensureOpen() throws IOException {
        if (closed) throw new IOException("Stream closed");
    }

}
