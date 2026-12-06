package com.drfits.ports.portsgui.ui.operation;

import com.drfits.ports.portsgui.core.MessageRef;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * One operation request handed to the shared sheet: the current action reference, its exact
 * target, the probed executable, the command chains, the streaming observer, the exit hook, the
 * dismissal hook and the optional privileged cancel hook. Immutable; the command chains are
 * copied so a caller cannot mutate a running operation.
 */
public record OperationRun(MessageRef action, MessageRef target, String executable,
                           List<List<String>> commands, Consumer<String> observer,
                           IntConsumer onExit, Runnable onDismissed, Runnable cancel) {

    public OperationRun {
        action = action == null ? MessageRef.empty() : action;
        target = target == null ? MessageRef.empty() : target;
        executable = executable == null ? "" : executable;
        commands = commands == null
                ? List.of()
                : commands.stream().filter(Objects::nonNull).map(List::copyOf).toList();
        observer = observer == null ? line -> { } : observer;
        onExit = onExit == null ? code -> { } : onExit;
    }
}
