package dev.donutamp.core;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

/**
 * A very small HTTP endpoint: POST /donation on 127.0.0.1 only, with a secret token.
 * Written on ServerSocket so it needs nothing outside java.base.
 */
public final class WebhookServer implements AutoCloseable {
	/** An HTTP status and a short message. */
	public record Reply(int status, String message) { }

	private static final int MAX_HEADER = 8192;

	private final ServerSocket socket;
	private final ThreadPoolExecutor workers;
	private final byte[] token;
	private final Function<String, Reply> handler;

	public WebhookServer(int port, String token, Function<String, Reply> handler) throws IOException {
		this.token = token.getBytes(StandardCharsets.UTF_8);
		this.handler = handler;
		socket = new ServerSocket();
		socket.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), port));
		ThreadFactory daemon = r -> {
			Thread t = new Thread(r, "DonutAMP-webhook");
			t.setDaemon(true);
			return t;
		};
		workers = new ThreadPoolExecutor(2, 2, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(64), daemon);
		daemon.newThread(this::acceptLoop).start();
	}

	public int port() { return socket.getLocalPort(); }

	private void acceptLoop() {
		while (!socket.isClosed()) {
			try {
				Socket client = socket.accept();
				try {
					workers.execute(() -> serve(client));
				} catch (java.util.concurrent.RejectedExecutionException busy) {
					client.close();
				}
			} catch (IOException e) {
				if (socket.isClosed()) return;
			}
		}
	}

	private void serve(Socket client) {
		try (client) {
			client.setSoTimeout(3000);
			Reply reply;
			try {
				reply = handle(new BufferedInputStream(client.getInputStream()));
			} catch (IOException e) {
				return;
			} catch (RuntimeException e) {
				reply = new Reply(400, "bad request");
			}
			byte[] body = (reply.message() + "\n").getBytes(StandardCharsets.UTF_8);
			String head = "HTTP/1.1 " + reply.status() + " " + (reply.status() < 300 ? "OK" : "Error")
					+ "\r\nContent-Type: text/plain; charset=utf-8\r\nContent-Length: " + body.length
					+ "\r\nConnection: close\r\n\r\n";
			client.getOutputStream().write(head.getBytes(StandardCharsets.US_ASCII));
			client.getOutputStream().write(body);
			client.getOutputStream().flush();
		} catch (IOException ignored) {
			// the sender went away
		}
	}

	private Reply handle(InputStream in) throws IOException {
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
		ByteArrayOutputStream head = new ByteArrayOutputStream();
		int state = 0;
		while (state < 4) {
			int b = in.read();
			if (b < 0 || head.size() > MAX_HEADER || System.nanoTime() > deadline) return new Reply(400, "bad request");
			head.write(b);
			state = b == "\r\n\r\n".charAt(state) ? state + 1 : (b == '\r' ? 1 : 0);
		}
		String[] lines = head.toString(StandardCharsets.ISO_8859_1).split("\r\n");
		String[] request = lines[0].split(" ");
		Map<String, String> headers = new HashMap<>();
		for (int i = 1; i < lines.length; i++) {
			int colon = lines[i].indexOf(':');
			if (colon > 0) headers.put(lines[i].substring(0, colon).trim().toLowerCase(Locale.ROOT), lines[i].substring(colon + 1).trim());
		}
		int length;
		try {
			length = Integer.parseInt(headers.getOrDefault("content-length", "0"));
		} catch (NumberFormatException e) {
			return new Reply(400, "bad Content-Length");
		}
		if (length < 0 || length > DonationParser.MAX_JSON_LENGTH) return new Reply(413, "body too large");
		byte[] body = in.readNBytes(length);
		if (request.length < 2 || !request[1].equals("/donation")) return new Reply(404, "use POST /donation");
		if (!request[0].equals("POST")) return new Reply(405, "use POST /donation");
		// Browsers always send Origin on cross-site POSTs; a web page must not be able to fake a donation.
		if (headers.containsKey("origin")) return new Reply(403, "browser requests are not allowed");
		String given = headers.getOrDefault("x-donutamp-token", "");
		String auth = headers.getOrDefault("authorization", "");
		if (auth.startsWith("Bearer ")) given = auth.substring(7).trim();
		if (!MessageDigest.isEqual(token, given.getBytes(StandardCharsets.UTF_8))) return new Reply(401, "wrong or missing token");
		if (body.length != length) return new Reply(400, "incomplete body");
		return handler.apply(new String(body, StandardCharsets.UTF_8));
	}

	@Override
	public void close() {
		try {
			socket.close();
		} catch (IOException ignored) {
			// already closed
		}
		workers.shutdownNow();
	}
}
