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
package de.bluecolored.bluemap.core.util;

import java.io.Closeable;
import java.io.IOException;
import java.util.Arrays;

public final class ResourceUtil {

    private ResourceUtil() {}

    /**
     * Applies the action to the resource and returns its result.<br>
     * If the action fails, the resource gets closed (a failure while closing is added as suppressed exception)
     * and the original exception is rethrown.<br>
     * Use this to hand over ownership of a resource (e.g. wrapping a stream) without leaking it if the hand-over fails.
     */
    public static <T extends Closeable, R> R closeOnError(T resource, IOFunction<? super T, R> action) throws IOException {
        return onError(resource, action, Closeable::close);
    }

    /**
     * Same as {@link #closeOnError(Closeable, IOFunction)}, but performs the given cleanup instead of
     * {@link Closeable#close()} if the action fails.
     */
    public static <T, R> R onError(T resource, IOFunction<? super T, R> action, IOConsumer<? super T> onError) throws IOException {
        try {
            return action.apply(resource);
        } catch (IOException | RuntimeException | Error ex) {
            try {
                onError.accept(resource);
            } catch (IOException | RuntimeException cleanupEx) {
                ex.addSuppressed(cleanupEx);
            }
            throw ex;
        }
    }

    /**
     * Closes all given resources in order. Every resource is closed, even if closing a previous one failed.
     * The first exception is thrown, any further exceptions are added to it as suppressed.
     */
    public static void closeAll(Closeable... resources) throws IOException {
        closeAll(Arrays.asList(resources));
    }

    /**
     * Closes all given resources in order. Every resource is closed, even if closing a previous one failed.
     * The first exception is thrown, any further exceptions are added to it as suppressed.
     */
    public static void closeAll(Iterable<? extends Closeable> resources) throws IOException {
        Throwable first = null;

        for (Closeable closeable : resources) {
            try {
                closeable.close();
            } catch (Throwable t) {
                if (first == null) first = t;
                else if (first != t) first.addSuppressed(t);
            }
        }

        if (first instanceof IOException e) throw e;
        if (first instanceof RuntimeException e) throw e;
        if (first instanceof Error e) throw e;

        //noinspection ConstantValue: sneaky-thrown checked exceptions may end up here
        if (first != null) throw new IOException(first);
    }

    @FunctionalInterface
    public interface IOFunction<T, R> {
        R apply(T t) throws IOException;
    }

    @FunctionalInterface
    public interface IOConsumer<T> {
        void accept(T t) throws IOException;
    }

}
