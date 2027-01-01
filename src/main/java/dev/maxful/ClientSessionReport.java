package dev.maxful;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import static java.nio.file.StandardCopyOption.ATOMIC_MOVE;
import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;
import static java.nio.file.StandardOpenOption.CREATE;
import static java.nio.file.StandardOpenOption.WRITE;

/** Saves a small diagnostic snapshot even when Minecraft never reaches its crash handler. */
public final class ClientSessionReport {
	private static volatile ClientSessionReport current;
	private static volatile boolean minimized;
	private static volatile long lastTick;
	private static volatile long lastFrame;
	private static volatile Thread clientThread;
	private long reportedTick;

	private final Instant started = Instant.now();
	private final long pid = ProcessHandle.current().pid();
	private final Path marker;
	private final Path pending;
	private final FileChannel lock;
	private final ScheduledExecutorService writer = Executors.newSingleThreadScheduledExecutor(task -> {
		Thread thread = new Thread(task, "Maxful Session Report");
		thread.setDaemon(true);
		return thread;
	});
	private boolean closed;

	private ClientSessionReport(Path logs, FileChannel lock) {
		this.marker = logs.resolve("maxful-session.txt");
		this.pending = logs.resolve("maxful-session.tmp");
		this.lock = lock;
	}

	public static void start(Path gameDir) {
		try {
			Path logs = Files.createDirectories(gameDir.resolve("logs"));
			FileChannel lock = FileChannel.open(logs.resolve("maxful-session.lock"), CREATE, WRITE);
			boolean started = false;
			try {
				if (lock.tryLock() == null) return; // another client is using this game directory
				ClientSessionReport session = new ClientSessionReport(logs, lock);
				if (Files.exists(session.marker)) {
					Path reports = Files.createDirectories(gameDir.resolve("crash-reports"));
					Path report = reports.resolve("maxful-interrupted-" + session.started.toEpochMilli() + "-" + session.pid + ".txt");
					Files.move(session.marker, report);
					Maxful.LOG.warn("Previous client session ended without completing shutdown. See {}", report);
				}
				session.writeSnapshot();
				session.writer.scheduleWithFixedDelay(session::update, 5, 5, TimeUnit.SECONDS);
				current = session;
				started = true;
			} finally {
				if (!started) lock.close();
			}
		} catch (IOException | RuntimeException e) {
			Maxful.LOG.warn("Could not start Maxful session reporting", e);
		}
	}

	public static void windowState(boolean hidden) {
		if (minimized != hidden) minimized = hidden;
	}

	public static void clientFrame() {
		clientThread = Thread.currentThread();
		lastFrame = System.currentTimeMillis();
	}

	public static void clientTick() {
		if (clientThread == null) clientThread = Thread.currentThread();
		lastTick = System.currentTimeMillis();
	}

	private synchronized void update() {
		if (closed) return;
		try {
			writeSnapshot();
		} catch (IOException e) {
			writer.shutdown();
			Maxful.LOG.warn("Could not update Maxful session report", e);
		}
	}

	private void writeSnapshot() throws IOException {
		Runtime runtime = Runtime.getRuntime();
		long tick = lastFrame != 0 ? lastFrame : lastTick;
		Thread thread = clientThread;
		String trace = "";
		if (tick != 0 && thread != null && System.currentTimeMillis() - tick >= 5000) {
			StringBuilder stack = new StringBuilder("Client stack during frame gap:\n");
			for (StackTraceElement frame : thread.getStackTrace()) stack.append("  at ").append(frame).append('\n');
			trace = stack.toString();
			if (reportedTick != tick) {
				reportedTick = tick;
				Maxful.LOG.warn("No client frame for at least 5 seconds. {}", trace);
			}
		}
		Files.writeString(pending, """
				Maxful client session snapshot
				If recovered from the previous launch, the client ended without completing shutdown.
				Session started (UTC): %s
				Snapshot written (UTC): %s
				Last client frame or tick (UTC): %s
				Window minimized: %s
				Process ID: %d
				Java: %s
				OS: %s (%s)
				Java heap: %d MiB used / %d MiB committed / %d MiB maximum
				For more detail, check the launcher output, the previous game log under logs/,
				and any JVM fatal-error log named hs_err_pid%d.log.
				""".formatted(started, Instant.now(), tick == 0 ? "none yet" : Instant.ofEpochMilli(tick),
				minimized, pid, Runtime.version(), System.getProperty("os.name"), System.getProperty("os.arch"),
				(runtime.totalMemory() - runtime.freeMemory()) >> 20, runtime.totalMemory() >> 20, runtime.maxMemory() >> 20, pid) + trace);
		try {
			Files.move(pending, marker, ATOMIC_MOVE, REPLACE_EXISTING);
		} catch (AtomicMoveNotSupportedException e) {
			Files.move(pending, marker, REPLACE_EXISTING);
		}
	}

	public static void cleanExit() {
		ClientSessionReport session = current;
		if (session != null) session.close();
	}

	private synchronized void close() {
		if (closed) return;
		closed = true;
		writer.shutdown();
		try (lock) {
			Files.deleteIfExists(marker);
			Files.deleteIfExists(pending);
		} catch (IOException e) {
			Maxful.LOG.warn("Could not clear Maxful session report", e);
		}
	}
}
