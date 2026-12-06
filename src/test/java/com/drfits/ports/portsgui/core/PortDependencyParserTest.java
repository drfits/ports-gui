package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PortDependencyParserTest {

    @Test
    void groupsLabelsIntoBuildAndRuntime() {
        PortDependencies deps = PortDependencyParser.parse(List.of(
                "Extract Dependencies: xz",
                "Build Dependencies:   cctools, gmake, pkgconfig, texinfo, nasm",
                "Library Dependencies: bzip2, cairo",
                "Runtime Dependencies: foo, bar"));

        assertEquals(List.of("cctools", "gmake", "pkgconfig", "texinfo", "nasm", "xz"),
                deps.build());
        assertEquals(List.of("bzip2", "cairo", "foo", "bar"), deps.runtime());
    }

    @Test
    void isCaseInsensitiveAndSkipsNoise() {
        PortDependencies deps = PortDependencyParser.parse(List.of(
                "Warning: port tree is old",
                "build dependencies: cmake",
                "unknown line",
                "LIBRARY DEPENDENCIES: libpng",
                ""));

        assertEquals(List.of("cmake"), deps.build());
        assertEquals(List.of("libpng"), deps.runtime());
    }

    @Test
    void deduplicatesWhilePreservingOrder() {
        PortDependencies deps = PortDependencyParser.parse(List.of(
                "Build Dependencies: cmake, cmake, pkgconfig",
                "Extract Dependencies: xz",
                "Library Dependencies: libpng, libpng"));

        assertEquals(List.of("cmake", "pkgconfig", "xz"), deps.build());
        assertEquals(List.of("libpng"), deps.runtime());
        assertEquals(List.of("cmake", "pkgconfig", "xz", "libpng"), deps.all());
    }

    @Test
    void missingInputYieldsEmptyDependencies() {
        PortDependencies deps = PortDependencyParser.parse(List.of());

        assertEquals(List.of(), deps.build());
        assertEquals(List.of(), deps.runtime());
        assertEquals(new PortDependencies(List.of(), List.of()),
                PortDependencyParser.parse(null));
    }
}
