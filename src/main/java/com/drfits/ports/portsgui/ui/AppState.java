package com.drfits.ports.portsgui.ui;

import com.drfits.ports.portsgui.config.Theme;
import com.drfits.ports.portsgui.core.DiskUsage;
import com.drfits.ports.portsgui.core.MacPortsStatus;
import com.drfits.ports.portsgui.ui.nav.NavDestination;
import com.drfits.ports.portsgui.ui.components.ModalRelay;
import com.drfits.ports.portsgui.ui.operation.OperationSheetRelay;
import com.drfits.ports.portsgui.ui.operation.OperationState;
import com.drfits.ports.portsgui.ui.ports.PortRow;
import com.drfits.ports.portsgui.ui.toast.ToastRelay;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * FX-thread state shared by the shell and the ports screen. Bounded: the
 * installed list is capped so a broken command can never grow it without limit.
 */
public final class AppState {

    public static final int MAX_INSTALLED = 20_000;
    public static final int MAX_ACTIVE_KEYS = 20_000;
    public static final int MAX_PREFETCHED = 20_000;
    /** Rendered as {@code –}: the requested scope could not be read. */
    public static final int UNKNOWN_TOTAL = -1;
    /** Guard aggregation (#74) has not reported yet: the sidebar badge stays hidden. */
    public static final int GUARD_UNKNOWN = -1;

    private final ObjectProperty<Theme> theme = new SimpleObjectProperty<>(Theme.LIGHT);
    /** Active shell route; written only by {@code MainController.markActive}. FX thread only. */
    private final ObjectProperty<NavDestination> activeDestination =
            new SimpleObjectProperty<>(this, "activeDestination", NavDestination.INSTALLED);
    /** Session-only inspector visibility shared by the #62 rail and the View menu. */
    private final BooleanProperty inspectorOpen = new SimpleBooleanProperty(this, "inspectorOpen",
            true);
    /** Shell sidebar visibility (#94): auto-hidden below the narrow breakpoint, user-overridable. */
    private final BooleanProperty sidebarVisible = new SimpleBooleanProperty(this,
            "sidebarVisible", true);
    private final ObjectProperty<MacPortsStatus> macPortsStatus =
            new SimpleObjectProperty<>(new MacPortsStatus.Checking());
    private final ObservableList<PortRow> ports = FXCollections.observableArrayList();
    private final ObservableList<PortRow> outdatedRows = FXCollections.observableArrayList();
    private final BooleanProperty outdatedView = new SimpleBooleanProperty(false);
    private final StringProperty filter = new SimpleStringProperty("");
    private final BooleanProperty requestedOnly = new SimpleBooleanProperty(true);
    private final BooleanProperty activeOnly = new SimpleBooleanProperty(true);
    private final IntegerProperty installedTotal = new SimpleIntegerProperty(0);
    private final IntegerProperty requestedTotal = new SimpleIntegerProperty(UNKNOWN_TOTAL);
    private final IntegerProperty outdatedTotal = new SimpleIntegerProperty(0);
    private final BooleanProperty updateCheckFailed = new SimpleBooleanProperty(false);
    private final IntegerProperty guardWarningCount = new SimpleIntegerProperty(GUARD_UNKNOWN);
    private final BooleanProperty migrationRequired = new SimpleBooleanProperty(false);
    private final StringProperty migrationReason = new SimpleStringProperty("");
    private final BooleanProperty loading = new SimpleBooleanProperty(false);
    private final BooleanProperty prefetching = new SimpleBooleanProperty(false);
    private final BooleanProperty diskScanning = new SimpleBooleanProperty(false);
    private final ObjectProperty<DiskUsage> diskUsage = new SimpleObjectProperty<>();
    private final OperationState operation = new OperationState();
    private final ToastRelay toasts = new ToastRelay();
    private final ModalRelay modals = new ModalRelay();
    private final OperationSheetRelay operations = new OperationSheetRelay();
    private final ObjectProperty<Instant> refreshedAt = new SimpleObjectProperty<>();
    private final ObjectProperty<Instant> indexStamp = new SimpleObjectProperty<>();
    private final BooleanProperty baseOutdated = new SimpleBooleanProperty(false);
    private Set<String> activeKeySet = Set.of();
    private Set<String> prefetchedKeySet = Set.of();
    private boolean migrationSticky;
    private static final int MAX_MIGRATION_REASON = 200;

    public ObjectProperty<Theme> theme() {
        return theme;
    }

    /**
     * Active shell route (#87). The menu binds its radio checkmarks to this property; the sidebar
     * remains the writer through {@code MainController.markActive}. FX thread only.
     */
    public ObjectProperty<NavDestination> activeDestination() {
        return activeDestination;
    }

    /**
     * Single inspector-visibility state (#62 rail + #87 View menu). Session-only, FX thread only.
     */
    public BooleanProperty inspectorOpen() {
        return inspectorOpen;
    }

    /** Sidebar visibility shared by the shell, the header toggle and the View menu (#94). */
    public BooleanProperty sidebarVisible() {
        return sidebarVisible;
    }

    public ObjectProperty<MacPortsStatus> macPortsStatus() {
        return macPortsStatus;
    }

    public ObservableList<PortRow> ports() {
        return ports;
    }

    public StringProperty filter() {
        return filter;
    }

    /** When true the next refresh runs {@code port installed requested}. */
    public BooleanProperty requestedOnly() {
        return requestedOnly;
    }

    /** Client-side filter: hide inactive rows. */
    public BooleanProperty activeOnly() {
        return activeOnly;
    }

    /**
     * True while the screen shows the Updates view: one row per {@code port outdated} entry,
     * independent of the installed-table filters. FX thread only.
     */
    public BooleanProperty outdatedView() {
        return outdatedView;
    }

    /** Rows for the Updates view, derived from the last successful outdated read. FX thread only. */
    public ObservableList<PortRow> outdatedRows() {
        return outdatedRows;
    }

    /** Replaces the Updates rows with the caller's order, keeping the hard cap. Never appends. */
    public void replaceOutdatedRows(List<PortRow> loaded) {
        outdatedRows.setAll(loaded.stream()
                .limit(MAX_INSTALLED)
                .toList());
    }

    /**
     * Rows from the last successful full {@code port installed}; independent of filters.
     * FX thread only.
     */
    public IntegerProperty installedTotal() {
        return installedTotal;
    }

    /**
     * Distinct requested port names from the last {@code port installed requested};
     * {@link #UNKNOWN_TOTAL} when that scope failed. Never derived from table rows.
     */
    public IntegerProperty requestedTotal() {
        return requestedTotal;
    }

    /**
     * System-wide count of outdated ports, independent of the table filters. Set from the
     * last successful refresh; never derived from the filtered row list.
     */
    public IntegerProperty outdatedTotal() {
        return outdatedTotal;
    }

    /**
     * True when the last refresh finished but the {@code port outdated} read failed (or the
     * whole refresh failed). The tray shows {@code Update check failed} instead of a stale
     * count; the in-app counter keeps its previous value. FX thread only.
     */
    public BooleanProperty updateCheckFailed() {
        return updateCheckFailed;
    }

    /**
     * Aggregated Guard warning count (#74 owns the aggregation, #54 owns the sidebar badge).
     * {@link #GUARD_UNKNOWN} until the first aggregation; the badge renders nothing at unknown or
     * zero. FX thread only.
     */
    public IntegerProperty guardWarningCount() {
        return guardWarningCount;
    }

    /**
     * True when MacPorts reports a platform mismatch after a macOS upgrade. Locks every mutating
     * action until an explicit Re-check or a successful migration clears it. FX thread only.
     */
    public BooleanProperty migrationRequired() {
        return migrationRequired;
    }

    /** Bounded, collapsed reason shown in the migration banner. FX thread only. */
    public StringProperty migrationReason() {
        return migrationReason;
    }

    /**
     * Marks the migration guard as active. A privileged-failure origin is sticky: a later routine
     * refresh may not downgrade it. Only {@link #clearMigration()} resets the sticky bit.
     */
    public void markMigrationRequired(String reason, boolean stickyOrigin) {
        migrationReason.set(migrationReasonText(reason));
        migrationSticky = migrationSticky || stickyOrigin;
        migrationRequired.set(true);
    }

    /** Clears the flag, reason and sticky bit. The only reset path. FX thread only. */
    public void clearMigration() {
        migrationRequired.set(false);
        migrationReason.set("");
        migrationSticky = false;
    }

    /** Package-private test seam: true when a privileged failure set the flag. */
    boolean migrationSticky() {
        return migrationSticky;
    }

    /** Blank stays blank: the controller renders the localized default reason. */
    private static String migrationReasonText(String reason) {
        String value = reason == null ? "" : reason.replaceAll("\\s+", " ").strip();
        if (value.isEmpty()) {
            return "";
        }
        return value.length() <= MAX_MIGRATION_REASON
                ? value
                : value.substring(0, MAX_MIGRATION_REASON - 1) + "…";
    }

    public BooleanProperty loading() {
        return loading;
    }

    /** True while a pre-fetch is running; the tray indicator (feature 15) will bind to it. */
    public BooleanProperty prefetching() {
        return prefetching;
    }

    public ObjectProperty<Instant> refreshedAt() {
        return refreshedAt;
    }

    /** Newest readable PortIndex mtime; null means unknown, unavailable or still loading. */
    public ObjectProperty<Instant> indexStamp() {
        return indexStamp;
    }

    /** True after MacPorts reported a stale base; cleared only by a successful selfupdate. */
    public BooleanProperty baseOutdated() {
        return baseOutdated;
    }

    /** Last disk metrics; null means unknown, unavailable or failed. */
    public ObjectProperty<DiskUsage> diskUsage() {
        return diskUsage;
    }

    /** True while a background disk scan is in flight; disables Clean. */
    public BooleanProperty diskScanning() {
        return diskScanning;
    }

    /** Single source of truth for the privileged operation and its background indicator. */
    public OperationState operation() {
        return operation;
    }

    /**
     * Transient feedback relay (#85). Silent until the shell mounts its toast layer, so controllers
     * and their unit tests never need a JavaFX scene. FX thread only.
     */
    public ToastRelay toasts() {
        return toasts;
    }

    /**
     * Shared modal layer (#88). Silent until the shell mounts its host, so controllers and their
     * unit tests never need a dialog window. FX thread only.
     */
    public ModalRelay modals() {
        return modals;
    }

    /**
     * Shared operation sheet (#112). Silent until the shell mounts the sheet, so controllers and
     * their unit tests never need a scene. FX thread only.
     */
    public OperationSheetRelay operations() {
        return operations;
    }

    /** Immutable snapshot of {@code name@version} keys for every active installed entry. */
    public Set<String> activeKeys() {
        return activeKeySet;
    }

    /** Immutable snapshot of {@code name@installedVersion} keys downloaded this session. */
    public Set<String> prefetchedKeys() {
        return prefetchedKeySet;
    }

    /**
     * Replaces the prefetched-key snapshot, skipping null/blank entries and capping at
     * {@link #MAX_PREFETCHED}. A partial set is still honest: every retained key was fetched.
     * FX thread only.
     */
    public void replacePrefetched(Set<String> keys) {
        Set<String> copy = new LinkedHashSet<>();
        if (keys != null) {
            for (String key : keys) {
                if (key == null || key.isBlank()) {
                    continue;
                }
                if (copy.size() >= MAX_PREFETCHED) {
                    break;
                }
                copy.add(key);
            }
        }
        prefetchedKeySet = Set.copyOf(copy);
    }

    /**
     * Replaces the active-key snapshot in insertion order, capped at {@link #MAX_ACTIVE_KEYS}.
     * On overflow the set is cleared and marked incomplete so the caller skips the scan instead of
     * misclassifying archives. FX thread only.
     */
    public boolean replaceActiveKeys(Set<String> keys) {
        Set<String> copy = new LinkedHashSet<>();
        if (keys != null) {
            for (String key : keys) {
                if (key == null || key.isBlank()) {
                    continue;
                }
                if (copy.size() >= MAX_ACTIVE_KEYS) {
                    activeKeySet = Set.of();
                    return false;
                }
                copy.add(key);
            }
        }
        activeKeySet = Set.copyOf(copy);
        return true;
    }

    /** Replaces the list with the caller's order, keeping the hard cap. Never appends. */
    public void replacePorts(List<PortRow> loaded) {
        ports.setAll(loaded.stream()
                .limit(MAX_INSTALLED)
                .toList());
    }
}
