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
package de.bluecolored.bluemap.common.web;

import de.bluecolored.bluemap.common.web.http.HttpRequest;
import de.bluecolored.bluemap.common.web.http.HttpRequestHandler;
import de.bluecolored.bluemap.common.web.http.HttpResponse;
import de.bluecolored.bluemap.common.web.http.HttpStatusCode;
import de.bluecolored.bluemap.core.logger.Logger;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Routes requests to other handlers based on their raw (still percent-encoded) path.<br>
 * <br>
 * There are three kinds of routes, checked in this order:
 * <ol>
 *     <li><b>Exact routes</b> ({@link #route(String, HttpRequestHandler)}): match exactly one path.</li>
 *     <li><b>Pattern routes</b> ({@link #route(Pattern, String, HttpRequestHandler)}): match a regex against the path, in registration order.</li>
 *     <li><b>Mounts</b> ({@link #mount(String, HttpRequestHandler)}): match a path-prefix, the longest prefix wins. The handler receives the remainder of the path.</li>
 * </ol>
 */
public class RoutingRequestHandler implements HttpRequestHandler {

    private final Map<String, HttpRequestHandler> routes = new ConcurrentHashMap<>();
    private final List<PatternRoute> patternRoutes = new CopyOnWriteArrayList<>();
    private final Map<String, HttpRequestHandler> mounts = new ConcurrentHashMap<>();

    /**
     * Handles exactly the given path
     */
    public void route(String rawPath, HttpRequestHandler handler) {
        HttpRequest.validatePath(rawPath);
        routes.put(rawPath, handler);
    }

    /**
     * Handles paths that match the given pattern
     */
    public void route(Pattern pattern, HttpRequestHandler handler) {
        route(pattern, "$0", handler);
    }

    /**
     * Handles paths that match the given pattern.<br>
     * The replacement-path is used in the request the handler receives (supports $0,$1,... placeholders for pattern groups)
     */
    public void route(Pattern pattern, String replacement, HttpRequestHandler handler) {
        if (!replacement.startsWith("/") && !replacement.startsWith("$"))
            throw new IllegalArgumentException("Replacement can never produce an absolute path: '%s'".formatted(replacement));
        patternRoutes.add(new PatternRoute(pattern, replacement, handler));
    }

    /**
     * Handles the path-prefix and everything below it.<br>
     * The remainder of the path (that is not the prefix) is used in the request the handler receives.
     */
    public void mount(String rawPrefix, HttpRequestHandler handler) {
        if (rawPrefix.equals("/")) rawPrefix = "";
        if (!rawPrefix.isEmpty()) {
            HttpRequest.validatePath(rawPrefix);
            if (rawPrefix.endsWith("/"))
                throw new IllegalArgumentException("Mount prefix must not end with '/': '%s'".formatted(rawPrefix));
        }
        mounts.put(rawPrefix, handler);
    }

    @Override
    public HttpResponse handle(HttpRequest request) {
        String path = request.getRawPath();

        try {

            // exact routes
            HttpRequestHandler handler = routes.get(path);
            if (handler != null) return handler.handle(request);

            // pattern routes
            for (PatternRoute route : patternRoutes) {
                Matcher matcher = route.pattern().matcher(path);
                if (!matcher.matches()) continue;

                try {
                    request.setRawPath(matcher.replaceFirst(route.replacement()));
                } catch (IllegalArgumentException ex) {
                    Logger.global.logError("Route '%s' produced an invalid path for '%s'".formatted(route.pattern(), path), ex);
                    return new HttpResponse(HttpStatusCode.INTERNAL_SERVER_ERROR);
                }

                //noinspection resource
                return route.handler().handle(request);
            }

            // mount prefix
            for (String prefix = path; prefix != null; prefix = parentPath(prefix)) {
                handler = mounts.get(prefix);
                if (handler == null) continue;

                String remainder = path.substring(prefix.length());
                request.setRawPath(remainder.isEmpty() ? "/" : remainder);
                return handler.handle(request);
            }

        } finally {
            request.setRawPath(path);
        }

        return new HttpResponse(HttpStatusCode.NOT_FOUND);
    }

    @Override
    public void close() {
        Stream.of(
                routes.values().stream(),
                patternRoutes.stream().map(PatternRoute::handler),
                mounts.values().stream()
        )
                .flatMap(Function.identity())
                .distinct()
                .forEach(HttpRequestHandler::close);
    }

    private @Nullable String parentPath(String path) {
        if (path.isEmpty()) return null;
        return path.substring(0, path.lastIndexOf('/'));
    }

    private record PatternRoute(
            Pattern pattern,
            String replacement,
            HttpRequestHandler handler
    ) {}

}
