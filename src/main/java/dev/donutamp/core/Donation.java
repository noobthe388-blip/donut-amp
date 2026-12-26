package dev.donutamp.core;

import java.math.BigDecimal;

/** One validated donation. {@code test} is true for anything that is not a real payment. */
public record Donation(String id, String username, BigDecimal amount, String currency, boolean test) {
	public String formattedAmount() {
		String number = String.format(java.util.Locale.ROOT, "%,.2f", amount);
		return switch (currency) {
			case "GBP" -> "£" + number;
			case "USD" -> "$" + number;
			case "EUR" -> "€" + number;
			default -> number + " " + currency;
		};
	}
}
