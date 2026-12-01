package dev.maxful.client.control;

import dev.maxful.Maxful;
import dev.maxful.control.Command;
import dev.maxful.control.CommandParser;
import net.minecraft.client.Minecraft;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Dev-only remote control: line protocol on 127.0.0.1, one reply line per command.
 * Enabled only with {@code -Dmaxful.control=true}; port {@code -Dmaxful.controlPort} (default 25599).
 */
public final class ControlServer {
	public static final int DEFAULT_PORT = 25599;

	private ControlServer() {}

	public static void startIfEnabled() {
		if (!Boolean.getBoolean("maxful.control")) return;
		int port = Integer.getInteger("maxful.controlPort", DEFAULT_PORT);
		Thread t = new Thread(() -> serve(port), "Maxful Control");
		t.setDaemon(true);
		t.start();
	}

	private static void serve(int port) {
		try (ServerSocket ss = new ServerSocket(port, 4, InetAddress.getLoopbackAddress())) {
			Maxful.LOG.info("Maxful control channel on 127.0.0.1:{}", port);
			while (true) {
				Socket s = ss.accept();
				Thread h = new Thread(() -> handle(s), "Maxful Control Client");
				h.setDaemon(true);
				h.start();
			}
		} catch (Exception e) {
			Maxful.LOG.error("Control channel stopped", e);
		}
	}

	private static void handle(Socket s) {
		try (s; BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
			 PrintWriter out = new PrintWriter(s.getOutputStream(), true, StandardCharsets.UTF_8)) {
			String line;
			while ((line = in.readLine()) != null) {
				String reply;
				try {
					Command c = CommandParser.parse(line);
					CompletableFuture<String> f = new CompletableFuture<>();
					Minecraft.getInstance().execute(() -> {
						try { f.complete("ok " + ControlCommands.run(Minecraft.getInstance(), c)); }
						catch (Throwable t) { f.complete("err " + t.getMessage()); }
					});
					reply = f.get(10, TimeUnit.SECONDS);
				} catch (IllegalArgumentException e) {
					reply = "err " + e.getMessage();
				} catch (Exception e) {
					reply = "err " + e;
				}
				out.println(reply.replace('\n', ' '));
			}
		} catch (Exception ignored) {
			// client went away
		}
	}
}
