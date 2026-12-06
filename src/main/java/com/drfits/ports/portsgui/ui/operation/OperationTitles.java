package com.drfits.ports.portsgui.ui.operation;

import com.drfits.ports.portsgui.core.MessageRef;

/**
 * Single mapping from a per-build operation reference to the concise action name shown as the
 * sheet title. The target keeps the exact build; an unknown or empty target is returned unchanged
 * so the header is never blank.
 */
public final class OperationTitles {

    private OperationTitles() {
    }

    /** Action name for {@code target}; the target itself when no concise name exists. */
    public static MessageRef action(MessageRef target) {
        if (target == null) {
            return MessageRef.empty();
        }
        if (target.parts().isEmpty()) {
            return target;
        }
        String action = actionKey(target.parts().get(0).key());
        return action == null ? target : MessageRef.of(action);
    }

    /** Action key for one target key, or {@code null} when the key has no concise form. */
    public static String actionKey(String targetKey) {
        if (targetKey == null || targetKey.isBlank()) {
            return null;
        }
        return switch (targetKey) {
            case "operation.uninstallVersion" -> "operation.action.uninstall";
            case "operation.upgrade" -> "operation.action.upgrade";
            case "operation.clean" -> "operation.action.clean";
            case "operation.activate" -> "operation.action.activate";
            case "operation.updateAll" -> "operation.action.updateAll";
            case "operation.updateCheck" -> "operation.action.updateCheck";
            case "operation.prefetch" -> "operation.action.prefetch";
            case "operation.applyVariants" -> "operation.action.applyVariants";
            case "operation.install" -> "operation.action.install";
            case "operation.installNew" -> "operation.action.install";
            case "operation.migrate" -> "operation.action.migrate";
            case "operation.select" -> "operation.action.select";
            case "operation.setRequested" -> "operation.action.setRequested";
            case "operation.unsetRequested" -> "operation.action.unsetRequested";
            case "guard.health.repair" -> "guard.action.repair";
            default -> null;
        };
    }
}
