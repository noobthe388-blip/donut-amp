package dev.donutamp.core;

/** The few drawing operations the alerts need. Coordinates are screen (GUI) pixels, colours are ARGB. */
public interface Canvas {
	int width();

	int height();

	void fill(float x, float y, float w, float h, int argb);

	/** Draws region (u, v, rw, rh) of a texWidth x texHeight texture, tinted by argb, into (x, y, w, h). */
	void image(String texture, int texWidth, int texHeight, int u, int v, int rw, int rh,
			float x, float y, float w, float h, int argb);

	void push();

	void pop();

	void translate(float x, float y);

	void scale(float s);

	void rotate(float radians);

	/** Used only for names with characters the bundled font does not have. */
	void fallbackText(String text, float x, float y, float size, int argb);

	float fallbackWidth(String text, float size);
}
