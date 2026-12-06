package com.drfits.ports.portsgui.backend;

import java.io.IOException;
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Opens http(s) URLs with {@code /usr/bin/open} on a background executor. Only web links are
 * accepted; failures are logged locally because the UI has nothing actionable to show.
 */
public final class MacUrlOpener implements UrlOpener {

    private static final Logger LOG = Logger.getLogger(MacUrlOpener.class.getName());

    private final Executor executor;

    public MacUrlOpener(Executor executor) {
        this.executor = Objects.requireNonNull(executor, "executor");
    }

    @Override
    public void open(String url) {
        if (!isWebUrl(url)) {
            return;
        }
        executor.execute(() -> {
            try {
                new ProcessBuilder("/usr/bin/open", url).start();
            } catch (IOException e) {
                LOG.log(Level.FINE, "Could not open " + url, e);
            }
        });
    }

    static boolean isWebUrl(String url) {
        if (url == null) {
            return false;
        }
        String value = url.strip().toLowerCase(java.util.Locale.ROOT);
        return value.startsWith("http://") || value.startsWith("https://");
    }
}
