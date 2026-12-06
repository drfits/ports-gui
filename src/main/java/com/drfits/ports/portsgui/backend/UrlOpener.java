package com.drfits.ports.portsgui.backend;

/**
 * Port for opening an external URL. Implementations run the OS handler off the FX thread
 * and never report back to the UI.
 */
public interface UrlOpener {

    void open(String url);
}
