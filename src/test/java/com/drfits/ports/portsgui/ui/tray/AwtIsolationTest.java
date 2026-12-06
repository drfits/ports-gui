package com.drfits.ports.portsgui.ui.tray;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Build-time boundary: AWT may only appear inside the two tray adapters, in main code and
 * in tests, and the AWT port may only be constructed by {@code TrayManager.system}. Keeps
 * the headless suite from initialising a toolkit it cannot use.
 */
class AwtIsolationTest {

    private static final Path ROOT = Path.of(System.getProperty("user.dir"));
    private static final Path MAIN = ROOT.resolve("src/main/java");
    private static final Path TEST = ROOT.resolve("src/test/java");
    private static final String TRAY = "com/drfits/ports/portsgui/ui/tray";
    private static final String DOCK = "com/drfits/ports/portsgui/ui/dock";
    private static final Set<String> ALLOWED = Set.of(
            TRAY + "/AwtTrayPort.java",
            TRAY + "/TrayIconFactory.java",
            DOCK + "/AwtDockIcon.java",
            DOCK + "/MacDockPolicy.java",
            "com/drfits/ports/portsgui/ui/AwtAboutHandler.java",
            "com/drfits/ports/portsgui/ui/AwtPreferencesHandler.java",
            "com/drfits/ports/portsgui/ui/AwtReopenHandler.java");
    private static final Set<String> TOOLKIT_ALLOWED = Set.of(
            TRAY + "/AwtTrayPort.java",
            DOCK + "/AwtDockIcon.java");
    private static final List<String> TOOLKIT_TYPES = List.of(
            "SystemTray", "Taskbar", "GraphicsEnvironment", "Toolkit", "Robot");
    private static final Path SELF = TEST.resolve(TRAY).resolve("AwtIsolationTest.java")
            .toAbsolutePath().normalize();

    @Test
    void awtAndSystemTrayAreConfinedToTheTwoTrayAdapters() throws IOException {
        List<String> offenders = new ArrayList<>();
        for (Path sourceRoot : List.of(MAIN, TEST)) {
            try (Stream<Path> files = Files.walk(sourceRoot)) {
                files.filter(path -> path.toString().endsWith(".java"))
                        .filter(path -> !path.toAbsolutePath().normalize().equals(SELF))
                        .forEach(path -> {
                            String source = code(path);
                            if (!source.contains("java.awt") && !source.contains("SystemTray")) {
                                return;
                            }
                            String relative = sourceRoot.relativize(path).toString()
                                    .replace('\\', '/');
                            boolean adapter = sourceRoot.equals(MAIN)
                                    && ALLOWED.contains(relative);
                            if (!adapter) {
                                offenders.add(ROOT.relativize(path).toString());
                            }
                        });
            }
        }

        assertTrue(offenders.isEmpty(),
                "java.awt/SystemTray leaked outside the tray adapters: " + offenders);
    }

    @Test
    void toolkitTypesStayInsideTheDockAndTrayAdapters() throws IOException {
        List<String> offenders = new ArrayList<>();
        try (Stream<Path> files = Files.walk(MAIN)) {
            files.filter(path -> path.toString().endsWith(".java")).forEach(path -> {
                String relative = MAIN.relativize(path).toString().replace('\\', '/');
                if (TOOLKIT_ALLOWED.contains(relative)) {
                    return;
                }
                String source = code(path);
                for (String type : TOOLKIT_TYPES) {
                    if (source.contains(type)) {
                        offenders.add(relative + " -> " + type);
                    }
                }
            });
        }

        assertTrue(offenders.isEmpty(),
                "AWT toolkit types leaked outside the adapters: " + offenders);
    }

    @Test
    void awtPortIsOnlyConstructedByTheManagerFactory() throws IOException {
        List<String> hits = new ArrayList<>();
        try (Stream<Path> files = Files.walk(MAIN)) {
            files.filter(path -> path.toString().endsWith(".java")).forEach(path -> {
                if (read(path).contains("new AwtTrayPort(")) {
                    hits.add(MAIN.relativize(path).toString());
                }
            });
        }

        assertEquals(List.of(TRAY + "/TrayManager.java"), hits);
        String manager = read(MAIN.resolve(TRAY).resolve("TrayManager.java"));
        int factory = manager.indexOf("static TrayManager system(");
        int construction = manager.indexOf("new AwtTrayPort(");
        assertTrue(factory >= 0, "TrayManager.system is missing");
        assertTrue(construction > factory, "AwtTrayPort must be built inside system()");
        assertEquals(construction, manager.lastIndexOf("new AwtTrayPort("),
                "AwtTrayPort must be constructed exactly once");
    }

    @Test
    void commentMentionsAreStrippedButRealUsesStay() throws IOException {
        Path prose = Files.createTempFile("awt-scan-prose", ".java");
        Path real = Files.createTempFile("awt-scan-real", ".java");
        try {
            Files.writeString(prose,
                    "// Toolkit already shutting down\n"
                            + "/* SystemTray is not used here */\n"
                            + "String note = \"Toolkit\";\n",
                    StandardCharsets.UTF_8);
            Files.writeString(real,
                    "import java.awt.Toolkit;\nclass X { Toolkit t; }\n",
                    StandardCharsets.UTF_8);

            String proseCode = code(prose);
            assertTrue(!proseCode.contains("Toolkit") && !proseCode.contains("SystemTray"),
                    "comments and literals must not reach the scan: " + proseCode);

            String realCode = code(real);
            assertTrue(realCode.contains("import java.awt.Toolkit"),
                    "real uses must survive the scan: " + realCode);
        } finally {
            Files.deleteIfExists(prose);
            Files.deleteIfExists(real);
        }
    }

    private static String read(Path path) {
        try {
            return Files.readString(path, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Could not read " + path, e);
        }
    }

    /** Source with comments and string literals removed, so prose cannot trip the scan. */
    static String code(Path path) {
        String source = read(path);
        StringBuilder out = new StringBuilder(source.length());
        int i = 0;
        while (i < source.length()) {
            char c = source.charAt(i);
            if (c == '/' && source.startsWith("//", i)) {
                while (i < source.length() && source.charAt(i) != '\n') {
                    i++;
                }
            } else if (c == '/' && source.startsWith("/*", i)) {
                int end = source.indexOf("*/", i + 2);
                i = end < 0 ? source.length() : end + 2;
                out.append(' ');
            } else if (c == '"' || c == '\'') {
                char quote = c;
                i++;
                while (i < source.length()) {
                    char d = source.charAt(i);
                    if (d == '\\') {
                        i += 2;
                    } else if (d == quote) {
                        i++;
                        break;
                    } else {
                        i++;
                    }
                }
                out.append(quote).append(quote);
            } else {
                out.append(c);
                i++;
            }
        }
        return out.toString();
    }
}
