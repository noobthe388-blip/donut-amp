package dev.donutamp.core;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Connects to a WebSocket that sends one donation JSON object per text message, and reconnects if it drops. */
public final class WebSocketSource implements AutoCloseable {
	private final URI uri;
	private final String token;
	private final Consumer<String> onMessage;
	private final Consumer<String> log;
	private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
	private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(r -> {
		Thread t = new Thread(r, "DonutAMP-websocket");
		t.setDaemon(true);
		return t;
	});
	private volatile WebSocket socket;
	private volatile boolean closed;
	private volatile String status = "connecting";
	private int delay = 1;

	public WebSocketSource(String url, String token, Consumer<String> onMessage, Consumer<String> log) {
		this.uri = URI.create(url.trim());
		String scheme = String.valueOf(uri.getScheme()).toLowerCase(java.util.Locale.ROOT);
		String host = String.valueOf(uri.getHost());
		boolean local = host.equals("127.0.0.1") || host.equals("localhost") || host.equals("[::1]");
		if (!scheme.equals("wss") && !(scheme.equals("ws") && local)) {
			throw new IllegalArgumentException("use a wss:// address (ws:// is only allowed for localhost)");
		}
		this.token = token;
		this.onMessage = onMessage;
		this.log = log;
		timer.execute(this::connect);
	}

	public String status() { return status; }

	private void connect() {
		if (closed) return;
		WebSocket.Builder builder = http.newWebSocketBuilder();
		if (!token.isBlank()) builder.header("Authorization", "Bearer " + token);
		builder.buildAsync(uri, new Listener()).whenComplete((ws, error) -> {
			if (error != null) retry("could not connect");
			else if (closed) ws.abort();
			else socket = ws;
		});
	}

	private void retry(String why) {
		if (closed) return;
		status = why + ", retrying in " + delay + "s";
		log.accept("WebSocket " + status);
		try {
			timer.schedule(this::connect, delay, TimeUnit.SECONDS);
		} catch (java.util.concurrent.RejectedExecutionException shuttingDown) {
			return;
		}
		delay = Math.min(60, delay * 2);
	}

	private final class Listener implements WebSocket.Listener {
		private final StringBuilder buffer = new StringBuilder();
		private boolean tooLong;

		@Override
		public void onOpen(WebSocket ws) {
			status = "connected";
			delay = 1;
			log.accept("WebSocket connected to " + uri.getHost());
			ws.request(1);
		}

		@Override
		public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
			if (!tooLong && buffer.length() + data.length() <= DonationParser.MAX_JSON_LENGTH) buffer.append(data);
			else tooLong = true;
			if (last) {
				if (tooLong) log.accept("Ignored an oversized WebSocket message");
				else {
					try {
						onMessage.accept(buffer.toString());
					} catch (RuntimeException e) {
						log.accept("Could not handle a WebSocket message: " + e);
					}
				}
				buffer.setLength(0);
				tooLong = false;
			}
			ws.request(1);
			return null;
		}

		@Override
		public CompletionStage<?> onClose(WebSocket ws, int code, String reason) {
			retry("closed (" + code + ")");
			return null;
		}

		@Override
		public void onError(WebSocket ws, Throwable error) {
			retry("connection lost");
		}
	}

	@Override
	public void close() {
		closed = true;
		status = "off";
		timer.shutdownNow();
		WebSocket ws = socket;
		if (ws != null) ws.abort();
	}
}
