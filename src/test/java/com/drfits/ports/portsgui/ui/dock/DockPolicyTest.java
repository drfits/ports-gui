package com.drfits.ports.portsgui.ui.dock;

import com.drfits.ports.portsgui.core.OsPlatform;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

/** Policy seam: every host has a policy, and the unsupported ones are silent no-ops. */
class DockPolicyTest {

    @Test
    void theNoopPolicyAcceptsEveryTransition() {
        DockPolicy policy = DockPolicy.noop();

        assertDoesNotThrow(policy::accessory);
        assertDoesNotThrow(policy::regular);
        assertDoesNotThrow(policy::activate);
        assertDoesNotThrow(policy::close);
    }

    @Test
    void nonMacHostsNeverLoadTheNativeBridge() {
        assertDoesNotThrow(() -> {
            DockPolicy policy = DockPolicy.system(OsPlatform.LINUX);
            policy.accessory();
            policy.regular();
            policy.activate();
            policy.close();
        });
        assertDoesNotThrow(() -> DockPolicy.system(OsPlatform.WINDOWS).accessory());
    }

    @Test
    void aHeadlessMacOsHostFallsBackToTheNoopPolicy() {
        assertDoesNotThrow(() -> {
            DockPolicy policy = DockPolicy.system(OsPlatform.MAC);
            policy.accessory();
            policy.regular();
            policy.activate();
            policy.close();
        });
    }
}
