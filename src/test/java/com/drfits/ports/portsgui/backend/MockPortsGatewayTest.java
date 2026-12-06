package com.drfits.ports.portsgui.backend;

import com.drfits.ports.portsgui.core.MacPortsStatus;
import com.drfits.ports.portsgui.core.PortEntry;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CompletionException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MockPortsGatewayTest {

    @Test
    void blankAndUnknownNamesSelectNoMock() {
        assertTrue(MockPortsGateway.fromName(null).isEmpty());
        assertTrue(MockPortsGateway.fromName("").isEmpty());
        assertTrue(MockPortsGateway.fromName("   ").isEmpty());
        assertTrue(MockPortsGateway.fromName("nope").isEmpty());
    }

    @Test
    void standardPresetReportsAvailablePortsWithOneInactiveAndThreeOutdated() {
        PortsGateway gateway = gateway("standard");

        MacPortsStatus status = gateway.status().join();
        assertInstanceOf(MacPortsStatus.Available.class, status);
        assertEquals("2.12.7", status.label());

        List<PortEntry> installed = gateway.installed(false).join();
        assertTrue(installed.size() >= 10 && installed.size() <= 20);
        assertTrue(installed.stream().anyMatch(entry -> !entry.active()));
        assertEquals(3, gateway.outdated().join().size());
        assertEquals(1, gateway.selectGroups().join().size());
    }

    @Test
    void emptyPresetIsAvailableWithNoPorts() {
        PortsGateway gateway = gateway("empty");

        assertInstanceOf(MacPortsStatus.Available.class, gateway.status().join());
        assertTrue(gateway.installed(false).join().isEmpty());
        assertTrue(gateway.outdated().join().isEmpty());
    }

    @Test
    void unavailablePresetReportsNotFoundAndRejectsReads() {
        PortsGateway gateway = gateway("unavailable");

        assertInstanceOf(MacPortsStatus.NotFound.class, gateway.status().join());
        assertTrue(gateway.installed(false).join().isEmpty());
        assertTrue(gateway.outdated().join().isEmpty());
        assertThrows(CompletionException.class, () -> gateway.details("curl").join());
    }

    @Test
    void installedFailsPresetStaysAvailableButFailsTheInstalledRead() {
        PortsGateway gateway = gateway("installed-fails");

        assertInstanceOf(MacPortsStatus.Available.class, gateway.status().join());
        assertThrows(CompletionException.class, () -> gateway.installed(false).join());
    }

    private static PortsGateway gateway(String preset) {
        return MockPortsGateway.fromName(preset).orElseThrow();
    }
}
