package io.github.mackle449.trimsgalore.client.journal;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.knowledge.KnowledgeLevels;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.resources.Identifier;

/**
 * The journal's guide as data ({@code assets/trimsgalore/journal/book.json}): categories -> entries -> pages. Parsed
 * leniently: a bad category, entry or page is skipped and reported to {@code log}, never an exception. This class is
 * pure data (no registries): stacks, recipes and text are resolved by the screen.
 */
public final class JournalBook {
	public static final Identifier FILE = TrimsGalore.id("journal/book.json");

	/**
	 * A knowledge level: a number, or a name read from the synced {@link KnowledgeLevels} ({@code styles},
	 * {@code feature:dust_tuner}, {@code glow}, {@code special}). The older {@code recipe:x} and {@code style:x} names still
	 * parse and mean 0.
	 */
	public record Level(int fixed, String ref) {
		public static final Level ZERO = new Level(0, "");

		public int resolve(KnowledgeLevels levels) {
			if (ref.isEmpty()) {
				return fixed;
			}
			if (ref.equals("glow")) {
				return levels.glowLevel();
			}
			if (ref.equals("special")) {
				return levels.specialLevel();
			}
			if (ref.equals("styles")) {
				return levels.styleLevel();
			}
			int colon = ref.indexOf(':');
			String kind = ref.substring(0, colon);
			Identifier id = idOf(ref.substring(colon + 1));
			return kind.equals("feature") ? levels.feature(id) : 0;
		}
	}

	/** Squares on the contents page: one per knowledge level, at least 18 (never more than the pattern count), at most 27. */
	public static int knowledgeSquares(int known, int patternCount) {
		int cap = Math.min(patternCount, 27);
		return Math.min(Math.max(18, Math.min(known, 27)), Math.max(cap, 0));
	}

	private static Identifier idOf(String s) {
		return s.indexOf(':') >= 0 ? Identifier.parse(s) : TrimsGalore.id(s);
	}

	/** An icon or picture item; {@code fallback} is used if {@code item} is not registered (an unreleased block). */
	public record Icon(Identifier item, Optional<Identifier> fallback) {
	}

	/** A picture: an item, or a dust / sample armor piece of materials (weights) or an 8-color palette, with a style. */
	public record Pic(Kind kind, Optional<Identifier> item, Map<String, Integer> materials, List<Integer> palette, Optional<String> style,
			boolean glow) {
		public enum Kind {
			ITEM, DUST, ARMOR
		}
	}

	public sealed interface Page {
		/** Flowing text (lang key); {@code pic} folds under it or becomes a spot page. */
		record Text(String key, Optional<Pic> pic) implements Page {
		}

		/** A big picture with a caption (lang key). */
		record Spot(Pic pic, Optional<String> caption) implements Page {
		}

		/** A recipe page, by the recipe name {@link JournalChapters#recipes} knows. */
		record Recipe(String recipe) implements Page {
		}
	}

	/** {@code continues}: this entry joins the one before it in its category, so their pages read as one run. */
	public record Entry(String id, Icon icon, Level level, String title, List<Page> pages, boolean continues) {
	}

	public record Category(String id, Icon icon, Level level, String title, String intro, List<Entry> entries) {
		/** The indexes of the run (a maximal chain of entries linked by {@code continues}) that contains entry {@code index}. */
		public List<Integer> run(int index) {
			int from = index;
			while (from > 0 && entries.get(from).continues()) {
				from--;
			}
			int to = index;
			while (to + 1 < entries.size() && entries.get(to + 1).continues()) {
				to++;
			}
			List<Integer> out = new ArrayList<>();
			for (int i = from; i <= to; i++) {
				out.add(i);
			}
			return out;
		}
	}

	private final List<Category> categories;

	public JournalBook(List<Category> categories) {
		this.categories = List.copyOf(categories);
	}

	public List<Category> categories() {
		return categories;
	}

	/** The smallest level above {@code known} among all categories and entries, or 0 when there is none. */
	public int nextLevel(KnowledgeLevels levels, int known) {
		int next = Integer.MAX_VALUE;
		for (Category c : categories) {
			int l = c.level().resolve(levels);
			if (l > known) {
				next = Math.min(next, l);
			}
			for (Entry e : c.entries()) {
				int el = e.level().resolve(levels);
				if (el > known) {
					next = Math.min(next, el);
				}
			}
		}
		return next == Integer.MAX_VALUE ? 0 : next;
	}

	// ---- parsing ------------------------------------------------------------------------------------------------

	public static JournalBook parse(JsonObject root, Consumer<String> log) {
		List<Category> out = new ArrayList<>();
		for (JsonElement el : array(root, "categories", log)) {
			try {
				out.add(category(el.getAsJsonObject(), log));
			} catch (RuntimeException e) {
				log.accept("Skipped a journal category: " + e.getMessage());
			}
		}
		return new JournalBook(out);
	}

	private static Category category(JsonObject o, Consumer<String> log) {
		String id = string(o, "id");
		List<Entry> entries = new ArrayList<>();
		for (JsonElement el : array(o, "entries", log)) {
			try {
				Entry e = entry(el.getAsJsonObject(), log, id);
				if (e.continues() && entries.isEmpty()) {
					log.accept("Ignored \"continues\" on the first entry of " + id + " (" + e.id() + ")");
					e = new Entry(e.id(), e.icon(), e.level(), e.title(), e.pages(), false);
				}
				entries.add(e);
			} catch (RuntimeException e) {
				log.accept("Skipped a journal entry in " + id + ": " + e.getMessage());
			}
		}
		return new Category(id, icon(o), level(o), string(o, "title"), string(o, "intro"), List.copyOf(entries));
	}

	private static Entry entry(JsonObject o, Consumer<String> log, String category) {
		String id = string(o, "id");
		List<Page> pages = new ArrayList<>();
		for (JsonElement el : array(o, "pages", log)) {
			try {
				pages.add(page(el.getAsJsonObject(), log));
			} catch (RuntimeException e) {
				log.accept("Skipped a journal page in " + category + "/" + id + ": " + e.getMessage());
			}
		}
		if (pages.isEmpty()) {
			throw new IllegalArgumentException(id + " has no valid pages");
		}
		boolean continues = false;
		if (o.has("continues")) {
			if (o.get("continues").isJsonPrimitive() && o.getAsJsonPrimitive("continues").isBoolean()) {
				continues = o.get("continues").getAsBoolean();
			} else {
				log.accept("Ignored \"continues\" in " + category + "/" + id + ": not true or false");
			}
		}
		return new Entry(id, icon(o), level(o), string(o, "title"), List.copyOf(pages), continues);
	}

	private static Page page(JsonObject o, Consumer<String> log) {
		return switch (string(o, "type")) {
			case "text" -> new Page.Text(string(o, "text"), o.has("pic") ? Optional.of(pic(obj(o, "pic"))) : Optional.empty());
			case "spot" -> new Page.Spot(pic(obj(o, "pic")), optString(o, "caption"));
			case "recipe" -> new Page.Recipe(string(o, "recipe"));
			default -> throw new IllegalArgumentException("unknown page type " + string(o, "type"));
		};
	}

	private static Pic pic(JsonObject o) {
		Pic.Kind kind = Pic.Kind.valueOf(string(o, "kind").toUpperCase(java.util.Locale.ROOT));
		Optional<Identifier> item = optString(o, "item").map(JournalBook::id);
		Map<String, Integer> materials = new LinkedHashMap<>();
		if (o.has("materials")) {
			for (Map.Entry<String, JsonElement> m : o.getAsJsonObject("materials").entrySet()) {
				if (Identifier.tryParse(m.getKey().contains(":") ? m.getKey() : "minecraft:" + m.getKey()) == null) {
					throw new IllegalArgumentException("bad material " + m.getKey());
				}
				int w = m.getValue().getAsInt();
				if (w <= 0) {
					throw new IllegalArgumentException("material weight must be positive: " + m.getKey());
				}
				materials.put(m.getKey(), w);
			}
		}
		List<Integer> palette = new ArrayList<>();
		if (o.has("palette")) {
			for (JsonElement c : o.getAsJsonArray("palette")) {
				palette.add(0xFF000000 | Integer.parseInt(c.getAsString().replace("#", ""), 16));
			}
			if (palette.size() != 8) {
				throw new IllegalArgumentException("a palette needs 8 colors");
			}
		}
		if (kind == Pic.Kind.ITEM && item.isEmpty()) {
			throw new IllegalArgumentException("an item pic needs an item");
		}
		if (kind != Pic.Kind.ITEM && materials.isEmpty() && palette.isEmpty()) {
			throw new IllegalArgumentException("a dust or armor pic needs materials or a palette");
		}
		optString(o, "style").ifPresent(st -> idOf(st));
		return new Pic(kind, item, Map.copyOf(materials), List.copyOf(palette), optString(o, "style"),
			o.has("glow") && o.get("glow").getAsBoolean());
	}

	private static Icon icon(JsonObject o) {
		return new Icon(id(string(o, "icon")), optString(o, "icon_fallback").map(JournalBook::id));
	}

	private static Level level(JsonObject o) {
		if (!o.has("level")) {
			return Level.ZERO;
		}
		var p = o.getAsJsonPrimitive("level");
		if (p.isNumber()) {
			return new Level(p.getAsInt(), "");
		}
		String ref = p.getAsString();
		if (!ref.equals("glow") && !ref.equals("special") && !ref.equals("styles") && ref.indexOf(':') < 0) {
			throw new IllegalArgumentException("bad level " + ref);
		}
		if (ref.indexOf(':') > 0) {
			String kind = ref.substring(0, ref.indexOf(':'));
			if (!kind.equals("style") && !kind.equals("feature") && !kind.equals("recipe")) {
				throw new IllegalArgumentException("bad level " + ref);
			}
			if (Identifier.tryParse(ref.substring(ref.indexOf(':') + 1).contains(":") ? ref.substring(ref.indexOf(':') + 1) : "trimsgalore:" + ref.substring(ref.indexOf(':') + 1)) == null) {
				throw new IllegalArgumentException("bad level " + ref);
			}
		}
		return new Level(0, ref);
	}

	private static JsonObject obj(JsonObject o, String key) {
		if (!o.has(key) || !o.get(key).isJsonObject()) {
			throw new IllegalArgumentException("missing object " + key);
		}
		return o.getAsJsonObject(key);
	}

	/** The array at {@code key}; missing or wrongly typed = empty (that level is skipped, not the whole book). */
	private static JsonArray array(JsonObject o, String key, Consumer<String> log) {
		if (!o.has(key)) {
			return new JsonArray();
		}
		if (!o.get(key).isJsonArray()) {
			log.accept("Ignored \"" + key + "\": not a list");
			return new JsonArray();
		}
		return o.getAsJsonArray(key);
	}

	private static Identifier id(String s) {
		Identifier id = Identifier.tryParse(s);
		if (id == null) {
			throw new IllegalArgumentException("bad id " + s);
		}
		return id;
	}

	private static String string(JsonObject o, String key) {
		if (!o.has(key)) {
			throw new IllegalArgumentException("missing " + key);
		}
		return o.get(key).getAsString();
	}

	private static Optional<String> optString(JsonObject o, String key) {
		return o.has(key) ? Optional.of(o.get(key).getAsString()) : Optional.empty();
	}
}
