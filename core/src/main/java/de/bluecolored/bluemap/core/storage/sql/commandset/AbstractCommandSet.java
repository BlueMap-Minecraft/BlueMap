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
package de.bluecolored.bluemap.core.storage.sql.commandset;

import com.github.benmanes.caffeine.cache.Cache;
import de.bluecolored.bluemap.core.logger.Logger;
import de.bluecolored.bluemap.core.storage.compression.Compression;
import de.bluecolored.bluemap.core.storage.sql.Database;
import de.bluecolored.bluemap.core.util.Caches;
import de.bluecolored.bluemap.core.util.Key;
import lombok.SneakyThrows;
import org.intellij.lang.annotations.Language;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.sql.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.regex.Pattern;

@SuppressWarnings("SqlSourceToSinkFlow")
public abstract class AbstractCommandSet implements CommandSet {

    private static final String TABLE_PREFIX_PLACEHOLDER = "${prefix}";
    private static final Pattern VALID_TABLE_PREFIX = Pattern.compile("[a-z0-9_]{0,32}");

    protected final Database db;
    protected final String tablePrefix;

    private final Map<String, String> resolvedStatements = new ConcurrentHashMap<>();

    protected final Cache<String, Integer> mapKeys = Caches.build();
    protected final Cache<Compression, Integer> compressionKeys = Caches.build();
    protected final Cache<Key, Integer> itemStorageKeys = Caches.build();
    protected final Cache<Key, Integer> gridStorageKeys = Caches.build();

    protected AbstractCommandSet(Database db, String tablePrefix) {
        if (!isValidTablePrefix(tablePrefix))
            throw new IllegalArgumentException("Invalid table-prefix '" + tablePrefix + "'");

        this.db = db;
        this.tablePrefix = tablePrefix;
    }

    @Language("sql")
    public abstract String listExistingTablesStatement();

    @Language("sql")
    public abstract String createMapTableStatement();

    @Language("sql")
    public abstract String createCompressionTableStatement();

    @Language("sql")
    public abstract String createItemStorageTableStatement();

    @Language("sql")
    public abstract String createItemStorageDataTableStatement();

    @Language("sql")
    public abstract String createGridStorageTableStatement();

    @Language("sql")
    public abstract String createGridStorageDataTableStatement();

    @Override
    public void initializeTables() throws IOException {
        db.run(connection -> {
            try {
                Set<String> tables = new HashSet<>(6);
                ResultSet result = executeQuery(connection, listExistingTablesStatement());
                while (result.next()) {
                    tables.add(result.getString(1));
                }

                if (tables.containsAll(Set.of(
                        tablePrefix + "map",
                        tablePrefix + "compression",
                        tablePrefix + "item_storage",
                        tablePrefix + "item_storage_data",
                        tablePrefix + "grid_storage",
                        tablePrefix + "grid_storage_data"
                ))) return;
            } catch (SQLException ex) {
                Logger.global.logWarning("Failed to check for existing tables, will try to create them...");
                Logger.global.logDebug(ex.toString());
            }

            // create tables (if not exists)
            executeUpdate(connection, createMapTableStatement());
            executeUpdate(connection, createCompressionTableStatement());
            executeUpdate(connection, createItemStorageTableStatement());
            executeUpdate(connection, createItemStorageDataTableStatement());
            executeUpdate(connection, createGridStorageTableStatement());
            executeUpdate(connection, createGridStorageDataTableStatement());
        });
    }

    @Language("sql")
    public abstract String itemStorageWriteStatement();

    @Override
    public void writeItem(String mapId, Key key, Compression compression, byte[] bytes) throws IOException {
        Integer mapKey = mapKey(mapId, true);
        Integer storageKey = itemStorageKey(key, true);
        Integer compressionKey = compressionKey(compression, true);

        if (mapKey == null || storageKey == null || compressionKey == null)
            throw new IOException("Map and/or Storage keys could not be created!");

        db.run(connection -> executeUpdate(connection,
                itemStorageWriteStatement(),
                mapKey, storageKey, compressionKey,
                bytes
        ));
    }

    @Language("sql")
    public abstract String itemStorageReadStatement();

    @Override
    public byte @Nullable [] readItem(String mapId, Key key, Compression compression) throws IOException {
        Integer mapKey = mapKey(mapId, false);
        Integer storageKey = itemStorageKey(key, false);
        Integer compressionKey = compressionKey(compression, false);

        if (mapKey == null || storageKey == null || compressionKey == null)
            return null;

        return db.run(connection -> {
            ResultSet result = executeQuery(connection,
                    itemStorageReadStatement(),
                    mapKey, storageKey, compressionKey
            );
            if (!result.next()) return null;
            return result.getBytes(1);
        });
    }

    @Language("sql")
    public abstract String itemStorageDeleteStatement();

    @Override
    public void deleteItem(String mapId, Key key) throws IOException {
        Integer mapKey = mapKey(mapId, false);
        Integer storageKey = itemStorageKey(key, false);

        if (mapKey == null || storageKey == null) return;

        db.run(connection -> executeUpdate(connection,
                itemStorageDeleteStatement(),
                mapKey, storageKey
        ));
    }

    @Language("sql")
    public abstract String itemStorageHasStatement();

    @Override
    public boolean hasItem(String mapId, Key key, Compression compression) throws IOException {
        Integer mapKey = mapKey(mapId, false);
        Integer storageKey = itemStorageKey(key, false);
        Integer compressionKey = compressionKey(compression, false);

        if (mapKey == null || storageKey == null || compressionKey == null)
            return false;

        return db.run(connection -> {
            ResultSet result = executeQuery(connection,
                    itemStorageHasStatement(),
                    mapKey, storageKey, compressionKey
            );
            if (!result.next()) throw new IllegalStateException("Counting query returned empty result!");
            return result.getBoolean(1);
        });
    }

    @Language("sql")
    public abstract String gridStorageWriteStatement();

    @Override
    public void writeGridItem(
            String mapId, Key key, int x, int z, Compression compression,
            byte[] bytes
    ) throws IOException {
        Integer mapKey = mapKey(mapId, true);
        Integer storageKey = gridStorageKey(key, true);
        Integer compressionKey = compressionKey(compression, true);

        if (mapKey == null || storageKey == null || compressionKey == null)
            throw new IOException("Map and/or Storage keys could not be created!");

        db.run(connection -> executeUpdate(connection,
                gridStorageWriteStatement(),
                mapKey, storageKey, x, z, compressionKey,
                bytes
        ));
    }

    @Language("sql")
    public abstract String gridStorageReadStatement();

    @Override
    public byte @Nullable [] readGridItem(
            String mapId, Key key, int x, int z, Compression compression
    ) throws IOException {
        Integer mapKey = mapKey(mapId, false);
        Integer storageKey = gridStorageKey(key, false);
        Integer compressionKey = compressionKey(compression, false);

        if (mapKey == null || storageKey == null || compressionKey == null)
            return null;

        return db.run(connection -> {
            ResultSet result = executeQuery(connection,
                    gridStorageReadStatement(),
                    mapKey, storageKey, x, z, compressionKey
            );
            if (!result.next()) return null;
            return result.getBytes(1);
        });
    }

    @Language("sql")
    public abstract String gridStorageDeleteStatement();

    @Override
    public void deleteGridItem(
            String mapId, Key key, int x, int z
    ) throws IOException {
        Integer mapKey = mapKey(mapId, false);
        Integer storageKey = gridStorageKey(key, false);

        if (mapKey == null || storageKey == null) return;

        db.run(connection -> executeUpdate(connection,
                gridStorageDeleteStatement(),
                mapKey, storageKey, x, z
        ));
    }

    @Language("sql")
    public abstract String gridStorageHasStatement();

    @Override
    public boolean hasGridItem(
            String mapId, Key key, int x, int z, Compression compression
    ) throws IOException {
        Integer mapKey = mapKey(mapId, false);
        Integer storageKey = gridStorageKey(key, false);
        Integer compressionKey = compressionKey(compression, false);

        if (mapKey == null || storageKey == null || compressionKey == null)
            return false;

        return db.run(connection -> {
            ResultSet result = executeQuery(connection,
                    gridStorageHasStatement(),
                    mapKey, storageKey, x, z, compressionKey
            );
            if (!result.next()) throw new IllegalStateException("Counting query returned empty result!");
            return result.getBoolean(1);
        });
    }

    @Language("sql")
    public abstract String gridStorageListStatement();

    @Override
    public TilePosition[] listGridItems(
            String mapId, Key key, Compression compression,
            int start, int count
    ) throws IOException {
        Integer mapKey = mapKey(mapId, false);
        Integer storageKey = gridStorageKey(key, false);
        Integer compressionKey = compressionKey(compression, false);

        if (mapKey == null || storageKey == null || compressionKey == null)
            return new TilePosition[0];

        return db.run(connection -> {
            ResultSet result = executeQuery(connection,
                    gridStorageListStatement(),
                    mapKey, storageKey, compressionKey,
                    count, start
            );

            TilePosition[] tiles = new TilePosition[count];
            int i = 0;
            while (result.next()) {
                tiles[i++] = new TilePosition(
                        result.getInt(1),
                        result.getInt(2)
                );
            }

            if (i < count) {
                TilePosition[] trimmed = new TilePosition[i];
                System.arraycopy(tiles, 0, trimmed, 0, i);
                tiles = trimmed;
            }

            return tiles;
        });
    }

    @Language("sql")
    public abstract String gridStorageCountMapItemsStatement();

    @Override
    public int countMapGridsItems(String mapId) throws IOException {
        Integer mapKey = mapKey(mapId, false);
        if (mapKey == null) return 0;

        return db.run(connection -> {
            ResultSet result = executeQuery(connection,
                    gridStorageCountMapItemsStatement(),
                    mapKey
            );
            if (!result.next()) throw new IllegalStateException("Counting query returned empty result!");
            return result.getInt(1);
        });
    }

    @Language("sql")
    public abstract String gridStoragePurgeMapStatement();

    @Override
    public int purgeMapGrids(String mapId, int limit) throws IOException {
        Integer mapKey = mapKey(mapId, false);
        if (mapKey == null) return 0;

        return db.run(connection -> {
            return executeUpdate(connection,
                    gridStoragePurgeMapStatement(),
                    mapKey, limit
            );
        });
    }

    @Language("sql")
    public abstract String purgeMapStatement();

    @Override
    public void purgeMap(String mapId) throws IOException {
        synchronized (mapKeys) {
            Integer mapKey = mapKey(mapId, false);
            if (mapKey == null) return;

            db.run(connection -> executeUpdate(connection,
                    purgeMapStatement(),
                    mapKey
            ));
            mapKeys.invalidate(mapId);
        }
    }

    @Language("sql")
    public abstract String hasMapStatement();

    @Override
    public boolean hasMap(String mapId) throws IOException {
        return db.run(connection -> {
            ResultSet result = executeQuery(connection,
                    hasMapStatement(),
                    mapId
            );
            if (!result.next()) throw new IllegalStateException("Counting query returned empty result!");
            return result.getBoolean(1);
        });
    }

    @Language("sql")
    public abstract String listMapIdsStatement();

    @Override
    public String[] listMapIds(int start, int count) throws IOException {
        return db.run(connection -> {
            ResultSet result = executeQuery(connection,
                    listMapIdsStatement(),
                    count, start
            );
            List<String> mapIds = new ArrayList<>();
            while (result.next()) {
                mapIds.add(result.getString(1));
            }
            return mapIds.toArray(String[]::new);
        });
    }

    @Language("sql")
    public abstract String findMapKeyStatement();

    @Language("sql")
    public abstract String createMapKeyStatement();

    public @Nullable Integer mapKey(String mapId, boolean create) throws IOException {
        synchronized (mapKeys) { // synchronize to protect from purging
            return key(
                    mapId, Function.identity(),
                    mapKeys, create,
                    findMapKeyStatement(),
                    createMapKeyStatement()
            );
        }
    }

    @Language("sql")
    public abstract String findCompressionKeyStatement();

    @Language("sql")
    public abstract String createCompressionKeyStatement();

    public @Nullable Integer compressionKey(Compression compression, boolean create) throws IOException {
        return key(
                compression, c -> c.getKey().getFormatted(),
                compressionKeys, create,
                findCompressionKeyStatement(),
                createCompressionKeyStatement()
        );
    }

    @Language("sql")
    public abstract String findItemStorageKeyStatement();

    @Language("sql")
    public abstract String createItemStorageKeyStatement();

    public @Nullable Integer itemStorageKey(Key key, boolean create) throws IOException {
        return key(
                key, Key::getFormatted,
                itemStorageKeys, create,
                findItemStorageKeyStatement(),
                createItemStorageKeyStatement()
        );
    }

    @Language("sql")
    public abstract String findGridStorageKeyStatement();

    @Language("sql")
    public abstract String createGridStorageKeyStatement();

    public @Nullable Integer gridStorageKey(Key key, boolean create) throws IOException {
        return key(
                key, Key::getFormatted,
                gridStorageKeys, create,
                findGridStorageKeyStatement(),
                createGridStorageKeyStatement()
        );
    }

    @Override
    public boolean isClosed() {
        return db.isClosed();
    }

    @Override
    public void close() throws IOException {
        db.close();
    }

    protected ResultSet executeQuery(Connection connection, @Language("sql") String sql, Object... parameters) throws SQLException {
        return prepareStatement(connection, sql, parameters).executeQuery();
    }

    @SuppressWarnings("UnusedReturnValue")
    protected int executeUpdate(Connection connection, @Language("sql") String sql, Object... parameters) throws SQLException {
        return prepareStatement(connection, sql, parameters).executeUpdate();
    }

    @SuppressWarnings("RedundantThrows")
    private <K> @Nullable Integer key(
            K key, Function<K, String> keyFormatter,
            Cache<K, Integer> cache, boolean create,
            @Language("sql") String findStatement,
            @Language("sql") String createStatement
    ) throws IOException {
        return cache.get(key, k -> findOrCreateKey(keyFormatter.apply(k), create, findStatement, createStatement));
    }

    @SneakyThrows(IOException.class)
    private @Nullable Integer findOrCreateKey(
            String key, boolean create,
            @Language("sql") String findStatement,
            @Language("sql") String createStatement
    ) {
        return db.run(connection -> {
            ResultSet result = executeQuery(connection, findStatement, key);
            if (result.next()) return result.getInt(1);

            if (!create) return null;

            PreparedStatement statement = prepareStatementReturningKeys(connection, createStatement);
            statement.setString(1, key);
            statement.executeUpdate();

            ResultSet keys = statement.getGeneratedKeys();
            if (!keys.next()) throw new IllegalStateException("No generated key returned!");
            return keys.getInt(1);
        });
    }

    private PreparedStatement prepareStatement(Connection connection, @Language("sql") String sql, Object... parameters) throws SQLException {
        // we only use this prepared statement once, but the DB-Driver caches those and reuses them
        PreparedStatement statement = connection.prepareStatement(resolveStatement(sql));
        for (int i = 0; i < parameters.length; i++) {
            statement.setObject(i + 1, parameters[i]);
        }
        return statement;
    }

    private PreparedStatement prepareStatementReturningKeys(Connection connection, @Language("sql") String sql) throws SQLException {
        return connection.prepareStatement(resolveStatement(sql), Statement.RETURN_GENERATED_KEYS);
    }

    private String resolveStatement(@Language("sql") String sql) {
        return resolvedStatements.computeIfAbsent(sql, s -> s.replace(TABLE_PREFIX_PLACEHOLDER, tablePrefix));
    }

    @SuppressWarnings("BooleanMethodIsAlwaysInverted")
    public static boolean isValidTablePrefix(@Nullable String tablePrefix) {
        return tablePrefix != null && VALID_TABLE_PREFIX.matcher(tablePrefix).matches();
    }

}
