package com.drfits.ports.portsgui.ui.operation;

import com.drfits.ports.portsgui.core.MacPortsStatus;

import java.util.List;

/**
 * Pure rendering of the exact argv for the sheet's command card: one executable prefix per
 * command, inner argv joined with single spaces, chains joined with {@code &&}. No JavaFX types.
 */
public final class OperationCommandText {

    private static final String FALLBACK_EXECUTABLE = "port";
    private static final String CHAIN = " && ";

    private OperationCommandText() {
    }

    /** Probed executable path, or the bare {@code port} when MacPorts is unavailable. */
    public static String executable(MacPortsStatus status) {
        if (status instanceof MacPortsStatus.Available available
                && available.executable() != null) {
            String path = available.executable().toString();
            if (!path.isBlank()) {
                return path;
            }
        }
        return FALLBACK_EXECUTABLE;
    }

    /**
     * One line for every command in {@code commands}. Null or empty input renders {@code ""};
     * blank tokens and empty command rows are skipped, never rendered as double spaces.
     */
    public static String format(String executable, List<List<String>> commands) {
        String prefix = executable == null || executable.isBlank()
                ? FALLBACK_EXECUTABLE
                : executable.strip();
        if (commands == null || commands.isEmpty()) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        for (List<String> command : commands) {
            if (command == null || command.isEmpty()) {
                continue;
            }
            StringBuilder argv = new StringBuilder();
            for (String token : command) {
                if (token == null || token.isBlank()) {
                    continue;
                }
                if (!argv.isEmpty()) {
                    argv.append(' ');
                }
                argv.append(token.strip());
            }
            if (argv.isEmpty()) {
                continue;
            }
            if (!out.isEmpty()) {
                out.append(CHAIN);
            }
            out.append(prefix).append(' ').append(argv);
        }
        return out.toString();
    }
}
