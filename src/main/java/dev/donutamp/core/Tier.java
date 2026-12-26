package dev.donutamp.core;

import java.math.BigDecimal;

public enum Tier {
	SMALL, MEDIUM, FULLSCREEN;

	/**
	 * Thresholds are in the base currency. Other currencies are converted with the configured rate;
	 * a currency with no rate is shown as a small alert, so that 500 JPY can never count as £500.
	 */
	public static Tier of(Donation d, DonutConfig cfg) {
		BigDecimal value = d.amount();
		if (!d.currency().equals(cfg.baseCurrency)) {
			Double rate = cfg.exchangeRates.get(d.currency());
			if (rate == null || !(rate > 0) || rate.isInfinite()) return SMALL;
			value = value.multiply(BigDecimal.valueOf(rate));
		}
		if (value.compareTo(BigDecimal.valueOf(cfg.fullscreenFrom)) >= 0) {
			return cfg.fullscreenEnabled ? FULLSCREEN : MEDIUM;
		}
		return value.compareTo(BigDecimal.valueOf(cfg.mediumFrom)) >= 0 ? MEDIUM : SMALL;
	}
}
