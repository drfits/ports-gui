package com.drfits.ports.portsgui.backend;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * Port for privileged command execution. Mutating MacPorts actions need root, and this is the only
 * interface allowed to ask for it.
 *
 * <p>Contract:
 *
 * <ul>
 *   <li>Every inner list is a complete argv ({@code program, arg…}); implementations never prepend
 *       or rewrite a program.</li>
 *   <li>{@link #start} returns promptly with a handle. The future completes once the chosen
 *       adapter is running; an authorization refusal or a start failure completes it
 *       exceptionally instead.</li>
 *   <li>The password never enters this process: argv, stdin and the child environment carry no
 *       secret. macOS owns the authorization dialog.</li>
 *   <li>Output streams to {@code sink} from a background thread, one line per call, each at most
 *       {@link com.drfits.ports.portsgui.core.LineRing#MAX_LINE_CHARS} characters. No unbounded
 *       buffer or collection is kept by the port.</li>
 *   <li>{@link RunningProcess#cancel()} forwards to the child process tree and terminal results
 *       report {@code cancelled}, keeping the raw exit code rather than relabeling it as a
 *       failure.</li>
 *   <li>Completion resolves only after the stream is drained and temporary artifacts (such as the
 *       osascript redirect log) have been deleted, so callers can classify the result immediately.
 *       See {@link com.drfits.ports.portsgui.core.PrivilegeOutcome}.</li>
 * </ul>
 *
 * <p>Implementations are macOS-only; a host without {@code osascript} and without passwordless
 * {@code sudo} fails honestly and never falls back to typing a password.
 */
public interface PrivilegePort {

    /**
     * Starts {@code commands} as one privileged chain. Output lines from the whole chain go to
     * {@code sink}; a null sink is treated as a no-op consumer.
     */
    CompletableFuture<RunningProcess> start(List<List<String>> commands, Consumer<String> sink);
}
