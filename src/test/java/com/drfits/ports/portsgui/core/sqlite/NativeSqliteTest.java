package com.drfits.ports.portsgui.core.sqlite;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NativeSqliteTest {

    @TempDir
    Path temp;

    @Test
    void roundTripKeepsUtf8AndNullValues() {
        Path file = temp.resolve("ports.sqlite");
        try (NativeSqlite db = new NativeSqlite(file)) {
            db.exec("create table port(name text primary key, summary text, size integer)");
            try (NativeSqlite.Statement insert = db.prepare(
                    "insert into port(name, summary, size) values(?1, ?2, ?3)")) {
                insert.bind(1, "qt6-qtbase").bind(2, "Инструменты Qt").bind(3, 12_345L).step();
                insert.reset().bind(1, "curl").bindNull(2).bind(3, 0L).step();
            }

            try (NativeSqlite.Statement select = db.prepare(
                    "select summary, size from port where name = ?1")) {
                select.bind(1, "qt6-qtbase");
                assertTrue(select.step());
                assertEquals("Инструменты Qt", select.text(0));
                assertEquals(12_345L, select.longAt(1));
                assertFalse(select.step());
            }

            try (NativeSqlite.Statement select = db.prepare(
                    "select summary from port where name = ?1")) {
                select.bind(1, "curl");
                assertTrue(select.step());
                assertNull(select.text(0));
                assertTrue(select.isNull(0));
            }
        }
        assertTrue(Files.exists(file), "the database file survives the connection");
    }

    @Test
    void aStatementRunsAgainAfterReset() {
        try (NativeSqlite db = new NativeSqlite(temp.resolve("again.sqlite"))) {
            db.exec("create table n(value integer)");
            try (NativeSqlite.Statement insert = db.prepare("insert into n(value) values(?1)")) {
                for (int i = 0; i < 3; i++) {
                    insert.reset().bind(1, i).step();
                }
            }
            try (NativeSqlite.Statement count = db.prepare("select count(*) from n")) {
                assertTrue(count.step());
                assertEquals(3L, count.longAt(0));
            }
        }
    }

    @Test
    void execReportsTheNativeError() {
        try (NativeSqlite db = new NativeSqlite(temp.resolve("errors.sqlite"))) {
            NativeSqlite.SqliteException failure = assertThrows(NativeSqlite.SqliteException.class,
                    () -> db.exec("select * from missing_table"));
            assertTrue(failure.getMessage().contains("missing_table"), failure.getMessage());
        }
    }

    @Test
    void theSystemLibraryIsAtLeastTheBigSurVersion() {
        assertTrue(NativeSqlite.isAvailable(), "macOS 11+ ships SQLite 3.32");
        assertTrue(NativeSqlite.versionNumber() >= NativeSqlite.MIN_VERSION);
        assertFalse(NativeSqlite.version().isBlank());
    }

    @Test
    void theBridgeDoesNotDependOnJna() throws Exception {
        Path root = Path.of(System.getProperty("user.dir"));
        String module = Files.readString(root.resolve("src/main/java/module-info.java"));
        String pom = Files.readString(root.resolve("pom.xml"));
        assertFalse(module.contains("com.sun.jna"), "module-info still requires JNA");
        assertFalse(pom.contains("jna"), "pom still declares JNA");
    }
}
