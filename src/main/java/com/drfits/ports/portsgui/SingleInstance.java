package com.drfits.ports.portsgui;

import java.io.IOException;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * One process per user. The first launch takes an exclusive lock inside the cache directory and
 * listens on a Unix-domain socket; every later launch gets no lock, pokes that socket and exits,
 * so the already running window comes to the front instead of a second one appearing.
 *
 * <p>The lock is released by the OS on process death, so a crash never blocks the next launch. A
 * socket left behind is removed by the next owner before it binds.
 */
public final class SingleInstance implements AutoCloseable {

    static final String LOCK_FILE = "instance.lock";
    static final String SOCKET_FILE = "instance.sock";
    private static final String ACTIVATE = "activate\n";
    private static final int MAX_REQUEST = 64;

    private static volatile SingleInstance current;

    private final FileChannel lockChannel;
    private final FileLock lock;
    private final Path socketFile;
    private final Consumer<Runnable> ui;
    private volatile ServerSocketChannel server;
    private volatile Runnable onActivate;
    private volatile boolean closed;

    private SingleInstance(FileChannel lockChannel, FileLock lock, Path socketFile,
                           Consumer<Runnable> ui) {
        this.lockChannel = lockChannel;
        this.lock = lock;
        this.socketFile = socketFile;
        this.ui = ui;
    }

    /**
     * Claims the single-instance lock for {@code dir}. Returns empty when another instance already
     * owns it; an unreadable app directory is not fatal and falls back to a plain launch.
     */
    public static Optional<SingleInstance> claim(Path dir, Consumer<Runnable> ui) {
        Path lockFile = dir.resolve(LOCK_FILE);
        FileChannel channel = null;
        try {
            Files.createDirectories(dir);
            channel = FileChannel.open(lockFile,
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE);
            FileLock lock = channel.tryLock();
            if (lock == null) {
                channel.close();
                return Optional.empty();
            }
            SingleInstance instance = new SingleInstance(channel, lock,
                    dir.resolve(SOCKET_FILE), ui);
            instance.listen();
            current = instance;
            return Optional.of(instance);
        } catch (OverlappingFileLockException alreadyOwned) {
            closeQuietly(channel);
            return Optional.empty();
        } catch (IOException | RuntimeException unreadable) {
            closeQuietly(channel);
            return Optional.empty();
        }
    }

    /** The instance claimed by this process, if any; the application wires it to its window. */
    public static SingleInstance current() {
        return current;
    }

    /**
     * Asks the running instance to show its window. Returns false when nobody is listening, which
     * is what a launch during shutdown sees; the caller exits either way.
     */
    public static boolean signal(Path dir) {
        Path socketFile = dir.resolve(SOCKET_FILE);
        try (SocketChannel socket = SocketChannel.open(StandardProtocolFamily.UNIX)) {
            socket.connect(UnixDomainSocketAddress.of(socketFile));
            ByteBuffer request = ByteBuffer.wrap(ACTIVATE.getBytes(StandardCharsets.UTF_8));
            while (request.hasRemaining()) {
                socket.write(request);
            }
            return true;
        } catch (IOException | RuntimeException unavailable) {
            return false;
        }
    }

    /** Runs on the UI thread when a later launch asks for the window. */
    public void onActivate(Runnable action) {
        this.onActivate = action;
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        onActivate = null;
        ServerSocketChannel open = server;
        server = null;
        if (open != null) {
            try {
                open.close();
            } catch (IOException ignored) {
                // Closing only unblocks the listener thread; the lock still goes away below.
            }
        }
        try {
            Files.deleteIfExists(socketFile);
        } catch (IOException ignored) {
            // The next owner removes a stale socket before binding.
        }
        try {
            lock.release();
        } catch (IOException ignored) {
            // The OS drops it on exit anyway.
        }
        closeQuietly(lockChannel);
        if (current == this) {
            current = null;
        }
    }

    private void listen() {
        Path socketFile = this.socketFile;
        try {
            Files.deleteIfExists(socketFile);
            ServerSocketChannel opened = ServerSocketChannel.open(StandardProtocolFamily.UNIX);
            opened.bind(UnixDomainSocketAddress.of(socketFile));
            server = opened;
        } catch (IOException | RuntimeException unsupported) {
            // No socket (older platform, restricted temp path): the lock still prevents a second
            // window, it just cannot raise the first one.
            return;
        }
        Thread listener = new Thread(this::acceptLoop, "ports-single-instance");
        listener.setDaemon(true);
        listener.start();
    }

    private void acceptLoop() {
        while (!closed) {
            ServerSocketChannel open = server;
            if (open == null) {
                return;
            }
            try (SocketChannel request = open.accept()) {
                ByteBuffer buffer = ByteBuffer.allocate(MAX_REQUEST);
                while (buffer.hasRemaining()) {
                    int read = request.read(buffer);
                    if (read <= 0 || buffer.get(buffer.position() - 1) == '\n') {
                        break;
                    }
                }
                buffer.flip();
                String text = StandardCharsets.UTF_8.decode(buffer).toString();
                if (text.startsWith(ACTIVATE.strip())) {
                    fire();
                }
            } catch (IOException stopping) {
                return;
            }
        }
    }

    private void fire() {
        Runnable action = onActivate;
        if (action == null) {
            // The window is still being built; it shows on its own in a moment.
            return;
        }
        try {
            ui.accept(action);
        } catch (RuntimeException unavailable) {
            // Toolkit already shutting down: the second launch simply exits.
        }
    }

    private static void closeQuietly(FileChannel channel) {
        if (channel == null) {
            return;
        }
        try {
            channel.close();
        } catch (IOException ignored) {
            // Nothing to recover from a lock file that cannot be closed.
        }
    }
}
