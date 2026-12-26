package dev.donutamp.core;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.regex.Pattern;

/** Turns untrusted JSON into a {@link Donation}, or throws {@link IllegalArgumentException}. */
public final class DonationParser {
	public static final int MAX_JSON_LENGTH = 4096;
	private static final BigDecimal MAX_AMOUNT = BigDecimal.valueOf(1_000_000);
	private static final Pattern CURRENCY = Pattern.compile("[A-Z]{3}");

	private DonationParser() { }

	public static Donation parse(String json, String defaultCurrency) {
		if (json == null || json.length() > MAX_JSON_LENGTH) throw new IllegalArgumentException("message is missing or too long");
		JsonObject o;
		try {
			JsonElement e = JsonParser.parseString(json);
			if (!e.isJsonObject()) throw new IllegalArgumentException("not a JSON object");
			o = e.getAsJsonObject();
		} catch (RuntimeException | StackOverflowError ex) {
			throw new IllegalArgumentException("invalid JSON");
		}
		BigDecimal amount = amount(text(o, "amount"));
		String currency = text(o, "currency");
		currency = currency == null || currency.isBlank() ? defaultCurrency : currency.trim().toUpperCase(Locale.ROOT);
		if (!CURRENCY.matcher(currency).matches()) throw new IllegalArgumentException("currency must be a 3-letter code");
		String id = text(o, "id");
		if (id != null && (id.isBlank() || id.length() > 100)) id = null;
		// Anything other than a missing value or an explicit false is treated as a test.
		JsonElement t = o.get("test");
		boolean test = t != null && !t.isJsonNull()
				&& !(t.isJsonPrimitive() && t.getAsString().equalsIgnoreCase("false"));
		return new Donation(id, cleanName(text(o, "username")), amount, currency, test);
	}

	private static String text(JsonObject o, String key) {
		JsonElement e = o.get(key);
		return e != null && e.isJsonPrimitive() ? e.getAsString() : null;
	}

	public static BigDecimal amount(String raw) {
		if (raw == null || raw.length() > 20) throw new IllegalArgumentException("amount is missing or too long");
		BigDecimal v;
		try {
			v = new BigDecimal(raw.trim());
		} catch (NumberFormatException e) {
			throw new IllegalArgumentException("amount is not a number");
		}
		// compareTo is cheap even for huge exponents; check the range before rescaling.
		if (v.signum() <= 0 || v.compareTo(MAX_AMOUNT) > 0 || v.compareTo(new BigDecimal("0.01")) < 0) {
			throw new IllegalArgumentException("amount must be between 0.01 and 1,000,000");
		}
		return v.setScale(2, RoundingMode.DOWN);
	}

	/** Strips formatting codes, control and invisible characters; never returns an empty name. */
	public static String cleanName(String raw) {
		if (raw == null) return "Anonymous";
		StringBuilder out = new StringBuilder();
		int[] points = raw.codePoints().limit(200).toArray();
		for (int i = 0; i < points.length && out.codePointCount(0, out.length()) < 24; i++) {
			int c = points[i];
			if (c == '§') { i++; continue; }
			int type = Character.getType(c);
			if (Character.isISOControl(c) || type == Character.FORMAT || type == Character.SURROGATE
					|| type == Character.PRIVATE_USE || type == Character.UNASSIGNED) continue;
			out.appendCodePoint(Character.isWhitespace(c) ? ' ' : c);
		}
		String name = out.toString().trim().replaceAll(" +", " ");
		return name.isEmpty() ? "Anonymous" : name;
	}
}
