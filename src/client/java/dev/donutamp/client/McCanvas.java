package dev.donutamp.client;

import dev.donutamp.core.Canvas;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.Map;

/** Maps the renderer's drawing calls onto Minecraft 26.4. */
final class McCanvas implements Canvas {
	private static final float UNIT = 1024;
	private static final Map<String, Identifier> TEXTURES = new HashMap<>();

	GuiGraphicsExtractor graphics;

	@Override
	public int width() {
		return graphics.guiWidth();
	}

	@Override
	public int height() {
		return graphics.guiHeight();
	}

	@Override
	public void fill(float x, float y, float w, float h, int argb) {
		if (w <= 0 || h <= 0 || (argb >>> 24) == 0) return;
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(w / UNIT, h / UNIT);
		graphics.fill(0, 0, (int) UNIT, (int) UNIT, argb);
		graphics.pose().popMatrix();
	}

	@Override
	public void image(String texture, int texWidth, int texHeight, int u, int v, int rw, int rh,
			float x, float y, float w, float h, int argb) {
		if (w <= 0 || h <= 0 || (argb >>> 24) == 0) return;
		Identifier id = TEXTURES.computeIfAbsent(texture,
				t -> Identifier.fromNamespaceAndPath(DonutAmpClient.MOD_ID, "textures/gui/" + t + ".png"));
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(w / rw, h / rh);
		graphics.blit(GuiPipeline.TEXTURED, id, 0, 0, u, v, rw, rh, rw, rh, texWidth, texHeight, argb);
		graphics.pose().popMatrix();
	}

	@Override
	public void push() {
		graphics.pose().pushMatrix();
	}

	@Override
	public void pop() {
		graphics.pose().popMatrix();
	}

	@Override
	public void translate(float x, float y) {
		graphics.pose().translate(x, y);
	}

	@Override
	public void scale(float s) {
		graphics.pose().scale(s, s);
	}

	@Override
	public void rotate(float radians) {
		graphics.pose().rotate(radians);
	}

	@Override
	public void fallbackText(String text, float x, float y, float size, int argb) {
		if ((argb >>> 24) < 8) return;
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(size / 9f, size / 9f);
		graphics.text(Minecraft.getInstance().font, text, 0, 0, argb, false);
		graphics.pose().popMatrix();
	}

	@Override
	public float fallbackWidth(String text, float size) {
		return Minecraft.getInstance().font.width(text) * size / 9f;
	}
}
