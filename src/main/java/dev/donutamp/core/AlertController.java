package dev.donutamp.core;

import java.util.function.Consumer;

/** Shows one alert at a time and advances it only while it is actually on screen. */
public final class AlertController {
	/** The alert on screen. {@code duration} and {@code age} are seconds. */
	public static final class Active {
		public final Donation donation;
		public final Tier tier;
		public final double duration;
		double age;

		public Active(Donation donation, Tier tier, double duration) {
			this.donation = donation;
			this.tier = tier;
			this.duration = duration;
		}

		public double age() { return age; }

		public void setAge(double age) { this.age = age; }
	}

	private final AlertQueue queue;
	private Active active;
	private double gap;

	public AlertController(AlertQueue queue) { this.queue = queue; }

	public Active active() { return active; }

	/** @param onStart called once when a new alert appears (used to play its sound) */
	public void advance(double seconds, DonutConfig cfg, Consumer<Active> onStart) {
		seconds = Math.max(0, Math.min(seconds, 0.1)); // a lag spike must not skip an alert
		if (active != null) {
			active.age += seconds;
			if (active.age >= active.duration) {
				active = null;
				gap = 0.35;
			}
			return;
		}
		if (gap > 0) {
			gap -= seconds;
			return;
		}
		Donation next = queue.poll();
		if (next == null) return;
		Tier tier = Tier.of(next, cfg);
		double duration = switch (tier) {
			case SMALL -> cfg.smallSeconds;
			case MEDIUM -> cfg.mediumSeconds;
			case FULLSCREEN -> cfg.fullscreenSeconds;
		};
		active = new Active(next, tier, duration);
		onStart.accept(active);
	}

	public void skip() {
		if (active != null) {
			active = null;
			gap = 0.2;
		}
	}
}
