package dev.donutamp.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Settings stored in config/donutamp.json. Field names are the JSON keys. */
public final class DonutConfig {
	public enum Animation { FULL, REDUCED }

	public String baseCurrency = "GBP";
	public Map<String, Double> exchangeRates = new LinkedHashMap<>();
	public double mediumFrom = 5.00;
	public double fullscreenFrom = 20.00;

	public double smallSeconds = 5;
	public double mediumSeconds = 7;
	public double fullscreenSeconds = 9;

	public boolean fullscreenEnabled = true;
	public boolean soundsEnabled = true;
	public double volume = 0.8;

	public Animation animation = Animation.FULL;
	public double animationSpeed = 1.0;
	public boolean screenShake = true;
	public boolean screenFlash = true;
	public double fullscreenOpacity = 0.96;

	public boolean webhookEnabled = true;
	public int webhookPort = 8787;
	public String webhookToken = "";

	public boolean websocketEnabled = false;
	public String websocketUrl = "";
	public String websocketToken = "";

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	/** Loads the file, writing defaults if it is missing. A broken file is kept as .bak, not silently lost. */
	public static DonutConfig load(Path file, java.util.function.Consumer<String> log) {
		DonutConfig cfg = null;
		if (Files.exists(file)) {
			try {
				cfg = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), DonutConfig.class);
			} catch (IOException | RuntimeException e) {
				Path backup = file.resolveSibling(file.getFileName() + ".bak");
				log.accept("Could not read " + file + " (" + e.getMessage() + "). Using defaults; old file saved as " + backup);
				try {
					Files.copy(file, backup, StandardCopyOption.REPLACE_EXISTING);
				} catch (IOException copy) {
					log.accept("Backup failed: " + copy.getMessage());
				}
			}
		}
		if (cfg == null) cfg = new DonutConfig();
		cfg.sanitize();
		cfg.save(file, log);
		return cfg;
	}

	public void save(Path file, java.util.function.Consumer<String> log) {
		try {
			if (file.getParent() != null) Files.createDirectories(file.getParent());
			Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
			Files.writeString(tmp, GSON.toJson(this), StandardCharsets.UTF_8);
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			log.accept("Could not save settings: " + e.getMessage());
		}
	}

	/** Forces every value into a safe range, so a typo in the file cannot break the game. */
	public void sanitize() {
		baseCurrency = baseCurrency == null || !baseCurrency.trim().matches("[A-Za-z]{3}")
				? "GBP" : baseCurrency.trim().toUpperCase(Locale.ROOT);
		if (exchangeRates == null) exchangeRates = new LinkedHashMap<>();
		Map<String, Double> rates = new LinkedHashMap<>();
		exchangeRates.forEach((k, v) -> { if (k != null && v != null) rates.put(k.toUpperCase(Locale.ROOT), v); });
		exchangeRates = rates;
		mediumFrom = clamp(mediumFrom, 0.01, 1_000_000, 5);
		fullscreenFrom = clamp(fullscreenFrom, mediumFrom, 1_000_000, Math.max(20, mediumFrom));
		smallSeconds = clamp(smallSeconds, 2, 30, 5);
		mediumSeconds = clamp(mediumSeconds, 2, 30, 7);
		fullscreenSeconds = clamp(fullscreenSeconds, 3, 30, 9);
		volume = clamp(volume, 0, 1, 0.8);
		animationSpeed = clamp(animationSpeed, 0.5, 2, 1);
		fullscreenOpacity = clamp(fullscreenOpacity, 0.5, 1, 0.96);
		if (animation == null) animation = Animation.FULL;
		if (webhookPort < 1024 || webhookPort > 65535) webhookPort = 8787;
		if (webhookToken == null || webhookToken.length() < 8) {
			byte[] b = new byte[16];
			new SecureRandom().nextBytes(b);
			webhookToken = HexFormat.of().formatHex(b);
		}
		if (websocketUrl == null) websocketUrl = "";
		if (websocketToken == null) websocketToken = "";
	}

	private static double clamp(double v, double min, double max, double fallback) {
		if (Double.isNaN(v) || Double.isInfinite(v)) return fallback;
		return Math.max(min, Math.min(max, v));
	}
}
