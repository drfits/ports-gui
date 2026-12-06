package com.drfits.ports.portsgui.core;

import java.util.ArrayList;
import java.util.List;

/**
 * One {@code port select} group: the group name, the option currently selected as system default
 * ({@code none} when the group is unmanaged) and the options the group offers.
 *
 * <p>A group option is a port name; a port belongs to a group when its name is one of the
 * options. Membership is an exact, case-sensitive match, never a prefix guess.
 */
public record SelectGroup(String name, String selected, List<String> options) {

    /** Hard cap so a pathological summary cannot grow the inspector without a bound. */
    public static final int MAX_OPTIONS = 100;

    /** One port can be an option of several groups; the inspector shows at most this many rows. */
    public static final int MAX_GROUPS_PER_PORT = 3;

    public static final String NONE = "none";

    public SelectGroup {
        name = name == null ? "" : name.strip();
        if (name.isEmpty()) {
            throw new IllegalArgumentException("group name must not be blank");
        }
        selected = selected == null || selected.isBlank() ? NONE : selected.strip();
        options = boundedOptions(options);
    }

    /** True when {@code portName} is one of this group's options; exact match only. */
    public boolean provides(String portName) {
        if (portName == null) {
            return false;
        }
        return options.contains(portName.strip());
    }

    /** Groups that provide the port, in summary order, capped at {@link #MAX_GROUPS_PER_PORT}. */
    public static List<SelectGroup> matching(List<SelectGroup> groups, String portName) {
        if (groups == null || groups.isEmpty() || portName == null) {
            return List.of();
        }
        List<SelectGroup> matches = new ArrayList<>(MAX_GROUPS_PER_PORT);
        for (SelectGroup group : groups) {
            if (matches.size() >= MAX_GROUPS_PER_PORT) {
                break;
            }
            if (group != null && group.provides(portName)) {
                matches.add(group);
            }
        }
        return List.copyOf(matches);
    }

    private static List<String> boundedOptions(List<String> options) {
        if (options == null || options.isEmpty()) {
            return List.of();
        }
        List<String> copy = new ArrayList<>(Math.min(options.size(), MAX_OPTIONS));
        for (String option : options) {
            if (copy.size() >= MAX_OPTIONS) {
                break;
            }
            if (option == null || option.isBlank()) {
                continue;
            }
            String value = option.strip();
            if (!copy.contains(value)) {
                copy.add(value);
            }
        }
        return List.copyOf(copy);
    }
}
