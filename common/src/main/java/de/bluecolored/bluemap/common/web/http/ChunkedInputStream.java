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

import de.bluecolored.bluemap.core.util.stream.LimitExceededException;
import org.jetbrains.annotations.Nullable;

import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Objects;

/**
 * Wraps an {@link InputStream}, decoding the HTTP/1.1 chunked framing of a request body.
 * <p>
 * Reads return the chunk data only. After the terminating zero-length chunk, this stream
 * reports end-of-stream (-1) and the wrapped stream is positioned right after the body.
 * <p>
 * Chunk extensions are ignored. Trailer fields are not supported: a request that sends any throws an error.
 * <p>
 * Closing this stream doesn't close the wrapped stream since it's expected to outlive an
 * individual request. Instead, it skips over any unread body data so the wrapped stream is
 * positioned right after the body.
 */
public class ChunkedInputStream extends InputStream {

    private static final int MAX_CHUNK_LINE = 1024;
    private static final int MAX_CHUNK_SIZE_DIGITS = 15;

    private final InputStream in;

    private long remaining = 0;
    private boolean expectChunkEnd = false;
    private boolean eof = false;
    private boolean closed = false;
    private @Nullable IOException exception = null;

    private final byte[] singleByteBuffer = new byte[1];

    public ChunkedInputStream(InputStream in) {
        this.in = in;
    }

    @Override
    public int read() throws IOException {
        int n = read(singleByteBuffer, 0, 1);
        return n == -1 ? -1 : singleByteBuffer[0] & 0xFF;
    }

    @Override
    public int read(byte[] b, int off, int len) throws IOException {
        ensureOpen();
        Objects.checkFromIndexSize(off, len, b.length);
        if (len == 0) return 0;

        try {
            if (remaining == 0 && !nextChunk()) return -1;

            int n = in.read(b, off, (int) Math.min(len, remaining));
            if (n == -1) throw new EOFException("Unexpected end of chunked body");
            remaining -= n;
            if (remaining == 0) expectChunkEnd = true;
            return n;
        } catch (IOException ex) {
            throw exception = ex;
        }
    }

    @Override
    public int available() throws IOException {
        ensureOpen();
        return (int) Math.min(remaining, in.available());
    }

    /**
     * Reads the next chunk header.
     * @return false if the terminating zero-length chunk has been reached
     */
    private boolean nextChunk() throws IOException {
        if (eof) return false;

        if (expectChunkEnd) {
            readEmptyLine();
            expectChunkEnd = false;
        }

        long size = readChunkSize();
        if (size == 0) {
            readEmptyLine();
            eof = true;
            return false;
        }

        remaining = size;
        return true;
    }

    private long readChunkSize() throws IOException {
        String line = new String(readLine(), StandardCharsets.US_ASCII);

        int extensionStart = line.indexOf(';');
        String size = (extensionStart >= 0 ? line.substring(0, extensionStart) : line);

        // safety checks
        if (size.isEmpty() || size.length() > MAX_CHUNK_SIZE_DIGITS)
            throw new HttpRequestException(HttpStatusCode.BAD_REQUEST, "Invalid chunk size");
        for (int i = 0; i < size.length(); i++) {
            if (Character.digit(size.charAt(i), 16) == -1)
                throw new HttpRequestException(HttpStatusCode.BAD_REQUEST, "Invalid chunk size");
        }

        return Long.parseLong(size, 16);
    }

    private void readEmptyLine() throws IOException {
        if (readLine().length > 0)
            throw new HttpRequestException(HttpStatusCode.BAD_REQUEST, "Invalid chunk: empty line expected, got something else");
    }

    private byte[] readLine() throws IOException {
        ByteArrayOutputStream line = new ByteArrayOutputStream(128);
        int b;
        boolean cr = false;
        while (true) {
            if (line.size() >= MAX_CHUNK_LINE) throw new HttpRequestException(HttpStatusCode.BAD_REQUEST, "Chunk line is too long");
            b = in.read();
            if (b == -1) throw new EOFException();
            if (b == '\n') break;
            if (cr) throw new HttpRequestException(HttpStatusCode.BAD_REQUEST, "Bare CR in chunk line");
            cr = b == '\r';
            if (!cr) line.write(b);
        }
        return line.toByteArray();
    }

    @Override
    public void close() throws IOException {
        if (closed) return;
        try {
            byte[] buffer = new byte[8192];

            //noinspection StatementWithEmptyBody
            while (read(buffer, 0, buffer.length) != -1) { /* skip */ }
        } finally {
            closed = true;
        }
    }

    private void ensureOpen() throws IOException {
        switch (exception) {
            case LimitExceededException _ -> throw new LimitExceededException();
            case EOFException _ -> throw new EOFException();
            case HttpRequestException e -> throw new HttpRequestException(e.getStatus(), e.getMessage(), e);
            case IOException _ -> throw new IOException(exception.getMessage(), exception);
            case null -> {}
        }
        if (closed) throw new IOException("Stream closed");
    }

}
