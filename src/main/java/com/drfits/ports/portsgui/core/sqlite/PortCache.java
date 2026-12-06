package com.drfits.ports.portsgui.core.sqlite;

import com.drfits.ports.portsgui.core.PortMetadata;
import com.drfits.ports.portsgui.core.PortMetadataStore;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Disk cache for the port catalogue: static metadata from the PortIndex, one generation at a
 * time. A rebuild writes a new generation and then flips the active pointer, so the old
 * generation keeps serving reads while the new one is being written and a crash mid-rebuild
 * leaves the previous data intact.
 *
 * <p>Two connections share the file: one writer owned by the loader's thread, one reader used by
 * the inspector. WAL lets the reader work while the writer streams a rebuild. The building
 * generation is published in {@code meta} as soon as it starts and the writer commits every
 * {@value #BATCH} rows, so a warm-up phase becomes readable long before the final commit; the
 * final commit only flips the active pointer.
 */
public final class PortCache implements PortMetadataStore, AutoCloseable {

    public static final int SCHEMA = 3;

    static final int MAX_DEPENDENTS = 200;
    /** Rows written between two commits of a building generation. */
    static final int BATCH = 500;
    private static final char SEPARATOR = '\u001F';
    private static final String ACTIVE_GEN = "active_gen";
    private static final String BUILDING_GEN = "building_gen";
    private static final String FINGERPRINT = "fingerprint";
    /** Names per {@code in (…)} list so SQLite's variable cap is never reached. */
    private static final int DESCRIPTION_BATCH = 400;

    private final Path file;
    private NativeSqlite writer;
    private NativeSqlite reader;
    private final Object writeLock = new Object();
    private final Object readLock = new Object();
    private int openGeneration;
    private int openRows;
    /** Settings switch; off deletes the file, so a disabled cache owns no disk space. */
    private volatile boolean enabled = true;

    public PortCache(Path file) {
        this.file = file;
        try {
            open();
        } catch (RuntimeException failure) {
            closeQuietly();
            throw failure;
        }
    }

    /** Opens the writer, creates the schema and opens the reader; the file may be new. */
    private void open() {
        writer = new NativeSqlite(file);
        try {
            configure(writer);
            createSchema(writer);
            recoverBuilding();
            reader = new NativeSqlite(file);
            configure(reader);
        } catch (RuntimeException failure) {
            closeQuietly();
            throw failure;
        }
    }

    private void closeQuietly() {
        if (reader != null) {
            reader.close();
            reader = null;
        }
        if (writer != null) {
            writer.close();
            writer = null;
        }
    }

    public Path file() {
        return file;
    }

    /** Cache usage switch. Off unlinks the file; on recreates an empty one. */
    public boolean enabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        if (enabled) {
            synchronized (writeLock) {
                if (this.enabled) {
                    return;
                }
                this.enabled = true;
                try {
                    open();
                } catch (RuntimeException failure) {
                    this.enabled = false;
                    throw failure;
                }
            }
            return;
        }
        synchronized (writeLock) {
            if (!this.enabled) {
                return;
            }
            synchronized (readLock) {
                this.enabled = false;
                discardStorageLocked();
            }
        }
    }

    /**
     * Empties and unlinks the database while both connections are shut, so a disabled cache leaves
     * no file, WAL or shared-memory sidecar behind. The next {@link #setEnabled(boolean)} recreates
     * the schema; a rebuild then fills it from scratch.
     */
    private void discardStorageLocked() {
        if (openGeneration != 0) {
            openGeneration = 0;
            openRows = 0;
            try {
                writer.exec("rollback");
            } catch (NativeSqlite.SqliteException ignored) {
                // No transaction left to roll back; the file is deleted below anyway.
            }
        }
        if (reader != null) {
            reader.close();
            reader = null;
        }
        if (writer != null) {
            try {
                writer.exec("begin immediate");
                writer.exec("delete from port");
                writer.exec("delete from dep");
                writer.exec("delete from detail");
                writer.exec("delete from meta where key <> 'schema'");
                writer.exec("commit");
                writer.exec("pragma wal_checkpoint(truncate)");
            } catch (NativeSqlite.SqliteException ignored) {
                // The unlink below still reclaims the space, even if the rows could not be removed.
            }
            writer.close();
            writer = null;
        }
        delete(file);
        delete(file.resolveSibling(file.getFileName() + "-wal"));
        delete(file.resolveSibling(file.getFileName() + "-shm"));
    }

    private static void delete(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException | RuntimeException ignored) {
            // A file another process still holds is gone once that process exits; best effort here.
        }
    }

    /** Fingerprint of the generation that is currently serving reads. */
    public Optional<String> activeFingerprint() {
        synchronized (readLock) {
            return reader == null ? Optional.empty() : meta(reader, FINGERPRINT);
        }
    }

    /** One port's static metadata, preferring the generation that is being built right now. */
    @Override
    public Optional<PortMetadata> find(String name) {
        if (!enabled || name == null || name.isBlank()) {
            return Optional.empty();
        }
        synchronized (readLock) {
            if (reader == null) {
                return Optional.empty();
            }
            for (int generation : readingGenerations()) {
                Optional<PortMetadata> found = findIn(generation, name.strip());
                if (found.isPresent()) {
                    return found;
                }
            }
            return Optional.empty();
        }
    }

    private Optional<PortMetadata> findIn(int generation, String name) {
        if (generation <= 0) {
            return Optional.empty();
        }
        try (NativeSqlite.Statement statement = reader.prepare(
                "select name, version, revision, categories, platforms, homepage, license, "
                        + "maintainers, description, long_description, variants, build_deps, "
                        + "runtime_deps from port where gen = ?1 and name = ?2")) {
            statement.bind(1, generation).bind(2, name);
            if (!statement.step()) {
                return Optional.empty();
            }
            return Optional.of(new PortMetadata(
                    statement.text(0),
                    statement.text(1),
                    statement.text(2),
                    items(statement.text(3)),
                    items(statement.text(4)),
                    statement.text(5),
                    statement.text(6),
                    items(statement.text(7)),
                    statement.text(8),
                    statement.text(9),
                    items(statement.text(10)),
                    items(statement.text(11)),
                    items(statement.text(12))));
        }
    }

    /** Short descriptions from the building generation first, then the active one. */
    @Override
    public Map<String, String> descriptions(Set<String> names) {
        if (!enabled || names == null || names.isEmpty()) {
            return Map.of();
        }
        synchronized (readLock) {
            if (reader == null) {
                return Map.of();
            }
            Map<String, String> descriptions = new LinkedHashMap<>();
            LinkedHashSet<String> remaining = new LinkedHashSet<>();
            for (String name : names) {
                if (name != null && !name.isBlank()) {
                    remaining.add(name.strip());
                }
            }
            for (int generation : readingGenerations()) {
                if (remaining.isEmpty()) {
                    break;
                }
                readDescriptionsIn(generation, remaining, descriptions);
                remaining.removeAll(descriptions.keySet());
            }
            return Map.copyOf(descriptions);
        }
    }

    private void readDescriptionsIn(int generation, Set<String> names,
                                    Map<String, String> target) {
        if (generation <= 0) {
            return;
        }
        List<String> batch = new ArrayList<>(names);
        for (int start = 0; start < batch.size(); start += DESCRIPTION_BATCH) {
            List<String> chunk = batch.subList(start,
                    Math.min(batch.size(), start + DESCRIPTION_BATCH));
            String placeholders = String.join(",", java.util.Collections.nCopies(chunk.size(), "?"));
            try (NativeSqlite.Statement statement = reader.prepare(
                    "select name, description from port where gen = ?1 and name in ("
                            + placeholders + ")")) {
                statement.bind(1, generation);
                for (int i = 0; i < chunk.size(); i++) {
                    statement.bind(i + 2, chunk.get(i));
                }
                while (statement.step()) {
                    String name = statement.text(0);
                    String description = statement.text(1);
                    if (name != null && description != null && !description.isBlank()) {
                        target.putIfAbsent(name, description);
                    }
                }
            }
        }
    }

    /**
     * Raw {@code port variants} output cached for one port, building generation first. An empty
     * string is a real answer: the port has no variants, so no CLI call is needed.
     */
    public Optional<String> variantsText(String name) {
        if (!enabled || name == null || name.isBlank()) {
            return Optional.empty();
        }
        synchronized (readLock) {
            if (reader == null) {
                return Optional.empty();
            }
            for (int generation : readingGenerations()) {
                Optional<String> found = variantsTextIn(generation, name.strip());
                if (found.isPresent()) {
                    return found;
                }
            }
            return Optional.empty();
        }
    }

    private Optional<String> variantsTextIn(int generation, String name) {
        if (generation <= 0) {
            return Optional.empty();
        }
        try (NativeSqlite.Statement statement = reader.prepare(
                "select variants_text from detail where gen = ?1 and port = ?2")) {
            statement.bind(1, generation).bind(2, name);
            return statement.step() ? Optional.ofNullable(statement.text(0)) : Optional.empty();
        }
    }

    /**
     * Caches the raw variants text for one port of {@code gen}. Safe to call after the generation
     * committed; a write while another generation is open is skipped instead of joining that
     * transaction.
     */
    public void putVariants(int gen, String name, String text) {
        if (name == null || name.isBlank() || text == null) {
            return;
        }
        synchronized (writeLock) {
            if (!enabled || writer == null) {
                return;
            }
            if (openGeneration != 0 && openGeneration != gen) {
                return;
            }
            boolean ownTransaction = openGeneration == 0;
            if (ownTransaction) {
                writer.exec("begin immediate");
            }
            try {
                try (NativeSqlite.Statement statement = writer.prepare(
                        "insert or replace into detail(gen, port, variants_text) values(?1, ?2, ?3)")) {
                    statement.bind(1, gen).bind(2, name.strip()).bind(3, text).step();
                }
                if (ownTransaction) {
                    writer.exec("commit");
                }
            } catch (RuntimeException failure) {
                if (ownTransaction) {
                    try {
                        writer.exec("rollback");
                    } catch (NativeSqlite.SqliteException ignored) {
                        // The cache is disposable; the next rebuild rewrites the row anyway.
                    }
                }
                throw failure;
            }
        }
    }

    /** Ports whose dependency list names {@code dependency}, building generation first. */
    @Override
    public List<String> dependents(String dependency) {
        if (!enabled || dependency == null || dependency.isBlank()) {
            return List.of();
        }
        synchronized (readLock) {
            if (reader == null) {
                return List.of();
            }
            for (int generation : readingGenerations()) {
                List<String> names = dependentsIn(generation, dependency.strip());
                if (!names.isEmpty()) {
                    return names;
                }
            }
            return List.of();
        }
    }

    private List<String> dependentsIn(int generation, String dependency) {
        if (generation <= 0) {
            return List.of();
        }
        List<String> names = new ArrayList<>();
        try (NativeSqlite.Statement statement = reader.prepare(
                "select distinct port from dep where gen = ?1 and dep = ?2 "
                        + "order by port limit " + MAX_DEPENDENTS)) {
            statement.bind(1, generation).bind(2, dependency);
            while (statement.step() && names.size() < MAX_DEPENDENTS) {
                String value = statement.text(0);
                if (value != null && !value.isBlank()) {
                    names.add(value);
                }
            }
        }
        return List.copyOf(names);
    }

    /** Number of ports in the active generation; zero when nothing was ever written. */
    public int size() {
        synchronized (readLock) {
            if (reader == null) {
                return 0;
            }
            int active = activeGeneration();
            if (active <= 0) {
                return 0;
            }
            try (NativeSqlite.Statement statement = reader.prepare(
                    "select count(*) from port where gen = ?1")) {
                statement.bind(1, active);
                return statement.step() ? (int) statement.longAt(0) : 0;
            }
        }
    }

    /** True when {@code gen} is the generation currently serving reads. */
    public boolean isActive(int gen) {
        synchronized (writeLock) {
            return enabled && writer != null && gen > 0 && gen == activeGeneration();
        }
    }

    /** Starts a new generation, publishes it as building and returns its number. */
    public int beginGeneration() {
        synchronized (writeLock) {
            if (!enabled || writer == null) {
                return 0;
            }
            int next = nextGeneration() + 1;
            writer.exec("begin immediate");
            writer.exec("delete from port where gen = " + next);
            writer.exec("delete from dep where gen = " + next);
            writer.exec("commit");
            writer.exec("begin immediate");
            putMetaValue(BUILDING_GEN, String.valueOf(next));
            writer.exec("commit");
            writer.exec("begin immediate");
            openGeneration = next;
            openRows = 0;
            return next;
        }
    }

    /**
     * Writes one port into the generation opened by {@link #beginGeneration}. Every
     * {@value #BATCH} rows the batch is committed so readers see the growing generation.
     */
    public void put(int gen, PortMetadata port) {
        synchronized (writeLock) {
            if (!enabled || writer == null) {
                return;
            }
            if (openGeneration != gen) {
                writer.exec("begin immediate");
                openGeneration = gen;
                openRows = 0;
            }
            try (NativeSqlite.Statement insert = writer.prepare(
                    "insert or replace into port(gen, name, version, revision, categories, platforms, "
                            + "homepage, license, maintainers, description, long_description, variants, "
                            + "build_deps, runtime_deps) values(?1, ?2, ?3, ?4, ?5, ?6, ?7, ?8, ?9, "
                            + "?10, ?11, ?12, ?13, ?14)")) {
                insert.bind(1, gen)
                        .bind(2, port.name())
                        .bind(3, port.version())
                        .bind(4, port.revision())
                        .bind(5, join(port.categories()))
                        .bind(6, join(port.platforms()))
                        .bind(7, port.homepage())
                        .bind(8, port.license())
                        .bind(9, join(port.maintainers()))
                        .bind(10, port.description())
                        .bind(11, port.longDescription())
                        .bind(12, join(port.variants()))
                        .bind(13, join(port.buildDependencies()))
                        .bind(14, join(port.runtimeDependencies()))
                        .step();
            }
            try (NativeSqlite.Statement insert = writer.prepare(
                    "insert or ignore into dep(gen, port, dep, role) values(?1, ?2, ?3, ?4)")) {
                for (String dependency : port.buildDependencies()) {
                    insert.reset().bind(1, gen).bind(2, port.name())
                            .bind(3, dependency).bind(4, "build").step();
                }
                for (String dependency : port.runtimeDependencies()) {
                    insert.reset().bind(1, gen).bind(2, port.name())
                            .bind(3, dependency).bind(4, "runtime").step();
                }
            }
            if (++openRows >= BATCH) {
                flushLocked();
            }
        }
    }

    /** Commits the rows written so far so readers can see this phase before it finishes. */
    public void flush(int gen) {
        synchronized (writeLock) {
            if (enabled && writer != null && openGeneration == gen) {
                flushLocked();
            }
        }
    }

    /**
     * Drops every cached row and the active fingerprint. The schema stays, so the next rebuild
     * starts in a clean file; the space is reclaimed on a best-effort VACUUM. Runs off the FX
     * thread, like any other writer.
     */
    public void clear() {
        synchronized (writeLock) {
            if (writer == null) {
                return;
            }
            if (openGeneration != 0) {
                openGeneration = 0;
                openRows = 0;
                try {
                    writer.exec("rollback");
                } catch (NativeSqlite.SqliteException ignored) {
                    // No transaction left to roll back; the deletes below still clean the rows.
                }
            }
            writer.exec("begin immediate");
            try {
                writer.exec("delete from port");
                writer.exec("delete from dep");
                writer.exec("delete from detail");
                writer.exec("delete from meta where key <> 'schema'");
                writer.exec("commit");
            } catch (NativeSqlite.SqliteException failure) {
                try {
                    writer.exec("rollback");
                } catch (NativeSqlite.SqliteException ignored) {
                    // The cache is disposable; a failed clear just leaves the rows in place.
                }
                throw failure;
            }
            try {
                writer.exec("pragma wal_checkpoint(truncate)");
                writer.exec("vacuum");
            } catch (NativeSqlite.SqliteException ignored) {
                // Reclaiming the file is optional; the rows are already gone.
            }
        }
    }

    /** Flips the active generation to {@code gen}, then drops every older row. */
    public void commit(int gen, String fingerprint) {        synchronized (writeLock) {
            if (!enabled || writer == null) {
                return;
            }
            flush(gen);
            try {
                writer.exec("begin immediate");
                putMetaValue(ACTIVE_GEN, String.valueOf(gen));
                putMetaValue(FINGERPRINT, fingerprint);
                writer.exec("delete from meta where key = '" + BUILDING_GEN + "'");
                writer.exec("commit");
            } catch (NativeSqlite.SqliteException failure) {
                abandon(gen);
                throw failure;
            }
            writer.exec("delete from dep where gen <> " + gen);
            writer.exec("delete from port where gen <> " + gen);
            writer.exec("delete from detail where gen <> " + gen);
        }
    }

    /** Drops a half-written generation; the active one is untouched. */
    public void abandon(int gen) {
        synchronized (writeLock) {
            if (writer == null) {
                return;
            }
            if (openGeneration == gen) {
                openGeneration = 0;
                openRows = 0;
                try {
                    writer.exec("rollback");
                } catch (NativeSqlite.SqliteException ignored) {
                    // No transaction left to roll back; the deletes below still clean the rows.
                }
            }
            try {
                writer.exec("delete from dep where gen = " + gen);
                writer.exec("delete from port where gen = " + gen);
                writer.exec("delete from detail where gen = " + gen);
                writer.exec("delete from meta where key = '" + BUILDING_GEN
                        + "' and value = '" + gen + "'");
            } catch (NativeSqlite.SqliteException ignored) {
                // A locked or read-only cache is not worth failing the app over.
            }
        }
    }

    private void flushLocked() {
        writer.exec("commit");
        openGeneration = 0;
        openRows = 0;
    }

    /** Building generation first, then the active one; zero entries are dropped. */
    private int[] readingGenerations() {
        int building = meta(reader, BUILDING_GEN).map(PortCache::number).orElse(0);
        int active = activeGeneration();
        if (building > 0 && building != active) {
            return new int[]{building, active};
        }
        return new int[]{active};
    }

    /**
     * A crash during a rebuild leaves committed partial rows behind. They are not the active
     * generation, so they are deleted on open instead of being served forever.
     */
    private void recoverBuilding() {
        int building = meta(writer, BUILDING_GEN).map(PortCache::number).orElse(0);
        if (building <= 0) {
            return;
        }
        int active = meta(writer, ACTIVE_GEN).map(PortCache::number).orElse(0);
        if (building != active) {
            writer.exec("delete from dep where gen = " + building);
            writer.exec("delete from port where gen = " + building);
            writer.exec("delete from detail where gen = " + building);
        }
        writer.exec("delete from meta where key = '" + BUILDING_GEN + "'");
    }

    private int activeGeneration() {
        return reader == null ? 0 : meta(reader, ACTIVE_GEN).map(PortCache::number).orElse(0);
    }

    private int nextGeneration() {
        synchronized (writeLock) {
            try (NativeSqlite.Statement statement = writer.prepare(
                    "select coalesce(max(gen), 0) from port")) {
                return statement.step() ? (int) statement.longAt(0) : 0;
            }
        }
    }

    private static Optional<String> meta(NativeSqlite db, String key) {
        try (NativeSqlite.Statement statement = db.prepare("select value from meta where key = ?1")) {
            statement.bind(1, key);
            return statement.step() ? Optional.ofNullable(statement.text(0)) : Optional.empty();
        }
    }

    private void putMetaValue(String key, String value) {
        try (NativeSqlite.Statement statement = writer.prepare(
                "insert or replace into meta(key, value) values(?1, ?2)")) {
            statement.bind(1, key).bind(2, value).step();
        }
    }

    private static int number(String value) {
        try {
            return Integer.parseInt(value.strip());
        } catch (NumberFormatException | NullPointerException invalid) {
            return 0;
        }
    }

    private static void configure(NativeSqlite db) {
        db.busyTimeout(1_000);
        db.exec("pragma journal_mode = wal");
        db.exec("pragma synchronous = normal");
        db.exec("pragma cache_size = -8192");
        // The cache is a point-lookup store: the 8 MB page cache plus the OS file cache is
        // enough, and a 64 MB mapping of the whole database counted against the process RSS.
        db.exec("pragma mmap_size = 0");
    }

    private static void createSchema(NativeSqlite db) {
        db.exec("create table if not exists meta(key text primary key, value text not null)");
        db.exec("create table if not exists port("
                + "gen integer not null, name text not null, version text not null, "
                + "revision text not null, categories text not null, platforms text not null, "
                + "homepage text not null, license text not null, maintainers text not null, "
                + "description text not null, long_description text not null, "
                + "variants text not null, build_deps text not null, runtime_deps text not null, "
                + "primary key(gen, name))");
        db.exec("create table if not exists dep("
                + "gen integer not null, port text not null, dep text not null, "
                + "role text not null)");
        db.exec("create table if not exists detail("
                + "gen integer not null, port text not null, variants_text text not null, "
                + "primary key(gen, port))");
        db.exec("create index if not exists dep_target on dep(gen, dep)");
        db.exec("create unique index if not exists dep_row on dep(gen, port, dep, role)");
        db.exec("insert or ignore into meta(key, value) values('schema', '" + SCHEMA + "')");
    }

    private static String join(List<String> values) {
        return String.join(String.valueOf(SEPARATOR), values);
    }

    private static List<String> items(String value) {
        if (value == null || value.isEmpty()) {
            return List.of();
        }
        return Arrays.stream(value.split(String.valueOf(SEPARATOR)))
                .filter(part -> !part.isEmpty())
                .toList();
    }

    @Override
    public void close() {
        synchronized (writeLock) {
            synchronized (readLock) {
                closeQuietly();
            }
        }
    }
}
