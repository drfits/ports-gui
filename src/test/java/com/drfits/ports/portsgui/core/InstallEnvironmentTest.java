package com.drfits.ports.portsgui.core;

import org.junit.jupiter.api.Test;

import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;

class InstallEnvironmentTest {

    @Test
    void readsVersionAndNormalizesArchitecture() {
        Properties properties = new Properties();
        properties.setProperty("os.version", " 15.2 ");
        properties.setProperty("os.arch", "aarch64");

        InstallEnvironment environment = InstallEnvironment.capture(properties);

        assertEquals("15.2", environment.osVersion());
        assertEquals("arm64", environment.arch());
    }

    @Test
    void intelLabelsStayMacPortsCompatible() {
        assertEquals("x86_64", InstallEnvironment.normalizeArch("x86_64"));
        assertEquals("x86_64", InstallEnvironment.normalizeArch("amd64"));
        assertEquals("", InstallEnvironment.normalizeArch(null));
        assertEquals("", InstallEnvironment.normalizeArch("  "));
    }
}
