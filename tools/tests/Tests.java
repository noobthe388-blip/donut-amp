import dev.donutamp.core.*;
import dev.donutamp.core.Canvas;

import java.io.*;
import java.math.BigDecimal;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;

public class Tests {
	static int passed, failed;

	static void check(String name, boolean ok) {
		if (ok) passed++;
		else { failed++; System.out.println("FAIL: " + name); }
	}

	static boolean rejects(String json) {
		try { DonationParser.parse(json, "GBP"); return false; }
		catch (IllegalArgumentException e) { return true; }
	}

	static Donation gbp(String amount) {
		return DonationParser.parse("{\"username\":\"a\",\"amount\":\"" + amount + "\"}", "GBP");
	}

	public static void main(String[] args) throws Exception {
		parser();
		tiers();
		queueAndController();
		config();
		webhook();
		websocket();
		renderer();
		System.out.println(passed + " passed, " + failed + " failed");
		System.exit(failed == 0 ? 0 : 1);
	}

	static void parser() {
		Donation d = DonationParser.parse("{\"id\":\"1\",\"username\":\"Player123\",\"amount\":2,\"currency\":\"gbp\"}", "GBP");
		check("basic", d.username().equals("Player123") && d.formattedAmount().equals("£2.00") && !d.test());
		check("missing name", gbp("1").username().equals("a") && DonationParser.parse("{\"amount\":1}", "GBP").username().equals("Anonymous"));
		check("null name", DonationParser.parse("{\"username\":null,\"amount\":1}", "GBP").username().equals("Anonymous"));
		check("formatting codes stripped", DonationParser.cleanName("§4§lBad\n\u202Eguy").equals("Bad guy")
				|| DonationParser.cleanName("§4§lBad\n\u202Eguy").equals("Badguy"));
		check("long name cut", DonationParser.cleanName("x".repeat(500)).length() == 24);
		for (String bad : new String[] {null, "", "nope", "[]", "{}", "{\"amount\":-5}", "{\"amount\":0}", "{\"amount\":0.001}",
				"{\"amount\":\"NaN\"}", "{\"amount\":\"Infinity\"}", "{\"amount\":\"1e999999999\"}", "{\"amount\":\"1e-999999999\"}",
				"{\"amount\":1000001}", "{\"amount\":\"£5\"}", "{\"amount\":true}", "{\"amount\":5,\"currency\":\"POUNDS\"}",
				"{\"amount\":{}}", "{\"amount\":5" + " ".repeat(5000) + "}", "[".repeat(4000)}) {
			check("rejects " + (bad == null ? "null" : bad.substring(0, Math.min(30, bad.length()))), rejects(bad));
		}
		check("rounds down", gbp("4.999").amount().toPlainString().equals("4.99"));
		check("test flag", DonationParser.parse("{\"amount\":1,\"test\":true}", "GBP").test());
		check("odd test flag is test", DonationParser.parse("{\"amount\":1,\"test\":\"yes\"}", "GBP").test());
		check("false test flag", !DonationParser.parse("{\"amount\":1,\"test\":false}", "GBP").test());
	}

	static void tiers() {
		DonutConfig c = new DonutConfig();
		String[][] cases = {{"0.01", "SMALL"}, {"4.99", "SMALL"}, {"5", "MEDIUM"}, {"19.99", "MEDIUM"}, {"20", "FULLSCREEN"}, {"500", "FULLSCREEN"}};
		for (String[] t : cases) check("tier " + t[0], Tier.of(gbp(t[0]), c).name().equals(t[1]));
		c.fullscreenEnabled = false;
		check("fullscreen disabled", Tier.of(gbp("50"), c) == Tier.MEDIUM);
		c.fullscreenEnabled = true;
		Donation yen = DonationParser.parse("{\"amount\":5000,\"currency\":\"JPY\"}", "GBP");
		check("unknown currency stays small", Tier.of(yen, c) == Tier.SMALL && yen.formattedAmount().equals("5,000.00 JPY"));
		c.exchangeRates.put("JPY", 0.005);
		check("exchange rate", Tier.of(yen, c) == Tier.FULLSCREEN);
	}

	static void queueAndController() {
		AlertQueue q = new AlertQueue();
		Donation a = new Donation("x", "a", BigDecimal.ONE, "GBP", false);
		check("accept", q.offer(a) == AlertQueue.Result.ACCEPTED);
		check("duplicate", q.offer(a) == AlertQueue.Result.DUPLICATE);
		check("test id does not block real", q.offer(new Donation("y", "a", BigDecimal.ONE, "GBP", true)) == AlertQueue.Result.ACCEPTED
				&& q.offer(new Donation("y", "a", BigDecimal.ONE, "GBP", false)) == AlertQueue.Result.ACCEPTED);
		q.clear();
		int full = 0;
		for (int i = 0; i < 1000; i++) {
			if (q.offer(new Donation(null, "n" + i, BigDecimal.ONE, "GBP", false)) == AlertQueue.Result.FULL) full++;
		}
		check("bounded", q.size() == AlertQueue.CAPACITY && full == 1000 - AlertQueue.CAPACITY);
		check("rejected id can be retried", q.offer(new Donation("z", "a", BigDecimal.ONE, "GBP", false)) == AlertQueue.Result.FULL);
		q.poll();
		check("retry works", q.offer(new Donation("z", "a", BigDecimal.ONE, "GBP", false)) == AlertQueue.Result.ACCEPTED);

		q.clear();
		for (String n : new String[] {"one", "two", "three"}) q.offer(new Donation(null, n, BigDecimal.ONE, "GBP", false));
		AlertController ctl = new AlertController(q);
		List<String> started = new ArrayList<>();
		DonutConfig cfg = new DonutConfig();
		ctl.advance(100, cfg, x -> started.add(x.donation.username()));
		ctl.advance(100, cfg, x -> started.add(x.donation.username()));
		check("lag spike does not skip", ctl.active() != null && ctl.active().age() <= 0.1001 && started.size() == 1);
		int frames = 0;
		while (started.size() < 3 && frames < 2000) { ctl.advance(1 / 60.0, cfg, x -> started.add(x.donation.username())); frames++; }
		check("in order, one at a time", started.equals(List.of("one", "two", "three")));
		check("each lasts about 5s", Math.abs(frames / 60.0 - 2 * 5.35) < 0.5);
		ctl.skip();
		check("skip", ctl.active() == null);
	}

	static void config() throws IOException {
		Path dir = Files.createTempDirectory("donut");
		Path file = dir.resolve("donutamp.json");
		List<String> log = new ArrayList<>();
		DonutConfig c = DonutConfig.load(file, log::add);
		check("defaults written", Files.exists(file) && c.webhookToken.length() == 32 && c.mediumFrom == 5 && c.fullscreenFrom == 20);
		check("token stable", DonutConfig.load(file, log::add).webhookToken.equals(c.webhookToken));
		Files.writeString(file, "{\"mediumFrom\": 30, \"fullscreenFrom\": 10, \"volume\": 9, \"webhookPort\": 1, \"animation\": \"WAT\"}");
		c = DonutConfig.load(file, log::add);
		check("clamped", c.fullscreenFrom >= c.mediumFrom && c.volume == 1 && c.webhookPort == 8787 && c.animation == DonutConfig.Animation.FULL);
		Files.writeString(file, "{ broken");
		c = DonutConfig.load(file, log::add);
		check("broken file kept as backup", c.mediumFrom == 5 && Files.readString(dir.resolve("donutamp.json.bak")).equals("{ broken"));
		DonutService s = new DonutService(file, log::add);
		for (Tier t : Tier.values()) {
			check("test amount lands in " + t, Tier.of(new Donation(null, "t", s.testAmount(t), "GBP", true), s.config()) == t);
		}
		s.test("me", BigDecimal.TEN);
		check("service tests are flagged", s.queue.poll().test());
	}

	static int post(int port, String token, String body, String... extra) throws Exception {
		var b = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/donation"))
				.POST(HttpRequest.BodyPublishers.ofString(body));
		if (token != null) b.header("X-DonutAMP-Token", token);
		for (int i = 0; i < extra.length; i += 2) b.header(extra[i], extra[i + 1]);
		return HttpClient.newBuilder().proxy(HttpClient.Builder.NO_PROXY).build()
				.send(b.build(), HttpResponse.BodyHandlers.ofString()).statusCode();
	}

	static void webhook() throws Exception {
		AlertQueue q = new AlertQueue();
		try (WebhookServer server = new WebhookServer(0, "secret-token", json -> {
			q.offer(DonationParser.parse(json, "GBP"));
			return new WebhookServer.Reply(200, "queued");
		})) {
			int p = server.port();
			String ok = "{\"username\":\"Zoë\",\"amount\":3}";
			check("webhook accepts", post(p, "secret-token", ok) == 200 && q.poll().username().equals("Zoë"));
			check("bearer", post(p, null, ok, "Authorization", "Bearer secret-token") == 200);
			check("no token", post(p, null, ok) == 401);
			check("wrong token", post(p, "guess", ok) == 401);
			check("browser blocked", post(p, "secret-token", ok, "Origin", "https://evil.example") == 403);
			check("too big", post(p, "secret-token", "x".repeat(5000)) == 413);
			check("bad data gives 400", post(p, "secret-token", "{\"amount\":-1}") == 400);
			q.clear();
			ExecutorService pool = Executors.newFixedThreadPool(8);
			List<Future<Integer>> results = new ArrayList<>();
			for (int i = 0; i < 60; i++) results.add(pool.submit(() -> post(p, "secret-token", ok)));
			int good = 0;
			for (var r : results) if (r.get(20, TimeUnit.SECONDS) == 200) good++;
			pool.shutdown();
			check("60 simultaneous (" + good + ")", good == 60 && q.size() == 60);
		}
	}

	static void frame(OutputStream out, int opcode, boolean fin, String text) throws IOException {
		byte[] b = text.getBytes(StandardCharsets.UTF_8);
		out.write((fin ? 0x80 : 0) | opcode);
		if (b.length < 126) out.write(b.length);
		else { out.write(126); out.write(b.length >> 8); out.write(b.length & 255); }
		out.write(b);
		out.flush();
	}

	static Socket upgrade(ServerSocket server) throws Exception {
		Socket s = server.accept();
		var in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.US_ASCII));
		String key = null, auth = null;
		for (String line; !(line = in.readLine()).isEmpty(); ) {
			if (line.toLowerCase().startsWith("sec-websocket-key:")) key = line.substring(18).trim();
			if (line.toLowerCase().startsWith("authorization:")) auth = line.substring(14).trim();
		}
		check("websocket sends token", "Bearer ws-secret".equals(auth));
		String accept = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1")
				.digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes(StandardCharsets.US_ASCII)));
		s.getOutputStream().write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n"
				+ "Sec-WebSocket-Accept: " + accept + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
		return s;
	}

	static void websocket() throws Exception {
		BlockingQueue<String> got = new LinkedBlockingQueue<>();
		try (ServerSocket server = new ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))) {
			server.setSoTimeout(15000);
			try (WebSocketSource source = new WebSocketSource("ws://127.0.0.1:" + server.getLocalPort(), "ws-secret", got::add, m -> { })) {
				Socket s = upgrade(server);
				frame(s.getOutputStream(), 1, true, "first");
				check("ws message", "first".equals(got.poll(5, TimeUnit.SECONDS)));
				frame(s.getOutputStream(), 1, false, "frag");
				frame(s.getOutputStream(), 0, true, "mented");
				check("ws fragments", "fragmented".equals(got.poll(5, TimeUnit.SECONDS)));
				frame(s.getOutputStream(), 1, true, "y".repeat(10000));
				frame(s.getOutputStream(), 1, true, "after");
				check("ws oversize ignored", "after".equals(got.poll(5, TimeUnit.SECONDS)));
				s.close();
				Socket again = upgrade(server);
				frame(again.getOutputStream(), 1, true, "back");
				check("ws reconnects", "back".equals(got.poll(5, TimeUnit.SECONDS)));
				again.close();
			}
		}
		boolean refused = false;
		try { new WebSocketSource("ws://example.com/x", "", got::add, m -> { }).close(); }
		catch (IllegalArgumentException e) { refused = true; }
		check("plain ws to remote host refused", refused);
	}

	/** Counts draw calls and catches NaNs or unbalanced transforms. */
	static final class Probe implements Canvas {
		int w, h, calls, depth, bad;
		Set<String> textures = new HashSet<>();
		void see(float... v) { for (float f : v) if (!Float.isFinite(f)) bad++; }
		public int width() { return w; }
		public int height() { return h; }
		public void fill(float x, float y, float fw, float fh, int c) { calls++; see(x, y, fw, fh); }
		public void image(String t, int tw, int th, int u, int v, int rw, int rh, float x, float y, float iw, float ih, int c) {
			calls++; textures.add(t); see(x, y, iw, ih);
			if (u < 0 || v < 0 || u + rw > tw || v + rh > th) bad++;
		}
		public void push() { depth++; }
		public void pop() { depth--; }
		public void translate(float x, float y) { see(x, y); }
		public void scale(float s) { see(s); }
		public void rotate(float r) { see(r); }
		public void fallbackText(String t, float x, float y, float s, int c) { calls++; see(x, y, s); }
		public float fallbackWidth(String t, float s) { return t.length() * s; }
	}

	static void renderer() {
		Probe p = new Probe();
		int worst = 0;
		long start = System.nanoTime();
		int frames = 0;
		for (int[] size : new int[][] {{320, 240}, {480, 270}, {640, 360}, {1920, 1080}, {860, 360}}) {
			for (DonutConfig.Animation anim : DonutConfig.Animation.values()) {
				DonutConfig cfg = new DonutConfig();
				cfg.animation = anim;
				for (Tier tier : Tier.values()) {
					var a = new AlertController.Active(new Donation(null, "名前 Player", BigDecimal.TEN, "GBP", frames % 2 == 0), tier, 9);
					for (double age = 0; age <= 9.0; age += 1 / 30.0) {
						a.setAge(age);
						p.w = size[0]; p.h = size[1]; p.calls = 0;
						AlertRenderer.draw(p, a, cfg, 0, "K");
						worst = Math.max(worst, p.calls);
						frames++;
					}
				}
			}
		}
		double ms = (System.nanoTime() - start) / 1e6 / frames;
		check("no NaN or bad texture region", p.bad == 0);
		check("transforms balanced", p.depth == 0);
		check("draw calls bounded (" + worst + ")", worst < 800);
		for (String t : p.textures) check("texture exists " + t, Tests.class.getResource("/assets/donutamp/textures/gui/" + t + ".png") != null);
		System.out.printf("renderer: %d frames, worst %d draw calls, %.3f ms average layout time%n", frames, worst, ms);
	}
}
