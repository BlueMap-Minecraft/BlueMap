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

import de.bluecolored.bluemap.api.ContentTypeRegistry;
import de.bluecolored.bluemap.common.web.http.*;
import de.bluecolored.bluemap.core.logger.Logger;
import de.bluecolored.bluemap.core.storage.GridStorage;
import de.bluecolored.bluemap.core.storage.ItemStorage;
import de.bluecolored.bluemap.core.storage.MapStorage;
import de.bluecolored.bluemap.core.storage.compression.CompressedInputStream;
import de.bluecolored.bluemap.core.storage.compression.Compression;
import de.bluecolored.bluemap.core.util.ResourceUtil;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.NoSuchElementException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@RequiredArgsConstructor
@Getter @Setter
public class MapStorageRequestHandler extends HttpGetHandler {

    private static final Pattern TILE_PATTERN = Pattern.compile("tiles/([\\d/]+)/x(-?[\\d/]+)z(-?[\\d/]+).*");

    private @NonNull MapStorage mapStorage;

    @Override
    public HttpResponse handleGet(HttpRequest request) {
        String path = request.getPath();

        // normalize path
        if (path.startsWith("/")) path = path.substring(1);
        if (path.endsWith("/")) path = path.substring(0, path.length() - 1);

        // a ".gz" suffix requests the item as a gzip-file, instead of using a content-encoding
        boolean asGzipFile = path.endsWith(".gz");
        if (asGzipFile) path = path.substring(0, path.length() - 3);

        String contentType = ContentTypeRegistry.fromFileName(path);

        try {
            Matcher tileMatcher = TILE_PATTERN.matcher(path);
            boolean isTile = tileMatcher.matches();

            ItemStorage item = isTile ? findTile(tileMatcher) : findMetaItem(path);
            if (item == null) return new HttpResponse(HttpStatusCode.NOT_FOUND);

            // get the fingerprint before reading, so a concurrent write can't pair old data with a new fingerprint
            String fingerprint = item.fingerprint();
            CompressedInputStream data = item.read();
            if (data == null) return new HttpResponse(isTile ? HttpStatusCode.NO_CONTENT : HttpStatusCode.NOT_FOUND);

            return ResourceUtil.closeOnError(data, in -> {
                HttpResponse response = new HttpResponse(HttpStatusCode.OK);
                response.setHeader("Content-Type", contentType);
                response.setHeader("Vary", "Accept-Encoding");
                if (fingerprint != null) response.setHeader("ETag", new ETag(fingerprint, true).toString());

                if (asGzipFile) {
                    response.setBody(in.recompress(Compression.GZIP));
                } else {
                    Compression encoding = selectEncoding(request, in.getCompression(), contentType);
                    if (encoding != Compression.NONE) response.setHeader("Content-Encoding", encoding.getId());
                    response.setBody(in.recompress(encoding));
                }

                return response;
            });
        } catch (NumberFormatException | NoSuchElementException ignore) {
            return new HttpResponse(HttpStatusCode.NOT_FOUND);
        } catch (IOException ex) {
            Logger.global.logError("Failed to read map-tile for web-request.", ex);
            return new HttpResponse(HttpStatusCode.INTERNAL_SERVER_ERROR);
        }
    }

    private ItemStorage findTile(Matcher tileMatcher) {
        int lod = Integer.parseInt(tileMatcher.group(1));
        int x = Integer.parseInt(tileMatcher.group(2).replace("/", ""));
        int z = Integer.parseInt(tileMatcher.group(3).replace("/", ""));

        GridStorage tiles = lod == 0 ? mapStorage.hiresTiles() : mapStorage.lowresTiles(lod);
        return tiles.cell(x, z);
    }

    private @Nullable ItemStorage findMetaItem(String path) {
        return switch (path) {
            case "settings.json" -> mapStorage.settings();
            case "textures.json" -> mapStorage.textures();
            case "live/markers.json" -> mapStorage.markers();
            case "live/players.json" -> mapStorage.players();
            default -> path.startsWith("assets/") ? mapStorage.asset(path.substring(7)) : null;
        };
    }

    private static Compression selectEncoding(HttpRequest request, Compression storedEncoding, String contentType) {
        if (storedEncoding != Compression.NONE && request.acceptsEncoding(storedEncoding.getId())) return storedEncoding;

        // png's are already compressed
        if (!contentType.equals("image/png") && request.acceptsEncoding(Compression.GZIP.getId())) return Compression.GZIP;

        return Compression.NONE;
    }

}
