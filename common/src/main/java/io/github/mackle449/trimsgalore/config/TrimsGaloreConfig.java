package io.github.mackle449.trimsgalore.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.platform.Services;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * Minimal common config, {@code config/trimsgalore.json}: written with defaults when missing, read once at mod init
 * (a change needs a restart). Bad JSON or a wrongly typed key logs a warning and keeps the default.
 */
public final class TrimsGaloreConfig {
	public static final String FLAG_KEY = "useObsidianInsteadOfCryingObsidian";
	public static final String KNOWLEDGE_KEY = "requireKnowledge";
	private static final String COMMENT = "Changes need a game restart (and, on a server, the server's value is what players see).";

	/** Use regular obsidian wherever the mod's recipes use crying obsidian. */
	private static volatile boolean useObsidian;
	/** False = every knowledge gate passes and the journal shows every chapter; knowledge is still counted. */
	private static volatile boolean requireKnowledge = true;

	/** The file's flags. */
	public record Values(boolean useObsidian, boolean requireKnowledge) {
		public static final Values DEFAULTS = new Values(false, true);
	}

	private TrimsGaloreConfig() {
	}

	public static boolean useObsidian() {
		return useObsidian;
	}

	public static boolean requireKnowledge() {
		return requireKnowledge;
	}

	/** The server's flags as last synced to this client (the defaults until received); never read by the server. */
	private static volatile boolean synced;
	private static volatile boolean syncedRequireKnowledge = true;

	public static void setSynced(boolean obsidian, boolean knowledge) {
		synced = obsidian;
		syncedRequireKnowledge = knowledge;
	}

	public static boolean syncedRequireKnowledge() {
		return syncedRequireKnowledge;
	}

	/** The item the journal's recipe pages show: the server's flag, crying obsidian until received. */
	public static Item displayedItem() {
		return synced ? Items.OBSIDIAN : Items.CRYING_OBSIDIAN;
	}

	/** Sets the flag at runtime (tests). */
	public static void setUseObsidian(boolean value) {
		useObsidian = value;
	}

	/** Sets the flag at runtime (tests). */
	public static void setRequireKnowledge(boolean value) {
		requireKnowledge = value;
	}

	/** The block item the mod's recipes ask for. */
	public static Item obsidianItem() {
		return useObsidian ? Items.OBSIDIAN : Items.CRYING_OBSIDIAN;
	}

	/** Parses config text; never throws: anything unusable gives that key's default. */
	public static Values parse(String json) {
		try {
			JsonElement root = JsonParser.parseString(json);
			if (!root.isJsonObject()) {
				TrimsGalore.LOGGER.warn("trimsgalore.json is not a JSON object; using defaults");
				return Values.DEFAULTS;
			}
			JsonObject o = root.getAsJsonObject();
			return new Values(flag(o, FLAG_KEY, Values.DEFAULTS.useObsidian()),
				flag(o, KNOWLEDGE_KEY, Values.DEFAULTS.requireKnowledge()));
		} catch (RuntimeException e) {
			TrimsGalore.LOGGER.warn("trimsgalore.json is not valid JSON ({}); using defaults", e.getMessage());
		}
		return Values.DEFAULTS;
	}

	private static boolean flag(JsonObject o, String key, boolean fallback) {
		JsonElement flag = o.get(key);
		if (flag == null) {
			return fallback;
		}
		if (flag.isJsonPrimitive() && flag.getAsJsonPrimitive().isBoolean()) {
			return flag.getAsBoolean();
		}
		TrimsGalore.LOGGER.warn("trimsgalore.json: '{}' must be true or false; using {}", key, fallback);
		return fallback;
	}

	/** Default file text. */
	public static String defaultText() {
		JsonObject o = new JsonObject();
		o.addProperty("_comment", COMMENT);
		o.addProperty(FLAG_KEY, Values.DEFAULTS.useObsidian());
		o.addProperty(KNOWLEDGE_KEY, Values.DEFAULTS.requireKnowledge());
		return new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(o) + "\n";
	}

	/** Loads (creating the file if missing) at mod init. */
	public static void load() {
		Path file = Services.PLATFORM.configDir().resolve("trimsgalore.json");
		Values values = Values.DEFAULTS;
		try {
			if (Files.exists(file)) {
				values = parse(Files.readString(file, StandardCharsets.UTF_8));
			} else {
				Files.createDirectories(file.getParent());
				Files.writeString(file, defaultText(), StandardCharsets.UTF_8);
			}
		} catch (IOException e) {
			TrimsGalore.LOGGER.warn("Could not read or write {}: {}; using defaults", file, e.getMessage());
		}
		useObsidian = values.useObsidian();
		requireKnowledge = values.requireKnowledge();
	}
}
