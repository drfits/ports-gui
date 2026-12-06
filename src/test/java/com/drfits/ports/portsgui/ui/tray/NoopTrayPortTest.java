package com.drfits.ports.portsgui.ui.tray;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** The headless fallback must be completely inert. */
class NoopTrayPortTest {

    @Test
    void reportsUnavailable() {
        assertFalse(new NoopTrayPort().available());
    }

    @Test
    void everyCallIsANoOpAndNoCallbackEverFires() {
        NoopTrayPort port = new NoopTrayPort();
        AtomicInteger calls = new AtomicInteger();
        TrayCallbacks callbacks = new TrayCallbacks(calls::incrementAndGet, calls::incrementAndGet,
                calls::incrementAndGet, calls::incrementAndGet);
        TrayModel model = new TrayModel("Ports GUI", "Up to date", TrayStatus.UP_TO_DATE);

        assertDoesNotThrow(() -> {
            port.install(model, callbacks);
            port.update(model);
            port.dispose();
            port.dispose();
        });
        assertEquals(0, calls.get());
    }
}
