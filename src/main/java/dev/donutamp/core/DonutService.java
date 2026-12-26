package dev.donutamp.core;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Path;
import java.util.function.Consumer;

/** Owns the settings, queue and connections. The Minecraft layer only talks to this. */
public final class DonutService implements AutoCloseable {
	private final Path configFile;
	private final Consumer<String> log;
	public final AlertQueue queue = new AlertQueue();
	public final AlertController controller = new AlertController(queue);
	private volatile DonutConfig config;
	private WebhookServer webhook;
	private WebSocketSource websocket;
	private String webhookStatus = "off";
	private String websocketStatus = "off";

	public DonutService(Path configFile, Consumer<String> log) {
		this.configFile = configFile;
		this.log = log;
		this.config = DonutConfig.load(configFile, log);
	}

	public DonutConfig config() { return config; }

	public void save() {
		config.sanitize();
		config.save(configFile, log);
	}

	public void reload() {
		config = DonutConfig.load(configFile, log);
		connect();
	}

	public synchronized void connect() {
		disconnect();
		DonutConfig c = config;
		if (c.webhookEnabled) {
			try {
				webhook = new WebhookServer(c.webhookPort, c.webhookToken, this::receive);
				webhookStatus = "listening on http://127.0.0.1:" + webhook.port() + "/donation";
			} catch (IOException e) {
				webhookStatus = "FAILED: " + e.getMessage();
			}
			log.accept("Webhook " + webhookStatus);
		}
		if (c.websocketEnabled && !c.websocketUrl.isBlank()) {
			try {
				websocket = new WebSocketSource(c.websocketUrl, c.websocketToken, this::receive, log);
			} catch (IllegalArgumentException e) {
				websocketStatus = "FAILED: " + e.getMessage();
				log.accept("WebSocket " + websocketStatus);
			}
		}
	}

	/** Handles one JSON event from any connection. */
	public WebhookServer.Reply receive(String json) {
		Donation d;
		try {
			d = DonationParser.parse(json, config.baseCurrency);
		} catch (IllegalArgumentException e) {
			log.accept("Rejected an event: " + e.getMessage());
			return new WebhookServer.Reply(400, e.getMessage());
		}
		return switch (submit(d)) {
			case ACCEPTED -> new WebhookServer.Reply(200, "queued");
			case DUPLICATE -> new WebhookServer.Reply(200, "duplicate ignored");
			case FULL -> new WebhookServer.Reply(429, "queue full, send again later");
		};
	}

	public AlertQueue.Result submit(Donation d) {
		AlertQueue.Result result = queue.offer(d);
		log.accept((d.test() ? "TEST alert " : "Donation ") + result + ": " + d.username() + " " + d.formattedAmount()
				+ (d.id() == null ? "" : " (id " + DonationParser.cleanName(d.id()) + ")"));
		return result;
	}

	/** A test amount that lands in the requested tier with the current thresholds. */
	public BigDecimal testAmount(Tier tier) {
		DonutConfig c = config;
		double v = switch (tier) {
			case SMALL -> Math.max(0.01, c.mediumFrom * 0.4);
			case MEDIUM -> (c.mediumFrom + c.fullscreenFrom) / 2;
			case FULLSCREEN -> Math.min(1_000_000, c.fullscreenFrom * 2.5);
		};
		return BigDecimal.valueOf(v).setScale(2, RoundingMode.DOWN);
	}

	/** Always flagged as a test, so it can never be mistaken for a real donation. */
	public AlertQueue.Result test(String name, BigDecimal amount) {
		return submit(new Donation(null, DonationParser.cleanName(name), amount, config.baseCurrency, true));
	}

	public synchronized String status() {
		String ws = websocket != null ? websocket.status() : websocketStatus;
		return "Webhook: " + webhookStatus + "\nWebSocket: " + ws + "\nQueued alerts: " + queue.size();
	}

	private void disconnect() {
		if (webhook != null) webhook.close();
		if (websocket != null) websocket.close();
		webhook = null;
		websocket = null;
		webhookStatus = "off";
		websocketStatus = "off";
	}

	@Override
	public synchronized void close() { disconnect(); }
}
