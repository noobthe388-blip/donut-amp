package dev.donutamp.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** Poppins Bold, pre-rendered to a texture atlas by tools/make_assets.py. */
final class BitmapFont {
	private record Glyph(int x, int y, int w, int h, float advance) { }

	static final BitmapFont SMALL = load("font_small");
	static final BitmapFont LARGE = load("font_large");

	private final String texture;
	private final int texWidth, texHeight, em, pad;
	private final Map<Integer, Glyph> glyphs = new HashMap<>();

	private BitmapFont(String name, BufferedReader in) throws IOException {
		texture = name;
		String[] head = in.readLine().split(" ");
		texWidth = Integer.parseInt(head[0]);
		texHeight = Integer.parseInt(head[1]);
		em = Integer.parseInt(head[2]);
		pad = Integer.parseInt(head[3]);
		for (String line; (line = in.readLine()) != null; ) {
			String[] p = line.split(" ");
			glyphs.put(Integer.parseInt(p[0]), new Glyph(Integer.parseInt(p[1]), Integer.parseInt(p[2]),
					Integer.parseInt(p[3]), Integer.parseInt(p[4]), Float.parseFloat(p[5])));
		}
	}

	private static BitmapFont load(String name) {
		try (InputStream s = BitmapFont.class.getResourceAsStream("/assets/donutamp/" + name + ".metrics")) {
			if (s == null) throw new IOException("missing font metrics " + name);
			return new BitmapFont(name, new BufferedReader(new InputStreamReader(s, StandardCharsets.UTF_8)));
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private boolean supports(String text) {
		return text.codePoints().allMatch(glyphs::containsKey);
	}

	float width(Canvas c, String text, float size) {
		if (!supports(text)) return c.fallbackWidth(text, size);
		float w = 0;
		for (int i = 0; i < text.length(); i++) w += glyphs.get((int) text.charAt(i)).advance;
		return w * size / em;
	}

	/** (x, y) is the top-left of the line; size is the font's em height. */
	void draw(Canvas c, String text, float x, float y, float size, int argb) {
		if (!supports(text)) {
			c.fallbackText(text, x, y + size * 0.2f, size, argb);
			return;
		}
		float s = size / em;
		c.push();
		c.translate(x, y);
		c.scale(s);
		float pen = 0;
		for (int i = 0; i < text.length(); i++) {
			Glyph g = glyphs.get((int) text.charAt(i));
			if (text.charAt(i) != ' ') {
				c.image(texture, texWidth, texHeight, g.x, g.y, g.w, g.h, Math.round(pen) - pad, -pad, g.w, g.h, argb);
			}
			pen += g.advance;
		}
		c.pop();
	}
}
