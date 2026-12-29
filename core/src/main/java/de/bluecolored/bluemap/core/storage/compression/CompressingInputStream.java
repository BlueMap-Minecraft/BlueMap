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
package de.bluecolored.bluemap.core.storage.compression;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Objects;

/**
 * An InputStream that compresses the data of a source-stream on the fly while being read.
 */
class CompressingInputStream extends InputStream {

    private final InputStream source;
    private final OutputStream compressor;
    private final Buffer buffer = new Buffer();
    private final byte[] chunk = new byte[8192];
    private boolean finished = false;

    CompressingInputStream(InputStream source, Compression compression) throws IOException {
        this.source = source;
        this.compressor = compression.compress(buffer);
    }

    @Override
    public int read() throws IOException {
        return fill() ? buffer.read() : -1;
    }

    @Override
    public int read(byte[] b, int off, int len) throws IOException {
        Objects.checkFromIndexSize(off, len, b.length);
        if (len == 0) return 0;
        return fill() ? buffer.read(b, off, len) : -1;
    }

    private boolean fill() throws IOException {
        while (buffer.isEmpty()) {
            if (finished) return false;
            buffer.reset();

            int read = source.read(chunk);
            if (read == -1) {
                compressor.close();
                finished = true;
            } else {
                compressor.write(chunk, 0, read);
            }
        }
        return true;
    }

    @Override
    public void close() throws IOException {
        finished = true;
        //noinspection EmptyTryBlock: closing source and compressor
        try (source; compressor) {} finally {
            buffer.reset();
        }
    }

    private static class Buffer extends ByteArrayOutputStream {

        private int pos = 0;

        boolean isEmpty() {
            return pos >= count;
        }

        int read() {
            return buf[pos++] & 0xFF;
        }

        int read(byte[] b, int off, int len) {
            int length = Math.min(len, count - pos);
            System.arraycopy(buf, pos, b, off, length);
            pos += length;
            return length;
        }

        @Override
        public void reset() {
            super.reset();
            pos = 0;
        }

    }

}
