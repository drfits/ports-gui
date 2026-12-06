package com.drfits.ports.portsgui.backend;

/**
 * Settings seam for the on-disk port cache. The UI shows its size and can drop every cached row;
 * a host without the native SQLite cache reports {@link #available()} false. Implementations may
 * block, so the UI calls them off the FX thread.
 */
public interface CacheAdminPort {

    boolean available();

    /** Bytes currently held by the cache files, including the WAL sidecars. */
    long sizeBytes();

    /** Whether port metadata is read from and written to the cache right now. */
    boolean enabled();

    /** Turns cache usage on or off; enabling starts a fingerprint check in the background. */
    void setEnabled(boolean enabled);

    /** Drops every cached row and generation; the catalogue rebuilds on the next refresh. */
    void clear();
}
