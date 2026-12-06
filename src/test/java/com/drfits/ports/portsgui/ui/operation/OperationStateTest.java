package com.drfits.ports.portsgui.ui.operation;

import com.drfits.ports.portsgui.core.MessageRef;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Phase transitions, the indicator truth table and the auto-return on failure. */
class OperationStateTest {

    private final OperationState state = new OperationState();

    @Test
    void startsIdleWithoutAnIndicator() {
        assertEquals(OperationState.Phase.IDLE, state.phase().get());
        assertFalse(state.running().get());
        assertFalse(state.hidden().get());
        assertFalse(state.indicatorVisible().get());
        assertEquals("", state.detail().get());
        assertEquals(0, state.exitCode().get());
    }

    @Test
    void startRunsAndKeepsTheTitleReference() {
        MessageRef title = MessageRef.of("operation.upgrade", "zlib");

        state.start(title);

        assertEquals(OperationState.Phase.RUNNING, state.phase().get());
        assertTrue(state.running().get());
        assertFalse(state.hidden().get());
        assertEquals(title, state.title().get());
    }

    @Test
    void indicatorIsOnlyVisibleWhileRunningAndHidden() {
        state.start(MessageRef.of("operation.clean"));
        assertFalse(state.indicatorVisible().get());

        state.hide();
        assertTrue(state.hidden().get());
        assertTrue(state.indicatorVisible().get());

        state.show();
        assertFalse(state.hidden().get());
        assertFalse(state.indicatorVisible().get());
    }

    @Test
    void hidingAFinishedOperationIsIgnored() {
        state.start(MessageRef.of("operation.clean"));
        state.succeed();

        state.hide();

        assertFalse(state.hidden().get());
        assertFalse(state.indicatorVisible().get());
    }

    @Test
    void successClearsHiddenAndDetail() {
        state.start(MessageRef.of("operation.clean"));
        state.fail(3, "boom");
        state.succeed();

        assertEquals(OperationState.Phase.SUCCEEDED, state.phase().get());
        assertFalse(state.running().get());
        assertFalse(state.hidden().get());
        assertEquals("", state.detail().get());
        assertEquals(0, state.exitCode().get());
    }

    @Test
    void failureKeepsTheExitCodeAndClearsHidden() {
        state.start(MessageRef.of("operation.clean"));
        state.hide();

        state.fail(65, "Error: boom");

        assertEquals(OperationState.Phase.FAILED, state.phase().get());
        assertFalse(state.hidden().get(), "a failure returns the window to the front");
        assertFalse(state.indicatorVisible().get());
        assertEquals(65, state.exitCode().get());
        assertEquals("Error: boom", state.detail().get());
    }

    @Test
    void cancellationIsNeutralAndClearsHidden() {
        state.start(MessageRef.of("operation.clean"));
        state.hide();
        state.cancel();

        assertEquals(OperationState.Phase.CANCELED, state.phase().get());
        assertEquals(0, state.exitCode().get());
        assertEquals("", state.detail().get());
        assertFalse(state.hidden().get());
    }

    @Test
    void dismissResetsEverythingButTheTitle() {
        MessageRef title = MessageRef.of("operation.clean");
        state.start(title);
        state.fail(9, "boom");

        state.dismiss();

        assertEquals(OperationState.Phase.IDLE, state.phase().get());
        assertFalse(state.running().get());
        assertFalse(state.indicatorVisible().get());
        assertEquals("", state.detail().get());
        assertEquals(0, state.exitCode().get());
        assertEquals(title, state.title().get(), "the last title survives for the footer");
    }

    @Test
    void aNullTitleBecomesAnEmptyReference() {
        state.start(null);

        assertTrue(state.title().get().isEmpty());
    }
}
