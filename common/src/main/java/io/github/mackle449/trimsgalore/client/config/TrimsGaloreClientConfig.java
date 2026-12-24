package io.github.mackle449.trimsgalore.client.config;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.platform.Services;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Client-only options, {@code config/trimsgalore-client.json} (same small style as the common {@code trimsgalore.json}):
 * written with defaults when missing, read at client init. {@code reduceTrimEffects} can also be flipped in game
 * ({@code /trimsgalore_client effects on|off}), which takes effect at once and saves the file. Bad JSON or a wrongly
 * typed key logs a warning and keeps the default.
 */
public final class TrimsGaloreClientConfig {
	public static final String FILE_NAME = "trimsgalore-client.json";
	public static final String REDUCE_KEY = "reduceTrimEffects";
	private static final String COMMENT = "reduceTrimEffects: true freezes trim animations, drops Echoing blooms and Twinkling sparkles,"
		+ " and draws Voided as a plain colored trim. Toggle in game with /trimsgalore_client effects on|off.";

	private static volatile boolean reduceEffects;

	private TrimsGaloreClientConfig() {
	}

	/** True while trim effects are reduced (static frames, no blooms or sparkles, plain Voided). */
	public static boolean reduceEffects() {
		return reduceEffects;
	}

	/** Sets the option for this session only (tests). */
	public static void setReduceEffects(boolean value) {
		reduceEffects = value;
	}

	/** Sets the option and saves the file; false if the file could not be written (the option still applies now). */
	public static boolean setAndSave(boolean value) {
		reduceEffects = value;
		Path file = file();
		try {
			Files.createDirectories(file.getParent());
			Files.writeString(file, text(value), StandardCharsets.UTF_8);
			return true;
		} catch (IOException e) {
			TrimsGalore.LOGGER.warn("Could not write {}: {}", file, e.getMessage());
			return false;
		}
	}

	/** Parses config text; never throws: anything unusable gives the default (false). */
	public static boolean parseReduceEffects(String json) {
		try {
			JsonElement root = JsonParser.parseString(json);
			if (root == null || !root.isJsonObject()) {
				TrimsGalore.LOGGER.warn("{} is not a JSON object; using defaults", FILE_NAME);
				return false;
			}
			JsonElement flag = root.getAsJsonObject().get(REDUCE_KEY);
			if (flag == null) {
				return false;
			}
			if (flag.isJsonPrimitive() && flag.getAsJsonPrimitive().isBoolean()) {
				return flag.getAsBoolean();
			}
			TrimsGalore.LOGGER.warn("{}: '{}' must be true or false; using false", FILE_NAME, REDUCE_KEY);
		} catch (RuntimeException e) {
			TrimsGalore.LOGGER.warn("{} is not valid JSON ({}); using defaults", FILE_NAME, e.getMessage());
		}
		return false;
	}

	/** The file text for a value of the option. */
	public static String text(boolean reduce) {
		JsonObject o = new JsonObject();
		o.addProperty("_comment", COMMENT);
		o.addProperty(REDUCE_KEY, reduce);
		return new GsonBuilder().setPrettyPrinting().create().toJson(o) + "\n";
	}

	/** Loads (creating the file if missing) at client init. */
	public static void load() {
		Path file = file();
		try {
			if (Files.exists(file)) {
				reduceEffects = parseReduceEffects(Files.readString(file, StandardCharsets.UTF_8));
			} else {
				Files.createDirectories(file.getParent());
				Files.writeString(file, text(false), StandardCharsets.UTF_8);
				reduceEffects = false;
			}
		} catch (IOException e) {
			TrimsGalore.LOGGER.warn("Could not read or write {}: {}; using defaults", file, e.getMessage());
			reduceEffects = false;
		}
	}

	private static Path file() {
		return Services.PLATFORM.configDir().resolve(FILE_NAME);
	}
}
