import dev.donutamp.core.*;
import dev.donutamp.core.Canvas;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.*;

/** Renders alerts to PNG frames without Minecraft. Usage: Preview background.png outDir */
public class Preview {
	static final class Java2D implements Canvas {
		final Graphics2D g;
		final int w, h;
		final Deque<AffineTransform> stack = new ArrayDeque<>();
		static final Map<String, BufferedImage> cache = new HashMap<>();

		Java2D(Graphics2D g, int w, int h) { this.g = g; this.w = w; this.h = h; }

		public int width() { return w; }
		public int height() { return h; }

		public void fill(float x, float y, float fw, float fh, int argb) {
			if (fw <= 0 || fh <= 0) return;
			g.setColor(new Color(argb, true));
			g.fill(new java.awt.geom.Rectangle2D.Float(x, y, fw, fh));
		}

		public void image(String name, int tw, int th, int u, int v, int rw, int rh, float x, float y, float iw, float ih, int argb) {
			if (iw <= 0 || ih <= 0 || argb >>> 24 == 0) return;
			String key = name + u + "," + v + "," + rw + "," + rh + "," + argb;
			BufferedImage part = cache.get(key);
			if (part == null) {
				try {
					BufferedImage src = cache.get(name);
					if (src == null) {
						src = ImageIO.read(Preview.class.getResourceAsStream("/assets/donutamp/textures/gui/" + name + ".png"));
						if (src.getWidth() != tw || src.getHeight() != th) throw new IllegalStateException("size mismatch " + name);
						cache.put(name, src);
					}
					BufferedImage out = new BufferedImage(rw, rh, BufferedImage.TYPE_INT_ARGB);
					for (int py = 0; py < rh; py++) for (int px = 0; px < rw; px++) {
						int s = src.getRGB(u + px, v + py);
						int a = (s >>> 24) * (argb >>> 24) / 255;
						int r = ((s >> 16) & 255) * ((argb >> 16) & 255) / 255;
						int gr = ((s >> 8) & 255) * ((argb >> 8) & 255) / 255;
						int b = (s & 255) * (argb & 255) / 255;
						out.setRGB(px, py, a << 24 | r << 16 | gr << 8 | b);
					}
					part = out;
					cache.put(key, part);
				} catch (IOException e) {
					throw new RuntimeException(e);
				}
			}
			if (cache.size() > 3000) cache.clear();
			AffineTransform t = new AffineTransform();
			t.translate(x, y);
			t.scale(iw / rw, ih / rh);
			g.drawImage(part, t, null);
		}

		public void push() { stack.push(g.getTransform()); }
		public void pop() { g.setTransform(stack.pop()); }
		public void translate(float x, float y) { g.translate(x, y); }
		public void scale(float s) { g.scale(s, s); }
		public void rotate(float r) { g.rotate(r); }

		public void fallbackText(String text, float x, float y, float size, int argb) {
			g.setColor(new Color(argb, true));
			g.setFont(new Font(Font.DIALOG, Font.BOLD, 1).deriveFont(size));
			g.drawString(text, x, y + size * 0.8f);
		}

		public float fallbackWidth(String text, float size) {
			return (float) new Font(Font.DIALOG, Font.BOLD, 1).deriveFont(size)
					.getStringBounds(text, g.getFontRenderContext()).getWidth();
		}
	}

	static void frame(BufferedImage bg, AlertController.Active a, DonutConfig cfg, int scale, File out) throws IOException {
		BufferedImage img = new BufferedImage(bg.getWidth(), bg.getHeight(), BufferedImage.TYPE_INT_RGB);
		Graphics2D g = img.createGraphics();
		g.drawImage(bg, 0, 0, null);
		g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.scale(scale, scale);
		AlertRenderer.draw(new Java2D(g, bg.getWidth() / scale, bg.getHeight() / scale), a, cfg, 0, "K");
		g.dispose();
		ImageIO.write(img, "png", out);
	}

	static AlertController.Active alert(Tier tier, String name, String amount, boolean test, double age) {
		double dur = tier == Tier.SMALL ? 5 : tier == Tier.MEDIUM ? 7 : 9;
		var a = new AlertController.Active(new Donation(null, name, new BigDecimal(amount), "GBP", test), tier, dur);
		a.setAge(age);
		return a;
	}

	public static void main(String[] args) throws IOException {
		BufferedImage bg = ImageIO.read(new File(args[0]));
		File dir = new File(args[1]);
		dir.mkdirs();
		DonutConfig cfg = new DonutConfig();
		int s = 3;
		frame(bg, alert(Tier.SMALL, "Player123", "2.00", false, 1.5), cfg, s, new File(dir, "small.png"));
		frame(bg, alert(Tier.MEDIUM, "SprinkleKing", "10.00", false, 0.9), cfg, s, new File(dir, "medium.png"));
		frame(bg, alert(Tier.FULLSCREEN, "Player123", "50.00", false, 2.4), cfg, s, new File(dir, "mega.png"));
		frame(bg, alert(Tier.FULLSCREEN, "Player123", "50.00", true, 0.85), cfg, s, new File(dir, "mega_impact_test.png"));
		frame(bg, alert(Tier.FULLSCREEN, "xX_Very_Long_Donor_Name_Xx", "999999.00", false, 3), cfg, 4, new File(dir, "long.png"));
		frame(bg, alert(Tier.SMALL, "Ünï 名前 donor long name", "4.99", true, 2), cfg, 4, new File(dir, "small_unicode.png"));
		if (args.length > 2) {
			// frames for a video: each tier in turn at 30 fps
			File video = new File(args[2]);
			video.mkdirs();
			AlertController.Active[] seq = {alert(Tier.SMALL, "Player123", "2.00", true, 0),
					alert(Tier.MEDIUM, "SprinkleKing", "10.00", true, 0), alert(Tier.FULLSCREEN, "Player123", "50.00", true, 0)};
			int n = 0;
			for (AlertController.Active a : seq) {
				for (int i = 0; i < a.duration * 30; i++) {
					a.setAge(i / 30.0);
					frame(bg, a, cfg, 2, new File(video, String.format("f%05d.png", n++)));
				}
			}
		}
	}
}
