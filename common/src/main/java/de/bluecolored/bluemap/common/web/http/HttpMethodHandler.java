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

import java.util.*;
import java.util.stream.Collectors;

public abstract class HttpMethodHandler implements HttpRequestHandler {

    private final Set<String> allowedMethods;
    private final String allowHeader;

    public HttpMethodHandler(@NotNull StandardHttpMethod allowedMethod, @NotNull StandardHttpMethod @NotNull ... allowedMethods) {
        List<StandardHttpMethod> allowedMethodList = new ArrayList<>(allowedMethods.length + 1);
        allowedMethodList.add(allowedMethod);
        allowedMethodList.addAll(Arrays.asList(allowedMethods));

        this(allowedMethodList);
    }

    public HttpMethodHandler(@NotNull Collection<@NotNull StandardHttpMethod> allowedMethods) {
        if (allowedMethods.isEmpty()) throw new IllegalArgumentException("allowedMethods must not be empty!");

        Set<String> methodsSet = allowedMethods.stream()
                .map(StandardHttpMethod::getValue)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (methodsSet.contains("GET")) methodsSet.add("HEAD");

        this.allowedMethods = Set.copyOf(methodsSet);
        this.allowHeader = new HttpHeader("Allow", methodsSet.toArray(String[]::new))
                .getValue();
    }

    @Override
    public final HttpResponse handle(HttpRequest request) {
        String method = request.getMethod().toUpperCase(Locale.ROOT);

        if (!allowedMethods.contains(method)) {
            HttpResponse response = new HttpResponse(HttpStatusCode.METHOD_NOT_ALLOWED);
            response.setHeader("Allow", allowHeader);
            return response;
        }

        return switch (method) {
            case "GET" -> handleGet(request);
            case "QUERY" -> handleQuery(request);
            case "HEAD" -> handleHead(request);
            case "OPTIONS" -> handleOptions(request);
            case "TRACE" -> handleTrace(request);
            case "POST" -> handlePost(request);
            case "PUT" -> handlePut(request);
            case "DELETE" -> handleDelete(request);
            case "PATCH" -> handlePatch(request);
            case "CONNECT" -> handleConnect(request);
            default -> new HttpResponse(HttpStatusCode.NOT_IMPLEMENTED);
        };
    }

    public HttpResponse handleGet(HttpRequest request) {
        return new HttpResponse(HttpStatusCode.NOT_IMPLEMENTED);
    }

    public HttpResponse handleQuery(HttpRequest request) {
        return new HttpResponse(HttpStatusCode.NOT_IMPLEMENTED);
    }

    public HttpResponse handleHead(HttpRequest request) {
        return handleGet(request);
    }

    public HttpResponse handleOptions(HttpRequest request) {
        return new HttpResponse(HttpStatusCode.NOT_IMPLEMENTED);
    }

    public HttpResponse handleTrace(HttpRequest request) {
        return new HttpResponse(HttpStatusCode.NOT_IMPLEMENTED);
    }

    public HttpResponse handlePost(HttpRequest request) {
        return new HttpResponse(HttpStatusCode.NOT_IMPLEMENTED);
    }

    public HttpResponse handlePut(HttpRequest request) {
        return new HttpResponse(HttpStatusCode.NOT_IMPLEMENTED);
    }

    public HttpResponse handleDelete(HttpRequest request) {
        return new HttpResponse(HttpStatusCode.NOT_IMPLEMENTED);
    }

    public HttpResponse handlePatch(HttpRequest request) {
        return new HttpResponse(HttpStatusCode.NOT_IMPLEMENTED);
    }

    public HttpResponse handleConnect(HttpRequest request) {
        return new HttpResponse(HttpStatusCode.NOT_IMPLEMENTED);
    }

}
