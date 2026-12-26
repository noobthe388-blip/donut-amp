package dev.donutamp.core;

import java.util.Locale;

/**
 * Draws the active alert. Everything is a function of the alert's age, so there is no particle state,
 * nothing accumulates between alerts and the cost per frame is fixed.
 */
public final class AlertRenderer {
	private static final int CHOCOLATE = 0xFF33180F;
	private static final int COCOA = 0xFF5A2E1B;
	private static final int CREAM = 0xFFFFF3DC;
	private static final int PINK = 0xFFFF5FA2;
	private static final int ORANGE = 0xFFFF9A2E;
	private static final int YELLOW = 0xFFFFD25A;
	private static final int[] CONFETTI = {PINK, ORANGE, CREAM, YELLOW, 0xFFE0427F};

	private AlertRenderer() { }

	/**
	 * @param topInset  extra space above the small alert, used to avoid status effect icons
	 * @param skipKey   name of the skip key shown on full-screen alerts
	 */
	public static void draw(Canvas c, AlertController.Active a, DonutConfig cfg, int topInset, String skipKey) {
		float t = (float) a.age();
		float left = (float) (a.duration - a.age());
		switch (a.tier) {
			case SMALL -> small(c, a.donation, cfg, t, left, (float) a.duration, topInset);
			case MEDIUM -> medium(c, a.donation, cfg, t, left, (float) a.duration);
			case FULLSCREEN -> fullscreen(c, a.donation, cfg, t, left, skipKey);
		}
	}

	// ---- small: top right ----------------------------------------------------

	private static void small(Canvas c, Donation d, DonutConfig cfg, float t, float left, float duration, int topInset) {
		boolean full = cfg.animation == DonutConfig.Animation.FULL;
		float speed = (float) cfg.animationSpeed;
		float k = clamp(c.height() / 360f, 0.75f, 1.25f);
		String title = d.test() ? "TEST DONATION" : "NEW DONATION!";
		String line = d.username() + " donated " + d.formattedAmount() + "!";
		float w = clamp(BitmapFont.SMALL.width(c, line, 9.5f) + 52, 158, 210);
		float h = 38;
		float in = easeOut(t * speed / 0.45f);
		float out = easeOut(left * speed / 0.35f);
		float show = Math.min(in, out);

		c.push();
		c.translate(c.width() - (w * k + 6) * (full ? show : 1), topInset + 6);
		c.scale(k);
		float alpha = full ? 1 : show;
		card(c, w, h, 8, alpha, d.test());
		float bob = full ? (float) Math.sin(t * 3) * 0.12f : 0;
		float pop = full ? easeBack((t * speed - 0.15f) / 0.45f) : 1;
		donut(c, "donut_small", 128, 20, 19, 28 * pop, (full ? t * 0.9f * speed : 0) + bob, alpha);
		BitmapFont.SMALL.draw(c, title, 39, 5.5f, 8.5f, fade(d.test() ? YELLOW : PINK, alpha));
		fitted(c, BitmapFont.SMALL, line, 39, 18, 9.5f, w - 45, fade(CREAM, alpha), false);
		timer(c, 8, h - 3.5f, w - 16, 1.5f, clamp(left / duration, 0, 1), fade(ORANGE, alpha));
		c.pop();
	}

	// ---- medium: top centre --------------------------------------------------

	private static void medium(Canvas c, Donation d, DonutConfig cfg, float t, float left, float duration) {
		boolean full = cfg.animation == DonutConfig.Animation.FULL;
		float speed = (float) cfg.animationSpeed;
		float k = clamp(c.height() / 360f, 0.75f, 1.35f);
		float w = 280, h = 70;
		float in = full ? easeBack(t * speed / 0.55f) : easeOut(t * speed / 0.55f);
		float out = easeOut(left * speed / 0.35f);
		float alpha = Math.min(out, full ? 1 : clamp(in, 0, 1));
		float y = full ? -h - 20 + (h + 20 + 20) * in - (1 - out) * (h + 40) : 20;

		c.push();
		c.translate(c.width() / 2f - w * k / 2, y * k);
		c.scale(k);
		if (full) {
			sprite(c, "glow", 256, 256, w / 2, h / 2, w * 1.35f, h * 2.6f, 0, fade(PINK, 0.35f * alpha));
		}
		card(c, w, h, 11, alpha, d.test());
		drip(c, 9, 0, w - 18, 13, t, fade(PINK, alpha));
		float wob = full ? (float) Math.sin(t * 5) * 0.14f : 0;
		if (full) burst(c, 36, 37, t - 0.35f, 26, 1.1f, alpha);
		donut(c, "donut", 512, 36, 37, 54 * (full ? easeBack((t * speed - 0.2f) / 0.5f) : 1), wob, alpha);
		String title = d.test() ? "TEST DONATION" : "SWEET DONATION!";
		fitted(c, BitmapFont.SMALL, title, 70, 16, 11, w - 80, fade(d.test() ? YELLOW : ORANGE, alpha), false);
		fitted(c, BitmapFont.LARGE, d.username(), 70, 30, 19, w - 80, fade(CREAM, alpha), false);
		fitted(c, BitmapFont.SMALL, "donated " + d.formattedAmount() + "!", 70, 52, 11.5f, w - 80, fade(PINK, alpha), false);
		timer(c, 12, h - 4, w - 24, 2, clamp(left / duration, 0, 1), fade(ORANGE, alpha));
		c.pop();
	}

	// ---- full screen ---------------------------------------------------------

	private static void fullscreen(Canvas c, Donation d, DonutConfig cfg, float t, float left, String skipKey) {
		boolean full = cfg.animation == DonutConfig.Animation.FULL;
		float speed = (float) cfg.animationSpeed;
		float W = c.width(), H = c.height();
		float k = Math.min(W / 640f, H / 360f);
		float alpha = Math.min(easeOut(t * speed / 0.3f), easeOut(left * speed / 0.5f));
		float cx = W / 2, cy = H / 2;
		float diag = (float) Math.hypot(W, H);

		c.fill(0, 0, W, H, fade(CHOCOLATE, (float) cfg.fullscreenOpacity * alpha));
		sprite(c, "rays", 512, 512, cx, cy - 45 * k, diag * 2, diag * 2, full ? t * 0.22f * speed : 0, fade(ORANGE, 0.30f * alpha));
		sprite(c, "glow", 256, 256, cx, cy - 45 * k, 520 * k, 520 * k, 0, fade(PINK, 0.65f * alpha));
		if (full) rain(c, t, W, H, k, alpha);

		float impact = t - 0.55f / speed;
		c.push();
		if (full && cfg.screenShake && impact > 0 && impact < 0.6f) {
			float m = (1 - impact / 0.6f) * 7 * k;
			c.translate((float) Math.sin(impact * 91) * m, (float) Math.cos(impact * 73) * m);
		}

		// centred 640 x 360 design space
		c.translate(cx - 320 * k, cy - 180 * k);
		c.scale(k);

		float dp = clamp(t * speed / 0.55f, 0, 1);
		float donutY = full ? -110 + 242 * dp * dp : 132;
		float squash = full && impact > 0 ? (float) (Math.exp(-impact * 6) * Math.sin(impact * 22)) * 22 : 0;
		float pulse = full ? (float) Math.sin(t * 4) * 3 : 0;
		if (full && impact > 0 && impact < 0.7f) {
			float r = 150 + impact * 700;
			sprite(c, "glow", 256, 256, 320, 132, r, r, 0, fade(CREAM, 0.55f * (1 - impact / 0.7f) * alpha));
		}
		float spin = full ? t * 0.7f * speed : 0;
		donut(c, "donut", 512, 320, donutY, 160 + squash + pulse, spin, alpha);
		if (full) {
			// little donuts orbiting the big one
			for (int i = 0; i < 6; i++) {
				float ang = t * 0.9f + i * 6.2832f / 6;
				float grow = easeBack((t * speed - 0.75f - i * 0.06f) / 0.4f);
				donut(c, "donut_small", 128, 320 + (float) Math.cos(ang) * 215, 132 + (float) Math.sin(ang) * 58,
						34 * grow, -t * 2 + i, alpha);
			}
			burst(c, 320, 132, impact, 90, 3.2f, alpha);
		}

		String title = d.test() ? "TEST ALERT" : "MEGA DONATION!";
		float tp = full ? easeBack((t * speed - 0.45f) / 0.4f) : 1;
		slam(c, title, 320, 40, 34, 590, tp, fade(d.test() ? YELLOW : ORANGE, alpha));

		float np = full ? easeBack((t * speed - 0.7f) / 0.4f) : 1;
		slam(c, d.username().toUpperCase(Locale.ROOT), 320, 250, 58, 600, np, fade(CREAM, alpha));

		float ap = full ? easeBack((t * speed - 1.0f) / 0.4f) : 1;
		if (ap > 0) {
			String amount = "DONATED " + d.formattedAmount() + "!";
			float size = 33;
			float tw = Math.min(BitmapFont.LARGE.width(c, amount, size), 540);
			float pw = (tw + 44) * ap, ph = 46 * ap;
			roundRect(c, 320 - pw / 2 - 3, 308 - ph / 2 - 3, pw + 6, ph + 6, ph / 2 + 3, fade(CREAM, alpha));
			roundRect(c, 320 - pw / 2, 308 - ph / 2, pw, ph, ph / 2, fade(0xFFD92F78, alpha));
			slam(c, amount, 320, 308, size, 540, ap, fade(0xFFFFFFFF, alpha));
		}
		if (d.test()) {
			centred(c, BitmapFont.SMALL, "Not a real donation  •  press " + skipKey + " to skip", 320, 340, 11, fade(YELLOW, alpha));
		} else {
			centred(c, BitmapFont.SMALL, "Press " + skipKey + " to skip", 320, 343, 8, fade(CREAM, 0.6f * alpha));
		}
		c.pop();

		drip(c, 0, full ? -70 * k * (1 - easeOut(t * speed / 0.6f)) : 0, W, 26 * k, t, fade(PINK, alpha));
		if (full && cfg.screenFlash && impact > 0 && impact < 0.25f) {
			c.fill(0, 0, W, H, fade(CREAM, 0.45f * (1 - impact / 0.25f)));
		}
	}

	// ---- building blocks -----------------------------------------------------

	private static void card(Canvas c, float w, float h, float r, float alpha, boolean test) {
		roundRect(c, 1.5f, 2.5f, w, h, r, fade(0x70000000, alpha));
		roundRect(c, -1.5f, -1.5f, w + 3, h + 3, r + 1.5f, fade(test ? YELLOW : CREAM, alpha));
		roundRect(c, 0, 0, w, h, r, fade(CHOCOLATE, alpha));
		roundRect(c, 2, 2, w - 4, h - 4, r - 2, fade(COCOA, 0.55f * alpha));
	}

	/** Non-overlapping pieces, so translucent colours stay even. */
	private static void roundRect(Canvas c, float x, float y, float w, float h, float r, int argb) {
		r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
		c.fill(x + r, y, w - 2 * r, h, argb);
		c.fill(x, y + r, r, h - 2 * r, argb);
		c.fill(x + w - r, y + r, r, h - 2 * r, argb);
		c.image("circle", 64, 64, 0, 0, 32, 32, x, y, r, r, argb);
		c.image("circle", 64, 64, 32, 0, 32, 32, x + w - r, y, r, r, argb);
		c.image("circle", 64, 64, 0, 32, 32, 32, x, y + h - r, r, r, argb);
		c.image("circle", 64, 64, 32, 32, 32, 32, x + w - r, y + h - r, r, r, argb);
	}

	private static void timer(Canvas c, float x, float y, float w, float h, float fraction, int argb) {
		c.fill(x, y, w * fraction, h, argb);
	}

	private static void drip(Canvas c, float x, float y, float width, float height, float t, int argb) {
		float tile = height * 4;
		for (float dx = 0; dx < width - 0.01f; dx += tile) {
			float part = Math.min(tile, width - dx);
			c.image("drip", 512, 128, 0, 0, Math.max(1, Math.round(512 * part / tile)), 128, x + dx, y, part, height, argb);
		}
	}

	private static void sprite(Canvas c, String tex, int tw, int th, float x, float y, float w, float h, float rot, int argb) {
		if (w <= 0 || h <= 0 || (argb >>> 24) == 0) return;
		c.push();
		c.translate(x, y);
		if (rot != 0) c.rotate(rot);
		c.image(tex, tw, th, 0, 0, tw, th, -w / 2, -h / 2, w, h, argb);
		c.pop();
	}

	private static void donut(Canvas c, String tex, int px, float x, float y, float size, float rot, float alpha) {
		sprite(c, tex, px, px, x, y, size, size, rot, fade(0xFFFFFFFF, alpha));
	}

	/** Sprinkles flying outwards from a point, falling under gravity. */
	private static void burst(Canvas c, float x, float y, float t, int count, float life, float alpha) {
		if (t <= 0 || t >= life) return;
		float fadeOut = clamp((life - t) / (life * 0.4f), 0, 1) * alpha;
		float force = life > 2 ? 1 : 0.45f;
		for (int i = 0; i < count; i++) {
			float ang = hash(i, 1) * 6.2832f;
			float speed = (90 + 270 * hash(i, 2)) * force;
			float travel = (float) (1 - Math.exp(-t * 2.2)) / 2.2f;
			float px = x + (float) Math.cos(ang) * speed * travel * 2.2f;
			float py = y + (float) Math.sin(ang) * speed * travel * 1.6f + 70 * force * t * t;
			float size = (7 + 7 * hash(i, 3)) * (life > 2 ? 1 : 0.6f);
			sprite(c, "sprinkle", 64, 24, px, py, size, size * 0.38f, ang + t * (hash(i, 4) - 0.5f) * 12,
					fade(CONFETTI[i % CONFETTI.length], fadeOut));
		}
	}

	/** Background sprinkle rain across the whole screen. */
	private static void rain(Canvas c, float t, float w, float h, float k, float alpha) {
		for (int i = 0; i < 110; i++) {
			float speed = (0.16f + 0.3f * hash(i, 6));
			float y = ((hash(i, 7) + t * speed) % 1f) * (h + 40 * k) - 20 * k;
			float x = hash(i, 8) * w + (float) Math.sin(t * 2 + i) * 6 * k;
			float size = (6 + 9 * hash(i, 9)) * k;
			sprite(c, "sprinkle", 64, 24, x, y, size, size * 0.38f, i + t * (hash(i, 10) - 0.5f) * 7,
					fade(CONFETTI[i % CONFETTI.length], 0.85f * alpha));
		}
	}

	/** Centred headline that scales down into place, with a chocolate drop shadow. */
	private static void slam(Canvas c, String text, float x, float y, float size, float maxWidth, float p, int argb) {
		if (p <= 0) return;
		float width = BitmapFont.LARGE.width(c, text, size);
		if (width > maxWidth) {
			size *= maxWidth / width;
			width = maxWidth;
		}
		float scale = 1 + (1 - p) * 0.9f;
		c.push();
		c.translate(x, y);
		c.scale(scale);
		int shadow = fade(0xFF1C0B06, (argb >>> 24) / 255f * clamp(p, 0, 1));
		int colour = fade(argb, clamp(p, 0, 1));
		float off = size * 0.075f;
		BitmapFont.LARGE.draw(c, text, -width / 2 + off, -size * 0.72f + off, size, shadow);
		BitmapFont.LARGE.draw(c, text, -width / 2, -size * 0.72f, size, colour);
		c.pop();
	}

	private static void centred(Canvas c, BitmapFont font, String text, float x, float y, float size, int argb) {
		font.draw(c, text, x - font.width(c, text, size) / 2, y, size, argb);
	}

	private static void fitted(Canvas c, BitmapFont font, String text, float x, float y, float size, float maxWidth,
			int argb, boolean centre) {
		float width = font.width(c, text, size);
		if (width > maxWidth) {
			float shrunk = size * maxWidth / width;
			y += (size - shrunk) * 0.6f;
			size = shrunk;
			width = maxWidth;
		}
		font.draw(c, text, centre ? x - width / 2 : x, y, size, argb);
	}

	static int fade(int argb, float alpha) {
		int a = Math.round((argb >>> 24) * clamp(alpha, 0, 1));
		return (a << 24) | (argb & 0xFFFFFF);
	}

	private static float clamp(float v, float min, float max) {
		return Math.max(min, Math.min(max, v));
	}

	private static float easeOut(float p) {
		p = 1 - clamp(p, 0, 1);
		return 1 - p * p * p;
	}

	private static float easeBack(float p) {
		p = clamp(p, 0, 1) - 1;
		return 1 + p * p * (2.70158f * p + 1.70158f);
	}

	private static float hash(int i, int salt) {
		int h = i * 374761393 + salt * 668265263;
		h = (h ^ (h >>> 13)) * 1274126177;
		return ((h ^ (h >>> 16)) & 0x7FFFFFFF) / (float) Integer.MAX_VALUE;
	}
}
