package dev.donutamp.client;

import dev.donutamp.core.DonutConfig;
import dev.donutamp.core.DonutService;
import dev.donutamp.core.Tier;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** In-game settings. Changes are saved when the screen closes. */
final class SettingsScreen extends Screen {
	private record Label(String text, int x, int y) { }

	private static final int ROW = 22;
	private static final int COLUMN = 154;

	private final DonutService service;
	private final List<Label> labels = new ArrayList<>();

	SettingsScreen(DonutService service) {
		super(Component.literal("Donut AMP settings"));
		this.service = service;
	}

	@Override
	protected void init() {
		labels.clear();
		DonutConfig c = service.config();
		int left = width / 2 - COLUMN - 3;
		int right = width / 2 + 3;
		int y = 24;

		stepper(left, y, () -> "Medium from " + money(c.mediumFrom), d -> c.mediumFrom += d * step(c.mediumFrom, d));
		stepper(left, y + ROW, () -> "Full screen " + money(c.fullscreenFrom), d -> c.fullscreenFrom += d * step(c.fullscreenFrom, d));
		stepper(left, y + ROW * 2, () -> "Small: " + secs(c.smallSeconds), d -> c.smallSeconds += d);
		stepper(left, y + ROW * 3, () -> "Medium: " + secs(c.mediumSeconds), d -> c.mediumSeconds += d);
		stepper(left, y + ROW * 4, () -> "Full screen: " + secs(c.fullscreenSeconds), d -> c.fullscreenSeconds += d);
		stepper(left, y + ROW * 5, () -> "Volume " + Math.round(c.volume * 100) + "%", d -> c.volume = Math.round(c.volume * 10 + d) / 10.0);
		stepper(left, y + ROW * 6, () -> "Speed x" + String.format(Locale.ROOT, "%.2f", c.animationSpeed), d -> c.animationSpeed += d * 0.25);

		toggle(right, y, () -> "Full-screen alerts: " + onOff(c.fullscreenEnabled), () -> c.fullscreenEnabled = !c.fullscreenEnabled);
		toggle(right, y + ROW, () -> "Sounds: " + onOff(c.soundsEnabled), () -> c.soundsEnabled = !c.soundsEnabled);
		toggle(right, y + ROW * 2, () -> "Animation: " + c.animation.name().toLowerCase(Locale.ROOT), () -> c.animation =
				c.animation == DonutConfig.Animation.FULL ? DonutConfig.Animation.REDUCED : DonutConfig.Animation.FULL);
		toggle(right, y + ROW * 3, () -> "Screen shake: " + onOff(c.screenShake), () -> c.screenShake = !c.screenShake);
		toggle(right, y + ROW * 4, () -> "Screen flash: " + onOff(c.screenFlash), () -> c.screenFlash = !c.screenFlash);
		button(right, y + ROW * 5, COLUMN, "Skip current alert", () -> service.controller.skip());

		int bottom = y + ROW * 7 + 4;
		int third = (COLUMN * 2 + 6 - 8) / 3;
		test(left, bottom, third, "Test small", Tier.SMALL);
		test(left + third + 4, bottom, third, "Test medium", Tier.MEDIUM);
		test(left + (third + 4) * 2, bottom, third, "Test full screen", Tier.FULLSCREEN);
		button(width / 2 - 75, bottom + ROW + 2, 150, "Done", this::onClose);
	}

	private void button(int x, int y, int w, String text, Runnable action) {
		addRenderableWidget(Button.builder(Component.literal(text), b -> action.run()).bounds(x, y, w, 20).build());
	}

	private void toggle(int x, int y, Supplier<String> text, Runnable action) {
		button(x, y, COLUMN, text.get(), () -> {
			action.run();
			changed();
		});
	}

	private void stepper(int x, int y, Supplier<String> text, Consumer<Integer> change) {
		button(x, y, 20, "-", () -> {
			change.accept(-1);
			changed();
		});
		button(x + COLUMN - 20, y, 20, "+", () -> {
			change.accept(1);
			changed();
		});
		labels.add(new Label(text.get(), x + COLUMN / 2, y + 6));
	}

	private void test(int x, int y, int w, String text, Tier tier) {
		button(x, y, w, text, () -> {
			service.test("TestDonor", service.testAmount(tier));
			onClose(); // alerts are paused while a menu is open
		});
	}

	private void changed() {
		service.config().sanitize();
		rebuildWidgets();
	}

	private static double step(double value, int direction) {
		double edge = direction > 0 ? value : value - 0.01;
		return edge < 10 ? 1 : edge < 100 ? 5 : 25;
	}

	private String money(double v) {
		return String.format(Locale.ROOT, "%.2f %s", v, service.config().baseCurrency);
	}

	private static String secs(double v) {
		return Math.round(v) + "s";
	}

	private static String onOff(boolean b) {
		return b ? "on" : "off";
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		graphics.centeredText(font, title, width / 2, 8, 0xFFFFB347);
		for (Label label : labels) graphics.centeredText(font, label.text(), label.x(), label.y(), 0xFFFFFFFF);
	}

	@Override
	public void onClose() {
		service.save();
		minecraft.gui.setScreen(null);
	}
}
