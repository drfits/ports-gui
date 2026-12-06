package com.drfits.ports.portsgui.ui.ports;

import java.util.Set;

/** Installed/missing classification for an inspector dependency chip; pure and toolkit-free. */
final class DependencyChipState {

    enum State {
        INSTALLED,
        MISSING
    }

    private DependencyChipState() {
    }

    static State of(String name, Set<String> installedNames) {
        return name != null && installedNames != null && installedNames.contains(name)
                ? State.INSTALLED
                : State.MISSING;
    }
}
