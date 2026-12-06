package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SelectGroupParserTest {

    @Test
    void headerlessQuietOutputIsParsed() {
        List<SelectGroup> groups = SelectGroupParser.parse(List.of(
                "python    python314  python314 none",
                "clang     none       mp-clang-23 none"));

        assertEquals(2, groups.size());
        assertEquals(new SelectGroup("python", "python314", List.of("python314", "none")),
                groups.get(0));
        assertEquals(new SelectGroup("clang", "none", List.of("mp-clang-23", "none")),
                groups.get(1));
    }

    @Test
    void headerRowIsSkipped() {
        List<SelectGroup> groups = SelectGroupParser.parse(List.of(
                "Name      Selected   Options",
                "python    python314  python314 none"));

        assertEquals(List.of(new SelectGroup("python", "python314",
                List.of("python314", "none"))), groups);
    }

    @Test
    void noneSelectionStaysNoneAndOptionsAreKept() {
        List<SelectGroup> groups = SelectGroupParser.parse(List.of(
                "llvm      none       mp-llvm-10 mp-llvm-23 none"));

        assertEquals("none", groups.get(0).selected());
        assertEquals(List.of("mp-llvm-10", "mp-llvm-23", "none"), groups.get(0).options());
    }

    @Test
    void duplicateOptionsAreCollapsed() {
        List<SelectGroup> groups = SelectGroupParser.parse(List.of(
                "python    python314  python314 python314 none"));

        assertEquals(List.of("python314", "none"), groups.get(0).options());
    }

    @Test
    void selectionMissingFromOptionsIsAdded() {
        List<SelectGroup> groups = SelectGroupParser.parse(List.of(
                "python    python314  python313 none"));

        assertEquals(List.of("python313", "none", "python314"), groups.get(0).options());
        assertTrue(groups.get(0).options().contains(groups.get(0).selected()));
    }

    @Test
    void noneOptionIsAddedWhenTheSummaryOmitsIt() {
        List<SelectGroup> groups = SelectGroupParser.parse(List.of(
                "python    python314  python314"));

        assertEquals(List.of("python314", "none"), groups.get(0).options());
    }

    @Test
    void malformedAndShortLinesAreSkipped() {
        List<SelectGroup> groups = SelectGroupParser.parse(List.of(
                "python",
                "",
                "   ",
                "python python314 python314 none"));

        assertEquals(1, groups.size());
        assertEquals("python", groups.get(0).name());
    }

    @Test
    void nullAndBlankInputYieldNoGroups() {
        assertTrue(SelectGroupParser.parse(null).isEmpty());
        assertTrue(SelectGroupParser.parse(List.of()).isEmpty());
        assertTrue(SelectGroupParser.parse(List.of("", "   ")).isEmpty());
    }

    @Test
    void groupCountIsCappedAtTwoHundred() {
        List<String> lines = new ArrayList<>();
        for (int i = 0; i < 201; i++) {
            lines.add("group" + i + " none opt" + i + " none");
        }

        assertEquals(SelectGroupParser.MAX_GROUPS, SelectGroupParser.parse(lines).size());
    }

    @Test
    void optionCountIsCappedAtOneHundred() {
        StringBuilder line = new StringBuilder("python none");
        for (int i = 0; i < 150; i++) {
            line.append(" opt").append(i);
        }

        SelectGroup group = SelectGroupParser.parse(List.of(line.toString())).get(0);

        assertEquals(SelectGroup.MAX_OPTIONS, group.options().size());
    }

    @Test
    void onePortCanBelongToSeveralGroups() {
        List<SelectGroup> groups = SelectGroupParser.parse(List.of(
                "python    python314  python314 none",
                "python3   none       python314 none",
                "clang     none       mp-clang-23 none"));

        List<SelectGroup> matching = SelectGroup.matching(groups, "python314");

        assertEquals(List.of("python", "python3"),
                matching.stream().map(SelectGroup::name).toList());
        assertFalse(SelectGroup.matching(groups, "zlib").iterator().hasNext());
    }

    @Test
    void matchingIsCappedAtThreeGroups() {
        List<SelectGroup> groups = List.of(
                new SelectGroup("a", "none", List.of("python314", "none")),
                new SelectGroup("b", "none", List.of("python314", "none")),
                new SelectGroup("c", "none", List.of("python314", "none")),
                new SelectGroup("d", "none", List.of("python314", "none")));

        assertEquals(SelectGroup.MAX_GROUPS_PER_PORT,
                SelectGroup.matching(groups, "python314").size());
    }

    @Test
    void blankGroupNameIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new SelectGroup(" ", "none", List.of()));
        assertThrows(IllegalArgumentException.class, () -> new SelectGroup(null, "none", null));
    }
}
