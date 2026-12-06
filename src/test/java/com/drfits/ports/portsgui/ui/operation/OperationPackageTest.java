package com.drfits.ports.portsgui.ui.operation;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * AC-2: the operation package owns no window. Every class in {@code ui.operation} is loaded and
 * inspected for {@code Stage}/{@code Window} fields, returns and parameters; the sources are also
 * scanned so a {@code javafx.stage} import cannot slip back in.
 */
class OperationPackageTest {

    private static final Path SOURCES =
            Path.of("src/main/java/com/drfits/ports/portsgui/ui/operation");
    private static final String PACKAGE = "com.drfits.ports.portsgui.ui.operation.";

    @Test
    void packageCreatesNoStageOrWindow() throws Exception {
        List<Path> files = sourceFiles();
        assertFalse(files.isEmpty(), "operation sources must exist");
        for (Path file : files) {
            String name = file.getFileName().toString().replace(".java", "");
            Class<?> type = Class.forName(PACKAGE + name, false,
                    OperationPackageTest.class.getClassLoader());
            assertFalse(windowType(type), name + " must not be a Window");
            for (Class<?> candidate : referencedTypes(type)) {
                assertFalse(windowType(candidate), name + " references window type " + candidate);
            }
        }
    }

    @Test
    void sourcesNeverImportJavafxStage() throws IOException {
        for (Path file : sourceFiles()) {
            String source = Files.readString(file, StandardCharsets.UTF_8);
            assertFalse(source.contains("javafx.stage"),
                    file.getFileName() + " must not reference javafx.stage");
        }
    }

    private static List<Class<?>> referencedTypes(Class<?> type) {
        List<Class<?>> found = new ArrayList<>();
        for (Field field : type.getDeclaredFields()) {
            found.add(field.getType());
        }
        for (Method method : type.getDeclaredMethods()) {
            found.add(method.getReturnType());
            for (Class<?> parameter : method.getParameterTypes()) {
                found.add(parameter);
            }
        }
        return found;
    }

    private static boolean windowType(Class<?> candidate) {
        return candidate != null && javafx.stage.Window.class.isAssignableFrom(candidate);
    }

    private static List<Path> sourceFiles() throws IOException {
        assertTrue(Files.isDirectory(SOURCES), "missing source directory " + SOURCES);
        try (Stream<Path> files = Files.list(SOURCES)) {
            return files.filter(path -> path.toString().endsWith(".java")).sorted().toList();
        }
    }
}
