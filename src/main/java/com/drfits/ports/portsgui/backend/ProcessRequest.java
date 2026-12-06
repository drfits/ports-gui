package com.drfits.ports.portsgui.backend;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** One process invocation. Streaming mode uses {@code lineConsumer}; capture mode uses limits. */
public record ProcessRequest(
        String executable,
        List<String> args,
        Map<String, String> environment,
        Duration timeout,
        boolean mergeStderr,
        Consumer<String> lineConsumer,
        int stdoutLimit,
        int stderrLimit) {

    public ProcessRequest {
        args = args == null ? List.of() : List.copyOf(args);
        environment = environment == null ? Map.of() : Map.copyOf(environment);
    }

    public static ProcessRequest streaming(String executable, List<String> args,
                                           Duration timeout, Consumer<String> lineConsumer) {
        return new ProcessRequest(executable, args, Map.of(), timeout, true, lineConsumer,
                0, 0);
    }

    public static ProcessRequest capture(String executable, List<String> args,
                                         Duration timeout, int stdoutLimit, int stderrLimit) {
        return new ProcessRequest(executable, args, Map.of(), timeout, false, null,
                stdoutLimit, stderrLimit);
    }

    public List<String> command() {
        List<String> command = new java.util.ArrayList<>(args.size() + 1);
        command.add(executable);
        command.addAll(args);
        return List.copyOf(command);
    }

    /** Returns a copy with {@code extra} variables added to the child environment. */
    public ProcessRequest withEnvironment(Map<String, String> extra) {
        if (extra == null || extra.isEmpty()) {
            return this;
        }
        Map<String, String> merged = new java.util.HashMap<>(environment);
        merged.putAll(extra);
        return new ProcessRequest(executable, args, merged, timeout, mergeStderr,
                lineConsumer, stdoutLimit, stderrLimit);
    }
}
