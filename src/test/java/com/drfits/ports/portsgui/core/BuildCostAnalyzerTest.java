package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BuildCostAnalyzerTest {

    @Test
    void defaultVariantsWithInstalledToolsAreFast() {
        BuildCost cost = BuildCostAnalyzer.analyze(
                new PortDependencies(List.of("cmake"), List.of()),
                List.of("cmake"),
                Set.of("universal"),
                Set.of("universal"));

        assertFalse(cost.heavy());
        assertFalse(cost.customVariants());
        assertEquals(List.of(), cost.heavyTools());
        assertEquals(0, cost.missingBuildCount());
        assertEquals(1, cost.missingTotal());
        assertEquals("Fast binary install", cost.badgeLabel());
        assertTrue(cost.explanation().startsWith("Prebuilt binary archives"));
    }

    @Test
    void changedVariantsForceASourceBuild() {
        BuildCost cost = BuildCostAnalyzer.analyze(
                new PortDependencies(List.of(), List.of()),
                List.of(),
                Set.of("gpl3"),
                Set.of("universal"));

        assertTrue(cost.heavy());
        assertTrue(cost.customVariants());
        assertEquals("Heavy source build • ~20–50 min", cost.badgeLabel());
        assertTrue(cost.explanation().contains("Custom variants bypass prebuilt binary archives."));
    }

    @Test
    void missingHeavyToolsAreNamedInSortedOrder() {
        BuildCost cost = BuildCostAnalyzer.analyze(
                new PortDependencies(List.of("llvm-19", "clang-18", "gcc12", "cmake"), List.of()),
                List.of("cmake"),
                Set.of(),
                Set.of());

        assertTrue(cost.heavy());
        assertEquals(List.of("clang-18", "gcc12", "llvm-19"), cost.heavyTools());
        assertEquals(3, cost.missingBuildCount());
        assertTrue(cost.explanation().contains("clang-18, gcc12, llvm-19"));
        assertTrue(cost.explanation().contains("30–50 minutes"));
    }

    @Test
    void moreThanFifteenMissingBuildDepsIsHeavy() {
        List<String> dependencies = IntStream.rangeClosed(1, 16)
                .mapToObj(index -> "dep" + index)
                .toList();

        BuildCost cost = BuildCostAnalyzer.analyze(
                new PortDependencies(dependencies, List.of()),
                List.of(),
                Set.of(),
                Set.of());

        assertTrue(cost.heavy());
        assertEquals(List.of(), cost.heavyTools());
        assertEquals(16, cost.missingBuildCount());
        assertEquals(16, cost.missingTotal());
        assertTrue(cost.explanation().contains("16 of 16 build dependencies"));
    }

    @Test
    void installedNamesMustMatchExactly() {
        BuildCost cost = BuildCostAnalyzer.analyze(
                new PortDependencies(List.of("cmake"), List.of()),
                List.of("cmake-devel"),
                Set.of(),
                Set.of());

        assertEquals(1, cost.missingBuildCount());
        assertEquals(List.of("cmake"), cost.heavyTools());
    }

    @Test
    void nullInputsAreTreatedAsEmpty() {
        BuildCost cost = BuildCostAnalyzer.analyze(null, null, null, null);

        assertFalse(cost.heavy());
        assertEquals(0, cost.missingTotal());
    }

    @Test
    void labelsFollowTheMessagesLocale() {
        com.drfits.ports.portsgui.core.Messages german =
                new com.drfits.ports.portsgui.core.Messages(java.util.Locale.GERMAN);
        BuildCost fast = new BuildCost(false, false, List.of(), 0, 0);
        BuildCost heavy = new BuildCost(true, true, List.of("clang-18"), 0, 0);

        assertEquals("Schnelle Binärinstallation", fast.badgeLabel(german));
        assertEquals("Schwerer Quellcode-Build • ~20–50 Min.", heavy.badgeLabel(german));
        assertTrue(heavy.explanation(german).contains("Benutzerdefinierte Varianten"));
    }
}
