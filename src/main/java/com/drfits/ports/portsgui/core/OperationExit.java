package com.drfits.ports.portsgui.core;

/**
 * Explicit mapping from a finished privileged run to the outcome the UI reports. One place owns
 * the rules: exit code {@code 0} is success, {@code -128} is an authorization cancellation, and
 * everything else – including a start failure that never produced a code – is a failure that keeps
 * a usable exit code for the banner.
 */
public record OperationExit(int code, PrivilegeOutcome outcome) {

    /** Code shown when no real exit code exists (start failure, broken completion). */
    public static final int UNKNOWN_FAILURE_CODE = 1;
    /** osascript's user-cancel code; the only negative code treated as neutral. */
    public static final int AUTHORIZATION_CANCELED = -128;

    public static OperationExit of(Integer rawCode, String outputTail, boolean startFailed) {
        if (startFailed || rawCode == null) {
            return new OperationExit(UNKNOWN_FAILURE_CODE, PrivilegeOutcome.FAILED);
        }
        int code = rawCode;
        if (code == 0) {
            return new OperationExit(0, PrivilegeOutcome.SUCCEEDED);
        }
        if (code == AUTHORIZATION_CANCELED) {
            return new OperationExit(code, PrivilegeOutcome.CANCELED);
        }
        PrivilegeOutcome classified = PrivilegeOutcome.classify(code, outputTail);
        if (classified == PrivilegeOutcome.CANCELED) {
            return new OperationExit(code, PrivilegeOutcome.CANCELED);
        }
        return new OperationExit(code, PrivilegeOutcome.FAILED);
    }

    public boolean failed() {
        return outcome == PrivilegeOutcome.FAILED;
    }
}
