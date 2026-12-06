package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PortMonogramTest {

    @Test
    void documentedMonograms() {
        assertEquals("G", PortMonogram.monogram("git"));
        assertEquals("PY", PortMonogram.monogram("python312"));
        assertEquals("XL", PortMonogram.monogram("xorg-libXdmcp"));
    }

    @Test
    void separatorsSplitSegments() {
        assertEquals("XL", PortMonogram.monogram("xorg_libXdmcp"));
        assertEquals("AB", PortMonogram.monogram("a.b"));
        assertEquals("AB", PortMonogram.monogram("a+b"));
        assertEquals("AB", PortMonogram.monogram("a--b"));
        assertEquals("A", PortMonogram.monogram("a-"));
    }

    @Test
    void fallsBackSafely() {
        assertEquals("?", PortMonogram.monogram(null));
        assertEquals("?", PortMonogram.monogram(""));
        assertEquals("?", PortMonogram.monogram("   "));
        assertEquals("?", PortMonogram.monogram("---"));
        assertEquals("12", PortMonogram.monogram("1234"));
        assertEquals("ZI", PortMonogram.monogram("7zip"));
    }

    @Test
    void foldsCaseAndStaysBounded() {
        assertEquals("G", PortMonogram.monogram("GIT"));
        assertEquals("PY", PortMonogram.monogram("Python312"));
        assertEquals("XL", PortMonogram.monogram("XORG-LIBXDMCP"));
        String longName = "py3" + "-long-name".repeat(200);
        assertEquals(2, PortMonogram.monogram(longName).length());
        assertEquals(1, PortMonogram.monogram("z").length());
    }

    @Test
    void tintIsBoundedRepeatableAndCaseInsensitive() {
        String[] names = {"git", "python312", "xorg-libXdmcp", "", "7zip"};
        for (String name : names) {
            int index = PortMonogram.tintIndex(name);
            assertTrue(index >= 0 && index < PortMonogram.paletteSize(), name);
            assertEquals(index, PortMonogram.tintIndex(name), name);
        }
        assertEquals(PortMonogram.tintIndex("Git"), PortMonogram.tintIndex("git"));
        assertEquals(PortMonogram.tintIndex("GIT"), PortMonogram.tintIndex("git"));
        assertEquals(0, PortMonogram.tintIndex(null));
        assertEquals(0, PortMonogram.tintIndex("  "));
    }

    @Test
    void tintUsesWholePaletteAndStableValues() {
        Set<Integer> seen = new HashSet<>();
        for (int i = 0; i < 500; i++) {
            seen.add(PortMonogram.tintIndex("port" + i));
        }
        assertEquals(PortMonogram.paletteSize(), seen.size());
        // Pin one value: guards against a silent hash-algorithm change across JVMs/sessions.
        assertEquals(3, PortMonogram.tintIndex("git"));
        assertEquals(8, PortMonogram.PALETTE_SIZE);
    }

    @Test
    void helperIsStateless() throws Exception {
        for (Field field : PortMonogram.class.getDeclaredFields()) {
            assertTrue(Modifier.isFinal(field.getModifiers()), field.getName());
            assertTrue(Modifier.isStatic(field.getModifiers()) || field.getType().isPrimitive(),
                    field.getName());
        }
        for (Field field : PortMonogram.class.getDeclaredFields()) {
            if (Modifier.isStatic(field.getModifiers())) {
                field.setAccessible(true);
                Object value = field.get(null);
                assertFalse(value instanceof java.util.Map || value instanceof java.util.List,
                        field.getName());
            }
        }
    }
}
