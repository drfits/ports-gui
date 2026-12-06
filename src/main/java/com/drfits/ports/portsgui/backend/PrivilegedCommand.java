package com.drfits.ports.portsgui.backend;

import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Builds the argv for privileged MacPorts commands. Two adapters exist:
 *
 * <ul>
 *   <li>passwordless {@code sudo -n /bin/sh -c <script>} – live output, no dialog;</li>
 *   <li>{@code osascript … with administrator privileges} – native macOS authorization prompt,
 *       the password never enters this process.</li>
 * </ul>
 *
 * Every token is shell-quoted here so no caller assembles command strings by hand.
 */
public final class PrivilegedCommand {

    /** Exit-status line appended to the redirect log by {@link #redirectedScript}. */
    static final String RC_MARKER = "__PORTSGUI_RC__";

    private static final String OSASCRIPT = "/usr/bin/osascript";
    private static final Pattern SAFE_TOKEN = Pattern.compile("[A-Za-z0-9_./:@%+=,-]+");

    private PrivilegedCommand() {
    }

    /** Joins several argv lists into one shell script with {@code &&}. */
    public static String script(List<List<String>> commands) {
        if (commands == null || commands.isEmpty()) {
            throw new IllegalArgumentException("at least one command is required");
        }
        StringBuilder script = new StringBuilder();
        for (List<String> command : commands) {
            if (script.length() > 0) {
                script.append(" && ");
            }
            script.append(line(command));
        }
        return script.toString();
    }

    /**
     * Shell script that runs the chain with output redirected to {@code logPath}, then
     * records the real exit code in the log (osascript only reports 1 for any child failure).
     */
    public static String redirectedScript(List<List<String>> commands, Path logPath) {
        if (logPath == null) {
            throw new IllegalArgumentException("log path is required");
        }
        String log = quoted(logPath.toString());
        return "export LC_ALL=C LANG=C; ( " + script(commands) + " ) > " + log + " 2>&1; rc=$?; "
                + "echo \"" + RC_MARKER + "=$rc\" >> " + log + "; exit $rc";
    }

    /** One argv list as a single shell-quoted line. */
    public static String line(List<String> argv) {
        if (argv == null || argv.isEmpty()) {
            throw new IllegalArgumentException("command must not be empty");
        }
        StringBuilder line = new StringBuilder();
        for (String token : argv) {
            if (token == null || token.isBlank()) {
                throw new IllegalArgumentException("command token must not be blank");
            }
            if (line.length() > 0) {
                line.append(' ');
            }
            line.append(quote(token));
        }
        return line.toString();
    }

    /** Args for {@code /usr/bin/sudo -n /bin/sh -c <script>}. */
    public static List<String> sudoArgs(List<List<String>> commands) {
        return List.of("-n", "/bin/sh", "-c", script(commands));
    }

    /** Args for {@code osascript}. */
    public static List<String> osascriptArgs(List<List<String>> commands) {
        return osascriptArgsForScript(script(commands));
    }

    static List<String> osascriptArgsForScript(String script) {
        return List.of("-e", "do shell script \"" + escapeAppleScript(script)
                + "\" with administrator privileges");
    }

    public static String executable() {
        return OSASCRIPT;
    }

    static String quote(String token) {
        if (SAFE_TOKEN.matcher(token).matches()) {
            return token;
        }
        return quoted(token);
    }

    /** Always single-quotes {@code token}; used where the shell needs an explicit boundary. */
    static String quoted(String token) {
        return "'" + token.replace("'", "'\\''") + "'";
    }

    static String escapeAppleScript(String script) {
        return script.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
