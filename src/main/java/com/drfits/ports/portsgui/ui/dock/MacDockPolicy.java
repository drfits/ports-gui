package com.drfits.ports.portsgui.ui.dock;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * {@code TransformProcessType} adapter for the macOS activation policy. The JDK exposes no
 * accessory/foreground switch, so this is the only native bridge in the project; it is opened once
 * on the FX thread after AWT is warm, every call is guarded and a failure leaves the policy as-is.
 *
 * <p>Uses the FFM API against the system ApplicationServices framework; no bundled or extracted
 * library is involved.
 */
public final class MacDockPolicy implements DockPolicy {

    static final String SERVICES_FRAMEWORK =
            "/System/Library/Frameworks/ApplicationServices.framework/ApplicationServices";
    /** Objective-C runtime; the only way to send {@code activateIgnoringOtherApps:} to NSApplication. */
    static final String OBJC_RUNTIME = "/usr/lib/libobjc.A.dylib";

    /** {@code kProcessTransformToUIElementApplication}: no Dock icon, menu bar still active. */
    private static final int UI_ELEMENT = 4;
    /** {@code kProcessTransformToForegroundApplication}: a regular application with a Dock icon. */
    private static final int FOREGROUND = 1;
    /** {@code kCurrentProcess} in the low half of the process serial number. */
    private static final int CURRENT_PROCESS = 2;
    private static final int PSN_BYTES = 8;

    private static final Logger LOG = Logger.getLogger(MacDockPolicy.class.getName());
    private static final Linker LINKER = Linker.nativeLinker();

    private final Arena arena;
    private final MethodHandle transform;
    private final MemorySegment processSerialNumber;
    private final MethodHandle activateIgnoringOtherApps;
    private final MemorySegment nsApplication;
    private final MemorySegment activateSelector;

    private MacDockPolicy(Arena arena, MethodHandle transform, MemorySegment processSerialNumber,
                          MethodHandle activateIgnoringOtherApps, MemorySegment nsApplication,
                          MemorySegment activateSelector) {
        this.arena = arena;
        this.transform = transform;
        this.processSerialNumber = processSerialNumber;
        this.activateIgnoringOtherApps = activateIgnoringOtherApps;
        this.nsApplication = nsApplication;
        this.activateSelector = activateSelector;
    }

    /**
     * Opens the bridge once. Empty on a headless JVM (the test suite) or when the framework or the
     * symbol is missing; nothing is logged above INFO and nothing propagates.
     */
    public static Optional<DockPolicy> open() {
        if (Boolean.getBoolean("java.awt.headless")) {
            return Optional.empty();
        }
        try {
            Arena arena = Arena.ofConfined();
            SymbolLookup library = SymbolLookup.libraryLookup(SERVICES_FRAMEWORK, arena);
            MethodHandle transform = LINKER.downcallHandle(
                    library.find("TransformProcessType")
                            .orElseThrow(() -> new IllegalStateException("TransformProcessType not found")),
                    FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.JAVA_INT));
            MemorySegment psn = arena.allocate(PSN_BYTES);
            psn.set(ValueLayout.JAVA_INT, 0, 0);
            psn.set(ValueLayout.JAVA_INT, 4, CURRENT_PROCESS);
            Activation activation = Activation.open(arena);
            return Optional.of(new MacDockPolicy(arena, transform, psn,
                    activation.activate(), activation.application(), activation.selector()));
        } catch (Throwable failure) {
            LOG.log(Level.INFO, "Activation policy bridge unavailable: " + failure.getMessage());
            return Optional.empty();
        }
    }

    @Override
    public void accessory() {
        apply(UI_ELEMENT);
    }

    @Override
    public void regular() {
        apply(FOREGROUND);
    }

    private void apply(int state) {
        try {
            int status = (int) transform.invokeExact(processSerialNumber, state);
            if (status != 0) {
                LOG.fine("TransformProcessType(" + state + ") returned " + status);
            }
        } catch (Throwable failure) {
            LOG.log(Level.INFO, "Could not switch the activation policy", failure);
        }
    }

    /**
     * A window restored by an accessory app is ordered behind the active app until the process
     * itself is activated. JavaFX's {@code toFront} does not do that, so NSApplication gets an
     * explicit {@code activateIgnoringOtherApps:} once the window is visible.
     */
    @Override
    public void activate() {
        if (activateIgnoringOtherApps == null || nsApplication == null) {
            return;
        }
        try {
            activateIgnoringOtherApps.invokeExact(nsApplication, activateSelector, true);
        } catch (Throwable failure) {
            LOG.log(Level.FINE, "Could not activate the application", failure);
        }
    }

    @Override
    public void close() {
        try {
            arena.close();
        } catch (Throwable failure) {
            LOG.log(Level.FINE, "Could not release the activation policy bridge", failure);
        }
    }

    /** NSApplication activation through libobjc; empty on any failure. */
    private record Activation(MethodHandle activate, MemorySegment application,
                              MemorySegment selector) {

        static final Activation NONE = new Activation(null, null, null);

        static Activation open(Arena arena) {
            try {
                SymbolLookup runtime = SymbolLookup.libraryLookup(OBJC_RUNTIME, arena);
                MethodHandle getClass = LINKER.downcallHandle(
                        runtime.find("objc_getClass").orElseThrow(),
                        FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS));
                MethodHandle selector = LINKER.downcallHandle(
                        runtime.find("sel_registerName").orElseThrow(),
                        FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS));
                MethodHandle send = LINKER.downcallHandle(
                        runtime.find("objc_msgSend").orElseThrow(),
                        FunctionDescriptor.of(ValueLayout.ADDRESS,
                                ValueLayout.ADDRESS, ValueLayout.ADDRESS));
                MethodHandle activate = LINKER.downcallHandle(
                        runtime.find("objc_msgSend").orElseThrow(),
                        FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS,
                                ValueLayout.JAVA_BOOLEAN));
                MemorySegment classRef = (MemorySegment) getClass.invokeExact(
                        arena.allocateFrom("NSApplication"));
                MemorySegment shared = (MemorySegment) selector.invokeExact(
                        arena.allocateFrom("sharedApplication"));
                MemorySegment application = (MemorySegment) send.invokeExact(classRef, shared);
                MemorySegment activateSelector = (MemorySegment) selector.invokeExact(
                        arena.allocateFrom("activateIgnoringOtherApps:"));
                return new Activation(activate, application, activateSelector);
            } catch (Throwable failure) {
                LOG.log(Level.FINE, "Application activation bridge unavailable", failure);
                return NONE;
            }
        }
    }
}
