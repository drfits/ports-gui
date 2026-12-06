package com.drfits.ports.portsgui.core.sqlite;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

/**
 * Minimal SQLite binding over the system {@code libsqlite3} with the FFM API. No driver, no
 * bundled natives: macOS ships SQLite, and the JDK ships {@code java.lang.foreign}.
 *
 * <p>A connection is single-threaded by contract. Keep the writer on one platform thread and open
 * a separate connection for reads; the binding itself adds no locks.
 *
 * <p>The API surface sticks to SQLite 3.32 (macOS 11 Big Sur), so every symbol here also exists
 * on the oldest supported system.
 */
public final class NativeSqlite implements AutoCloseable {

    /** {@code SQLITE_OK}. */
    public static final int OK = 0;
    /** {@code SQLITE_ROW}. */
    public static final int ROW = 100;
    /** {@code SQLITE_DONE}. */
    public static final int DONE = 101;

    /** Oldest SQLite the binding promises; macOS 11 ships 3.32.3. */
    public static final int MIN_VERSION = 3_032_000;

    private static final int OPEN_READWRITE = 0x2;
    private static final int OPEN_CREATE = 0x4;
    private static final int OPEN_FULLMUTEX = 0x10000;

    private static final Linker LINKER = Linker.nativeLinker();

    private final MemorySegment db;

    /**
     * Opens or creates the database file. Fails with a clear message when the platform has no
     * usable SQLite, so callers can fall back to the CLI path.
     */
    public NativeSqlite(Path file) {
        this(file.toString());
    }

    public NativeSqlite(String path) {
        if (!isAvailable()) {
            throw new SqliteException("SQLite " + MIN_VERSION + "+ is not available on this system");
        }
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment pathPtr = arena.allocateFrom(path);
            MemorySegment out = arena.allocate(ValueLayout.ADDRESS);
            int rc = (int) Api.OPEN.invokeExact(
                    pathPtr, out, OPEN_READWRITE | OPEN_CREATE | OPEN_FULLMUTEX, MemorySegment.NULL);
            MemorySegment handle = out.get(ValueLayout.ADDRESS, 0);
            if (rc != OK) {
                String message = handle.equals(MemorySegment.NULL) ? "code " + rc : errorText(handle);
                if (!handle.equals(MemorySegment.NULL)) {
                    closeQuietly(handle);
                }
                throw new SqliteException("cannot open " + path + ": " + message);
            }
            this.db = handle;
        } catch (SqliteException failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new SqliteException("cannot open " + path, failure);
        }
    }

    /** True when the system library loads and is at least SQLite 3.32. */
    public static boolean isAvailable() {
        try {
            return Api.VERSION >= MIN_VERSION;
        } catch (Throwable unavailable) {
            return false;
        }
    }

    /** Runtime version as an integer, or {@code 0} when the library is missing. */
    public static int versionNumber() {
        try {
            return Api.VERSION;
        } catch (Throwable unavailable) {
            return 0;
        }
    }

    /** Runtime version as text, or {@code "unavailable"} when the library is missing. */
    public static String version() {
        try {
            MemorySegment text = (MemorySegment) Api.VERSION_TEXT.invokeExact();
            return text.equals(MemorySegment.NULL) ? "unavailable" : text.reinterpret(64).getString(0);
        } catch (Throwable unavailable) {
            return "unavailable";
        }
    }

    /** Runs one or more statements without parameters. */
    public void exec(String sql) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment text = arena.allocateFrom(sql);
            int rc = (int) Api.EXEC.invokeExact(
                    db, text, MemorySegment.NULL, MemorySegment.NULL, MemorySegment.NULL);
            if (rc != OK) {
                throw failure("exec", rc);
            }
        } catch (SqliteException failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new SqliteException("exec failed", failure);
        }
    }

    /** Waits for a held lock instead of failing immediately. */
    public void busyTimeout(int millis) {
        try {
            int rc = (int) Api.BUSY_TIMEOUT.invokeExact(db, millis);
            if (rc != OK) {
                throw failure("busy_timeout", rc);
            }
        } catch (SqliteException failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new SqliteException("busy_timeout failed", failure);
        }
    }

    public Statement prepare(String sql) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment text = arena.allocateFrom(sql);
            MemorySegment out = arena.allocate(ValueLayout.ADDRESS);
            int rc = (int) Api.PREPARE.invokeExact(db, text, (int) text.byteSize(), out, MemorySegment.NULL);
            if (rc != OK) {
                throw failure("prepare", rc);
            }
            MemorySegment statement = out.get(ValueLayout.ADDRESS, 0);
            if (statement.equals(MemorySegment.NULL)) {
                throw new SqliteException("prepare returned no statement for: " + sql);
            }
            return new Statement(statement);
        } catch (SqliteException failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new SqliteException("prepare failed for: " + sql, failure);
        }
    }

    public long lastInsertRowId() {
        try {
            return (long) Api.LAST_INSERT_ROWID.invokeExact(db);
        } catch (Throwable failure) {
            throw new SqliteException("last_insert_rowid failed", failure);
        }
    }

    @Override
    public void close() {
        closeQuietly(db);
    }

    private static void closeQuietly(MemorySegment handle) {
        try {
            int unused = (int) Api.CLOSE.invokeExact(handle);
        } catch (Throwable ignored) {
            // Closing is best effort: the process is about to drop the handle anyway.
        }
    }

    private SqliteException failure(String operation, int rc) {
        return new SqliteException(operation + " failed: " + errorText(db) + " (code " + rc + ")");
    }

    private static String errorText(MemorySegment handle) {
        try {
            MemorySegment text = (MemorySegment) Api.ERRMSG.invokeExact(handle);
            return text.equals(MemorySegment.NULL) ? "unknown error" : text.reinterpret(1024).getString(0);
        } catch (Throwable failure) {
            return "unknown error";
        }
    }

    /** One prepared statement; bind, step, read, reset, close. */
    public final class Statement implements AutoCloseable {

        private final MemorySegment handle;
        private boolean closed;

        private Statement(MemorySegment handle) {
            this.handle = handle;
        }

        public Statement bind(int index, String value) {
            if (value == null) {
                return bindNull(index);
            }
            try (Arena arena = Arena.ofConfined()) {
                MemorySegment text = arena.allocateFrom(value, StandardCharsets.UTF_8);
                // -1 length plus SQLITE_TRANSIENT (-1 pointer): SQLite copies the bytes before the
                // arena closes, so no native memory outlives this call.
                int rc = (int) Api.BIND_TEXT.invokeExact(
                        handle, index, text, -1, MemorySegment.ofAddress(-1));
                if (rc != OK) {
                    throw failure("bind_text", rc);
                }
                return this;
            } catch (SqliteException failure) {
                throw failure;
            } catch (Throwable failure) {
                throw new SqliteException("bind_text failed", failure);
            }
        }

        public Statement bind(int index, long value) {
            try {
                int rc = (int) Api.BIND_INT64.invokeExact(handle, index, value);
                if (rc != OK) {
                    throw failure("bind_int64", rc);
                }
                return this;
            } catch (SqliteException failure) {
                throw failure;
            } catch (Throwable failure) {
                throw new SqliteException("bind_int64 failed", failure);
            }
        }

        public Statement bindNull(int index) {
            try {
                int rc = (int) Api.BIND_NULL.invokeExact(handle, index);
                if (rc != OK) {
                    throw failure("bind_null", rc);
                }
                return this;
            } catch (SqliteException failure) {
                throw failure;
            } catch (Throwable failure) {
                throw new SqliteException("bind_null failed", failure);
            }
        }

        /** Advances one row; {@code false} means the statement is done. */
        public boolean step() {
            try {
                int rc = (int) Api.STEP.invokeExact(handle);
                if (rc == ROW) {
                    return true;
                }
                if (rc == DONE) {
                    return false;
                }
                throw failure("step", rc);
            } catch (SqliteException failure) {
                throw failure;
            } catch (Throwable failure) {
                throw new SqliteException("step failed", failure);
            }
        }

        /** Copies the column text immediately; {@code column_text} dies on the next step. */
        public String text(int column) {
            try {
                MemorySegment data = (MemorySegment) Api.COLUMN_TEXT.invokeExact(handle, column);
                if (data.equals(MemorySegment.NULL)) {
                    return null;
                }
                int bytes = (int) Api.COLUMN_BYTES.invokeExact(handle, column);
                if (bytes == 0) {
                    return "";
                }
                return new String(data.reinterpret(bytes).toArray(ValueLayout.JAVA_BYTE), StandardCharsets.UTF_8);
            } catch (Throwable failure) {
                throw new SqliteException("column_text failed", failure);
            }
        }

        public long longAt(int column) {
            try {
                return (long) Api.COLUMN_INT64.invokeExact(handle, column);
            } catch (Throwable failure) {
                throw new SqliteException("column_int64 failed", failure);
            }
        }

        public boolean isNull(int column) {
            try {
                return (int) Api.COLUMN_TYPE.invokeExact(handle, column) == 5;
            } catch (Throwable failure) {
                throw new SqliteException("column_type failed", failure);
            }
        }

        /** Clears the bindings so the same statement can run again. */
        public Statement reset() {
            try {
                int rc = (int) Api.RESET.invokeExact(handle);
                if (rc != OK) {
                    throw failure("reset", rc);
                }
                return this;
            } catch (SqliteException failure) {
                throw failure;
            } catch (Throwable failure) {
                throw new SqliteException("reset failed", failure);
            }
        }

        @Override
        public void close() {
            if (closed) {
                return;
            }
            closed = true;
            try {
                int unused = (int) Api.FINALIZE.invokeExact(handle);
            } catch (Throwable ignored) {
                // Finalizing twice is harmless; a failed finalize cannot be repaired here.
            }
        }
    }

    /** Runtime failure from the native layer; callers either fall back or surface it. */
    public static final class SqliteException extends RuntimeException {

        public SqliteException(String message) {
            super(message);
        }

        public SqliteException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /**
     * Lazily bound downcall handles. A missing library or symbol surfaces as an exception from the
     * holder initialiser, which {@link #isAvailable()} turns into a simple {@code false}.
     */
    private static final class Api {

        private static final int VERSION;
        private static final MethodHandle VERSION_TEXT;
        private static final MethodHandle OPEN;
        private static final MethodHandle CLOSE;
        private static final MethodHandle EXEC;
        private static final MethodHandle BUSY_TIMEOUT;
        private static final MethodHandle PREPARE;
        private static final MethodHandle BIND_TEXT;
        private static final MethodHandle BIND_INT64;
        private static final MethodHandle BIND_NULL;
        private static final MethodHandle STEP;
        private static final MethodHandle RESET;
        private static final MethodHandle FINALIZE;
        private static final MethodHandle COLUMN_TEXT;
        private static final MethodHandle COLUMN_BYTES;
        private static final MethodHandle COLUMN_INT64;
        private static final MethodHandle COLUMN_TYPE;
        private static final MethodHandle ERRMSG;
        private static final MethodHandle LAST_INSERT_ROWID;

        static {
            SymbolLookup library = SymbolLookup.libraryLookup(
                    System.mapLibraryName("sqlite3"), Arena.global());
            VERSION_TEXT = method(library, "sqlite3_libversion", FunctionDescriptor.of(ValueLayout.ADDRESS));
            VERSION = versionNumber(method(library, "sqlite3_libversion_number",
                    FunctionDescriptor.of(ValueLayout.JAVA_INT)));
            OPEN = method(library, "sqlite3_open_v2", FunctionDescriptor.of(
                    ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS,
                    ValueLayout.JAVA_INT, ValueLayout.ADDRESS));
            CLOSE = method(library, "sqlite3_close_v2", FunctionDescriptor.of(
                    ValueLayout.JAVA_INT, ValueLayout.ADDRESS));
            EXEC = method(library, "sqlite3_exec", FunctionDescriptor.of(
                    ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS,
                    ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS));
            BUSY_TIMEOUT = method(library, "sqlite3_busy_timeout", FunctionDescriptor.of(
                    ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.JAVA_INT));
            PREPARE = method(library, "sqlite3_prepare_v2", FunctionDescriptor.of(
                    ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS,
                    ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS));
            BIND_TEXT = method(library, "sqlite3_bind_text", FunctionDescriptor.of(
                    ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.JAVA_INT,
                    ValueLayout.ADDRESS, ValueLayout.JAVA_INT, ValueLayout.ADDRESS));
            BIND_INT64 = method(library, "sqlite3_bind_int64", FunctionDescriptor.of(
                    ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.JAVA_INT,
                    ValueLayout.JAVA_LONG));
            BIND_NULL = method(library, "sqlite3_bind_null", FunctionDescriptor.of(
                    ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.JAVA_INT));
            STEP = method(library, "sqlite3_step", FunctionDescriptor.of(
                    ValueLayout.JAVA_INT, ValueLayout.ADDRESS));
            RESET = method(library, "sqlite3_reset", FunctionDescriptor.of(
                    ValueLayout.JAVA_INT, ValueLayout.ADDRESS));
            FINALIZE = method(library, "sqlite3_finalize", FunctionDescriptor.of(
                    ValueLayout.JAVA_INT, ValueLayout.ADDRESS));
            COLUMN_TEXT = method(library, "sqlite3_column_text", FunctionDescriptor.of(
                    ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.JAVA_INT));
            COLUMN_BYTES = method(library, "sqlite3_column_bytes", FunctionDescriptor.of(
                    ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.JAVA_INT));
            COLUMN_INT64 = method(library, "sqlite3_column_int64", FunctionDescriptor.of(
                    ValueLayout.JAVA_LONG, ValueLayout.ADDRESS, ValueLayout.JAVA_INT));
            COLUMN_TYPE = method(library, "sqlite3_column_type", FunctionDescriptor.of(
                    ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.JAVA_INT));
            ERRMSG = method(library, "sqlite3_errmsg", FunctionDescriptor.of(
                    ValueLayout.ADDRESS, ValueLayout.ADDRESS));
            LAST_INSERT_ROWID = method(library, "sqlite3_last_insert_rowid", FunctionDescriptor.of(
                    ValueLayout.JAVA_LONG, ValueLayout.ADDRESS));
        }

        private Api() {
        }

        private static MethodHandle method(SymbolLookup library, String name, FunctionDescriptor descriptor) {
            MemorySegment symbol = library.find(name)
                    .orElseThrow(() -> new IllegalStateException("SQLite symbol not found: " + name));
            return LINKER.downcallHandle(symbol, descriptor);
        }

        private static int versionNumber(MethodHandle handle) {
            try {
                return (int) handle.invokeExact();
            } catch (Throwable failure) {
                throw new IllegalStateException("sqlite3_libversion_number failed", failure);
            }
        }
    }
}
