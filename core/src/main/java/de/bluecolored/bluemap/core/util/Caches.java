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

import com.github.benmanes.caffeine.cache.*;
import de.bluecolored.bluemap.core.BlueMap;

import java.util.concurrent.TimeUnit;

public class Caches {

    private static final Scheduler BLUEMAP_SCHEDULER = Scheduler.forScheduledExecutorService(BlueMap.SCHEDULER);
    private static final Scheduler BLUEMAP_THREAD_POOL_SCHEDULER = (_, command, delay, unit) ->
            BLUEMAP_SCHEDULER.schedule(BlueMap.THREAD_POOL, command, delay, unit);

    public static Caffeine<Object, Object> with() {
        return Caffeine.newBuilder()
                .executor(Runnable::run)
                .scheduler(BLUEMAP_THREAD_POOL_SCHEDULER)
                .recordStats();
    }

    public static <K, V> Cache<K, V> build() {
        return with()
                .maximumSize(10000)
                .expireAfterAccess(1, TimeUnit.MINUTES)
                .build();
    }

    public static <K, V> LoadingCache<K, V> build(CacheLoader<? super K, V> loader) {
        return with()
                .maximumSize(10000)
                .expireAfterAccess(1, TimeUnit.MINUTES)
                .build(loader);
    }

}
