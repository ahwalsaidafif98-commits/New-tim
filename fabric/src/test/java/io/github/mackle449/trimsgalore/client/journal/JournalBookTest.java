package io.github.mackle449.trimsgalore.client.journal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.mackle449.trimsgalore.client.journal.JournalBook.Page;
import io.github.mackle449.trimsgalore.client.journal.JournalLayout.Laid;
import io.github.mackle449.trimsgalore.knowledge.KnowledgeLevels;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

class JournalBookTest {
	private static JsonObject resource(String path) throws IOException {
		try (InputStream in = JournalBookTest.class.getResourceAsStream(path)) {
			return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		}
	}

	@Test
	void shippedBookParsesCompletely() throws IOException {
		List<String> problems = new ArrayList<>();
		JournalBook book = JournalBook.parse(resource("/assets/trimsgalore/journal/book.json"), problems::add);
		assertEquals(List.of(), problems);
		assertEquals(List.of("journal", "dust", "shards", "styles", "station", "tuner", "extras"),
			book.categories().stream().map(JournalBook.Category::id).toList());
		assertEquals(List.of(3, 3, 2, 7, 4, 5, 4), book.categories().stream().map(c -> c.entries().size()).toList());
		JsonObject lang = resource("/assets/trimsgalore/lang/en_us.json");
		for (JournalBook.Category c : book.categories()) {
			for (String key : List.of(c.title(), c.intro())) {
				assertTrue(lang.has(key), "missing lang key " + key);
			}
			for (JournalBook.Entry e : c.entries()) {
				assertTrue(lang.has(e.title()), "missing lang key " + e.title());
				for (Page p : e.pages()) {
					if (p instanceof Page.Text t) {
						assertTrue(lang.has(t.key()), "missing lang key " + t.key());
					}
				}
			}
		}
	}

	@Test
	void shippedJournalCategoryIsOneRunAndExtrasAreNot() throws IOException {
		JournalBook book = JournalBook.parse(resource("/assets/trimsgalore/journal/book.json"), m -> {
		});
		JournalBook.Category journal = book.categories().get(0);
		assertEquals(List.of(false, true, true), journal.entries().stream().map(JournalBook.Entry::continues).toList());
		assertEquals(List.of(0, 1, 2), journal.run(1));
		JournalBook.Category extras = book.categories().get(book.categories().size() - 1);
		assertEquals("extras", extras.id());
		assertEquals(List.of(0), extras.run(0));
	}

	@Test
	void continuesParsesAndIsIgnoredOnTheFirstEntry() {
		String entry = "\"icon\": \"minecraft:book\", \"title\": \"t\", \"pages\": [{\"type\": \"text\", \"text\": \"a\"}]";
		String json = "{\"categories\": [{\"id\": \"c\", \"icon\": \"minecraft:book\", \"title\": \"t\", \"intro\": \"i\", \"entries\": ["
			+ "{\"id\": \"a\", \"continues\": true, " + entry + "},"
			+ "{\"id\": \"b\", \"continues\": true, " + entry + "},"
			+ "{\"id\": \"c\", \"continues\": false, " + entry + "},"
			+ "{\"id\": \"d\", " + entry + "},"
			+ "{\"id\": \"e\", \"continues\": true, " + entry + "}]}]}";
		List<String> problems = new ArrayList<>();
		JournalBook.Category c = JournalBook.parse(JsonParser.parseString(json).getAsJsonObject(), problems::add).categories().get(0);
		assertEquals(List.of(false, true, false, false, true), c.entries().stream().map(JournalBook.Entry::continues).toList());
		assertEquals(1, problems.size(), problems.toString());
		assertEquals(List.of(0, 1), c.run(0));
		assertEquals(List.of(0, 1), c.run(1));
		assertEquals(List.of(2), c.run(2));
		assertEquals(List.of(3, 4), c.run(4));
	}

	@Test
	void levelsResolveFromTheSyncedLevels() {
		KnowledgeLevels levels = new KnowledgeLevels(
			Optional.of(3), Optional.of(2), Optional.of(3),
			Map.of(Identifier.parse("trimsgalore:dust_tuner"), 12));
		assertEquals(3, new JournalBook.Level(0, "styles").resolve(levels));
		assertEquals(12, new JournalBook.Level(0, "feature:dust_tuner").resolve(levels));
		assertEquals(0, new JournalBook.Level(0, "recipe:copy_trim_template").resolve(levels)); // recipes have no levels
		assertEquals(2, new JournalBook.Level(0, "glow").resolve(levels));
		assertEquals(3, new JournalBook.Level(0, "special").resolve(levels));
		assertEquals(15, new JournalBook.Level(15, "").resolve(levels));
	}

	@Test
	void badEntriesAndPagesAreSkippedNotThrown() {
		String json = """
			{"categories": [
			 {"id": "ok", "icon": "minecraft:book", "title": "t", "intro": "i", "entries": [
			  {"id": "good", "icon": "minecraft:book", "title": "t", "pages": [
			    {"type": "text", "text": "a"}, {"type": "bogus"}, {"type": "spot"}, {"type": "recipe", "recipe": "trimsgalore:x"}]},
			  {"id": "nopages", "icon": "minecraft:book", "title": "t", "pages": [{"type": "bogus"}]},
			  {"id": "noicon", "title": "t", "pages": [{"type": "text", "text": "a"}]},
			  {"id": "badlevel", "icon": "minecraft:book", "title": "t", "level": "nonsense", "pages": [{"type": "text", "text": "a"}]},
			  {"id": "badpic", "icon": "minecraft:book", "title": "t", "pages": [
			    {"type": "text", "text": "a", "pic": {"kind": "dust", "palette": ["#fff"]}}]}]},
			 {"id": "broken"},
			 7]}
			""";
		List<String> problems = new ArrayList<>();
		JournalBook book = JournalBook.parse(JsonParser.parseString(json).getAsJsonObject(), problems::add);
		assertEquals(1, book.categories().size());
		JournalBook.Category cat = book.categories().get(0);
		assertEquals(List.of("good"), cat.entries().stream().map(JournalBook.Entry::id).toList());
		assertEquals(2, cat.entries().get(0).pages().size());
		assertFalse(problems.isEmpty());
		assertTrue(problems.size() >= 6, problems.toString());
	}

	@Test
	void badIdsEmptyPicsAndWrongTypesSkipOnlyTheirLevel() {
		String json = """
			{"categories": [
			 {"id": "a", "icon": "Bad Id!", "title": "t", "intro": "i", "entries": []},
			 {"id": "b", "icon": "minecraft:book", "title": "t", "intro": "i", "entries": "nope"},
			 {"id": "c", "icon": "minecraft:book", "title": "t", "intro": "i", "entries": [
			  {"id": "e1", "icon": "minecraft:book", "title": "t", "level": "style:Bad Id", "pages": [{"type": "text", "text": "a"}]},
			  {"id": "e2", "icon": "minecraft:book", "icon_fallback": "X Y", "title": "t", "pages": [{"type": "text", "text": "a"}]},
			  {"id": "e3", "icon": "minecraft:book", "title": "t", "pages": "x"},
			  {"id": "e4", "icon": "minecraft:book", "title": "t", "pages": [
			    {"type": "text", "text": "a", "pic": {"kind": "dust", "style": "pulsing"}},
			    {"type": "text", "text": "b", "pic": {"kind": "armor", "materials": {"Bad Mat": 1}}},
			    {"type": "text", "text": "c", "pic": {"kind": "item", "item": "no good"}},
			    {"type": "text", "text": "ok", "pic": {"kind": "armor", "materials": {"gold": 1}, "style": "pulsing"}}]}]}]}
			""";
		List<String> problems = new ArrayList<>();
		JournalBook book = JournalBook.parse(JsonParser.parseString(json).getAsJsonObject(), problems::add);
		assertEquals(2, book.categories().size());
		assertEquals(0, book.categories().get(0).entries().size());
		assertEquals(List.of("e4"), book.categories().get(1).entries().stream().map(JournalBook.Entry::id).toList());
		assertEquals(1, book.categories().get(1).entries().get(0).pages().size());
		JsonObject wrongRoot = JsonParser.parseString("{\"categories\": 5}").getAsJsonObject();
		assertEquals(0, JournalBook.parse(wrongRoot, problems::add).categories().size());
	}

	// ---- pagination ---------------------------------------------------------------------------------------------------

	/** A fake wrapper: words, at most 20 chars per line. */
	private static List<String> wrap(String s) {
		List<String> out = new ArrayList<>();
		String line = "";
		for (String word : s.split(" ")) {
			String next = line.isEmpty() ? word : line + " " + word;
			if (next.length() > 20 && !line.isEmpty()) {
				out.add(line);
				line = word;
			} else {
				line = next;
			}
		}
		if (!line.isEmpty()) {
			out.add(line);
		}
		return out;
	}

	/** {@code n} lines of exactly one 20-char word each (plus a distinct tail so lines never merge). */
	private static String lines(int n) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < n; i++) {
			sb.append(i == 0 ? "" : " ").append("abcdefghijklmnopqr").append(i % 10).append(i / 10);
		}
		return sb.toString();
	}

	private static final JournalBook.Pic PIC = new JournalBook.Pic(JournalBook.Pic.Kind.ITEM, Optional.of(Identifier.parse("minecraft:stick")),
		Map.of(), List.of(), Optional.empty(), false);

	private static List<Laid> layout(String body, Optional<JournalBook.Pic> pic) {
		return JournalLayout.layout(List.of(new Page.Text("k", pic)), key -> body, JournalBookTest::wrap);
	}

	@Test
	void longTextSplitsIntoThirteenThenFifteenLinePages() {
		List<Laid> pages = layout(lines(40), Optional.empty());
		assertEquals(3, pages.size());
		Laid.Lines first = (Laid.Lines) pages.get(0);
		Laid.Lines second = (Laid.Lines) pages.get(1);
		Laid.Lines third = (Laid.Lines) pages.get(2);
		assertEquals(13, first.lines().size());
		assertEquals(JournalLayout.TITLED_TOP, first.top());
		assertEquals(15, second.lines().size());
		assertEquals(JournalLayout.PLAIN_TOP, second.top());
		assertEquals(12, third.lines().size());
	}

	@Test
	void blankParagraphsKeepASingleBlankLine() {
		List<Laid> pages = JournalLayout.layout(List.of(new Page.Text("k", Optional.empty())), key -> "one\n\ntwo", JournalBookTest::wrap);
		List<JournalLayout.Line> lines = ((Laid.Lines) pages.get(0)).lines();
		assertEquals(List.of("one", "", "two"), lines.stream().map(JournalLayout.Line::text).toList());
	}

	@Test
	void picFoldsUnderTheTextWhenThirtySixPixelsRemain() {
		// Titled page, 3 lines: text ends at 36 + 33 = 69, 113 px remain: folds, 48 px wide (>= 58 remain).
		Laid.Lines roomy = (Laid.Lines) layout(lines(3), Optional.of(PIC)).get(0);
		assertTrue(roomy.pic().isPresent());
		assertEquals(48, JournalLayout.foldSize(roomy.used()));
		// 10 lines: ends at 146, 36 remain: folds exactly at the limit, 32 px.
		List<Laid> tight = layout(lines(10), Optional.of(PIC));
		assertEquals(1, tight.size());
		assertTrue(((Laid.Lines) tight.get(0)).pic().isPresent());
		assertEquals(32, JournalLayout.foldSize(((Laid.Lines) tight.get(0)).used()));
		// 11 lines: ends at 157, 25 remain: the picture becomes its own spot page.
		List<Laid> full = layout(lines(11), Optional.of(PIC));
		assertEquals(2, full.size());
		assertTrue(((Laid.Lines) full.get(0)).pic().isEmpty());
		assertTrue(full.get(1) instanceof Laid.Spot);
	}

	@Test
	void foldedPicIsCenteredInTheSpaceLeft() {
		assertEquals(48, JournalLayout.foldSize(100));
		assertEquals(32, JournalLayout.foldSize(130));
		assertEquals(100 + (82 - 48) / 2, JournalLayout.foldTop(100, 48));
	}

	@Test
	void recipeAndSpotPagesPassThroughAndTextAfterThemUsesPlainPages() {
		List<Laid> pages = JournalLayout.layout(List.of(new Page.Recipe("r"), new Page.Text("k", Optional.empty()),
			new Page.Spot(PIC, Optional.of("cap"))), key -> lines(20), JournalBookTest::wrap);
		assertTrue(pages.get(0) instanceof Laid.Recipe);
		assertEquals(15, ((Laid.Lines) pages.get(1)).lines().size());
		assertEquals(5, ((Laid.Lines) pages.get(2)).lines().size());
		assertTrue(pages.get(3) instanceof Laid.Spot);
	}

	@Test
	void runLaysEachEntryOnItsOwnTitledPage() {
		// Entries of 3, 40 and 2 lines: 1, 3 and 1 pages; each entry's first page uses the titled top.
		var bodies = List.of(lines(3), lines(40), lines(2));
		List<List<Page>> entries = List.of(
			List.of(new Page.Text("e0", Optional.empty())),
			List.of(new Page.Text("e1", Optional.empty())),
			List.of(new Page.Text("e2", Optional.empty())));
		JournalLayout.Run run = JournalLayout.layoutRun(entries, key -> bodies.get(key.charAt(1) - '0'), JournalBookTest::wrap, l -> true);
		assertEquals(5, run.pages().size());
		assertEquals(List.of(0, 1, 4), run.starts());
		assertEquals(List.of(1, 3, 1), run.counts());
		for (int start : run.starts()) {
			assertEquals(JournalLayout.TITLED_TOP, ((Laid.Lines) run.pages().get(start)).top());
		}
		assertEquals(JournalLayout.PLAIN_TOP, ((Laid.Lines) run.pages().get(2)).top());
		assertEquals(1, run.entryStartingAt(1));
		assertEquals(-1, run.entryStartingAt(2));
		assertEquals(2, run.entryStartingAt(4));
	}

	@Test
	void aLockedMiddleEntryIsLeftOutOfTheRun() {
		JournalBook.Icon icon = new JournalBook.Icon(Identifier.parse("minecraft:book"), Optional.empty());
		List<Page> pages = List.of(new Page.Text("k", Optional.empty()));
		JournalBook.Category cat = new JournalBook.Category("c", icon, JournalBook.Level.ZERO, "t", "i", List.of(
			new JournalBook.Entry("a", icon, JournalBook.Level.ZERO, "t", pages, false),
			new JournalBook.Entry("b", icon, new JournalBook.Level(5, ""), "t", pages, true),
			new JournalBook.Entry("c", icon, JournalBook.Level.ZERO, "t", pages, true)));
		List<Integer> unlocked = cat.run(0).stream().filter(i -> cat.entries().get(i).level().fixed() <= 0).toList();
		assertEquals(List.of(0, 2), unlocked);
		JournalLayout.Run run = JournalLayout.layoutRun(unlocked.stream().map(i -> cat.entries().get(i).pages()).toList(),
			key -> lines(2), JournalBookTest::wrap, l -> true);
		assertEquals(List.of(0, 1), run.starts());
		assertEquals(2, run.pages().size());
	}
}
