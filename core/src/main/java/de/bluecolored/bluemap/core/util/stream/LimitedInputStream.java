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

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Objects;

/**
 * An InputStream that has a (mutable) budget of bytes which counts down for every byte that is read from the stream.
 * If the budget reaches 0 a {@link LimitExceededException} is thrown and the stream becomes invalid.
 */
public class LimitedInputStream extends FilterInputStream {

    @Getter
    private long budget;

    public LimitedInputStream(InputStream in, long budget) {
        super(in);
        setBudget(budget);
    }

    @Override
    public int read() throws IOException {
        if (budget <= 0) {
            if (in.read() == -1) return -1;
            throw new LimitExceededException();
        }
        int b = in.read();
        if (b != -1) budget--;
        return b;
    }

    @Override
    public int read(byte @NotNull [] b, int off, int len) throws IOException {
        Objects.checkFromIndexSize(off, len, b.length);
        if (len == 0) return 0;
        if (budget <= 0) {
            if (in.read() == -1) return -1;
            throw new LimitExceededException();
        }
        int bytesRead = in.read(b, off, (int) Math.min(len, budget));
        if (bytesRead != -1) budget -= bytesRead;
        return bytesRead;
    }

    @Override
    public long skip(long n) throws IOException {
        if (n <= 0) return 0;
        long skipped = in.skip(Math.min(n, budget));
        budget -= skipped;
        return skipped;
    }

    @Override
    public int available() throws IOException {
        return (int) Math.min(in.available(), budget);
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

    public void setBudget(long budget) {
        if (budget < 0) throw new IllegalArgumentException("budget can not be negative");
        this.budget = budget;
    }

}
