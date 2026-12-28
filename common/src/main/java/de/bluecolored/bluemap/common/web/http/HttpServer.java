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

import de.bluecolored.bluemap.core.logger.Logger;
import de.bluecolored.bluemap.core.util.ResourceUtil;
import lombok.Getter;
import lombok.NonNull;
import lombok.Setter;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.nio.channels.SocketChannel;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public class HttpServer extends Server {

    private static final int MAX_CONNECTIONS = 5000;
    private static final int READ_TIMEOUT = (int) TimeUnit.SECONDS.toMillis(60);

    @Getter @Setter
    private @NonNull HttpRequestHandler requestHandler;
    @Getter @Setter
    private @NonNull HttpLogger logger;
    private final ExecutorService executor;

    private final AtomicInteger activeConnections = new AtomicInteger();

    public HttpServer(@NotNull String name, @NotNull HttpRequestHandler requestHandler, @NotNull HttpLogger logger, @NotNull ExecutorService executor) throws IOException {
        super(name);
        this.requestHandler = requestHandler;
        this.executor = executor;
        this.logger = logger;
    }

    public HttpServer(@NotNull String name, @NotNull HttpRequestHandler requestHandler, @NotNull HttpLogger logger) throws IOException {
        this(name, requestHandler, logger, Executors.newVirtualThreadPerTaskExecutor());
    }

    @Override
    public void handleConnection(SocketChannel connection) throws IOException {
        if (activeConnections.incrementAndGet() > MAX_CONNECTIONS) {
            activeConnections.decrementAndGet();
            Logger.global.logDebug("Rejected connection: too many open connections");
            connection.close();
            return;
        }

        try {
            connection.socket().setSoTimeout(READ_TIMEOUT);
            connection.socket().setTcpNoDelay(true);
            HttpConnection httpConnection = new HttpConnection(connection.socket(), requestHandler, logger);
            executor.execute(() -> {
                try {
                    httpConnection.run();
                } finally {
                    activeConnections.decrementAndGet();
                }
            });
        } catch (IOException | RuntimeException ex) {
            activeConnections.decrementAndGet();
            throw ex;
        }
    }

    @Override
    public void close() throws IOException {
        ResourceUtil.closeAll(
                super::close,
                requestHandler,
                logger
        );
    }
}
