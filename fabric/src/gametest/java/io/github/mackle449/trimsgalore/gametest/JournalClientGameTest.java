package io.github.mackle449.trimsgalore.gametest;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.client.journal.JournalScreen;
import io.github.mackle449.trimsgalore.client.render.PixelImage;
import io.github.mackle449.trimsgalore.item.TrimmingJournalItem;
import io.github.mackle449.trimsgalore.item.TrimsGaloreItems;
import io.github.mackle449.trimsgalore.journal.Journal;
import io.github.mackle449.trimsgalore.journal.JournalData;
import io.github.mackle449.trimsgalore.journal.JournalEntry;
import io.github.mackle449.trimsgalore.knowledge.Knowledge;
import io.github.mackle449.trimsgalore.knowledge.KnowledgeLevels;
import io.github.mackle449.trimsgalore.trim.DustComposition;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.trim.TrimMaterials;

/**
 * Screenshots of the trimming journal for review by eye at knowledge 18: the home contents, a chapter contents page,
 * entries (Echoing, Voided, Writing and Copying, Glowing Dust, Copying Templates), the saved-dust and saved-design pages and
 * three saved-dust detail pages. The book is one continuous list of pages. Assertions are light: the item's use opens
 * a {@link JournalScreen}, the synced levels reach the client, the saved dust reaches the client, "Save held dust"
 * really saves on the server, the shots differ from one another, and real clicks walk the book (next from home reaches
 * a chapter page, a chapter's link opens its entry, the Saved designs link, the next arrow turns one page).
 * Written to {@code build/run/clientGameTest/journal-screenshots}. Local only (not part of {@code ./gradlew build}).
 */
public class JournalClientGameTest implements FabricClientGameTest {
	private static final int WINDOW_W = 1920;
	private static final int WINDOW_H = 1080;
	private static final int GUI_SCALE = 4;
	private static final int KNOWLEDGE = 18;

	private final List<String> failures = new ArrayList<>();
	private final List<String> notes = new ArrayList<>();

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			try {
				run(context, world);
			} finally {
				context.runOnClient(mc -> mc.options.guiScale().set(0));
			}
		}
		String report = String.join("; ", notes);
		System.out.println("[Journal] " + report);
		if (!failures.isEmpty()) {
			throw new AssertionError("Journal FAILED: " + failures.size() + " problem(s). " + report + "\n  " + String.join("\n  ", failures));
		}
	}

	private static ItemStack dust(java.util.Map<net.minecraft.resources.ResourceKey<net.minecraft.world.item.equipment.trim.TrimMaterial>, Integer> weights) {
		ItemStack dust = new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get());
		dust.set(TrimsGaloreComponents.DUST.get(), DustComposition.create(weights).getOrThrow());
		return dust;
	}

	private static JournalEntry entry(String name, PaletteSource palette, String style, boolean glow, List<Identifier> parts, String additive) {
		return new JournalEntry(name, palette, Optional.ofNullable(style).map(TrimsGalore::id), glow, parts,
			Optional.ofNullable(additive).map(Identifier::withDefaultNamespace));
	}

	private void run(ClientGameTestContext context, TestSingleplayerContext world) {
		Path dir = FabricLoader.getInstance().getGameDir().resolve("journal-screenshots");
		world.getServer().runCommand("gamemode survival @p");
		context.runOnClient(mc -> {
			if (!mc.gui.hud.isHidden()) {
				mc.gui.hud.toggle();
			}
		});

		// Saved dusts: some written straight into the attachment (with mortar parts, a tuned palette and a portal style
		// above the player's knowledge), the rest through the real save path.
		world.getServer().runOnServer(server -> {
			ServerPlayer player = server.getPlayerList().getPlayers().get(0);
			Knowledge.setLevel(player, KNOWLEDGE);
			player.getInventory().add(new ItemStack(TrimsGaloreItems.TRIMMING_JOURNAL.get()));
			Identifier gold = Identifier.withDefaultNamespace("gold_ingot");
			Identifier redstone = Identifier.withDefaultNamespace("redstone");
			Identifier lapis = Identifier.withDefaultNamespace("lapis_lazuli");
			DustComposition mixed = DustComposition.create(java.util.Map.of(TrimMaterials.GOLD, 280, TrimMaterials.REDSTONE, 560)).getOrThrow();
			JournalData data = JournalData.EMPTY
				.with(entry("Ember", new PaletteSource.Blend(mixed), "magmatic", false, List.of(), null))
				.with(entry("Sunset Mix", new PaletteSource.Blend(mixed), null, false, List.of(gold, redstone, redstone), null))
				.with(entry("Slime Gold", new PaletteSource.Blend(DustComposition.of(TrimMaterials.GOLD)), "slime", false,
					List.of(gold), "slime_ball"))
				.with(entry("Tuned Lapis", new PaletteSource.Colors(TrimPalette.of(0xFFE8F0FF, 0xFFB5C8F5, 0xFF8AA6EA, 0xFF5E80D6, 0xFF3F5FBA,
					0xFF2B4596, 0xFF1D3073, 0xFF121E4D)), "twinkling", false, List.of(), null))
				.with(entry("Portal Glow", new PaletteSource.Blend(DustComposition.of(TrimMaterials.AMETHYST)), "gateway", true, List.of(), null));
			Journal.DATA.set(player, data);
			player.setItemInHand(InteractionHand.OFF_HAND, dust(java.util.Map.of(TrimMaterials.DIAMOND, 840)));
		});
		context.waitTicks(10);

		// Opening: the item's client hook, as using the journal runs it.
		context.runOnClient(mc -> TrimmingJournalItem.clientOpener.run());
		context.waitForScreen(JournalScreen.class);
		context.getInput().resizeWindow(WINDOW_W, WINDOW_H);
		context.runOnClient(mc -> mc.options.guiScale().set(GUI_SCALE));
		context.waitTicks(10);
		context.runOnClient(mc -> mc.resizeGui());
		context.waitTicks(5);
		if (!context.computeOnClient(mc -> mc.gui.screen() instanceof JournalScreen)) {
			failures.add("using the journal did not open a JournalScreen");
			return;
		}
		int slimeLevel = context.computeOnClient(mc -> KnowledgeLevels.synced().styleLevel());
		notes.add("synced styles level " + slimeLevel);
		if (slimeLevel != 6) {
			failures.add("the knowledge levels were not synced to the client (styles " + slimeLevel + ")");
		}
		int clientSaved = context.computeOnClient(mc -> Journal.data(mc.player).size());
		if (clientSaved != 5) {
			failures.add("saved dusts did not sync to the client: " + clientSaved);
		}

		PixelImage contents = shot(context, dir, "journal_home", s -> s.goHome());
		shot(context, dir, "journal_chapter_styles", s -> s.goCategory("styles"));
		shot(context, dir, "journal_entry_echoing", s -> s.goEntry("styles", "echoing"));
		// Its enlarged example chestplate: stars as fine as a slot icon's.
		shot(context, dir, "journal_entry_voided", s -> s.goEntry("styles", "voided"));
		shot(context, dir, "journal_entry_write_1", s -> s.goEntry("station", "write"));
		shot(context, dir, "journal_entry_write_2", s -> s.goSpread(s.position() + 1));
		shot(context, dir, "journal_entry_saved_dusts", s -> s.goEntry("journal", "saved_dusts"));
		shot(context, dir, "journal_run_1", s -> s.goEntry("journal", "knowledge"));
		shot(context, dir, "journal_run_2", s -> s.goSpread(s.position() + 1));
		shot(context, dir, "journal_chapter_extras", s -> s.goCategory("extras"));
		shot(context, dir, "journal_entry_coal", s -> s.goEntry("extras", "coal"));
		shot(context, dir, "journal_entry_glow", s -> s.goEntry("extras", "glow"));
		shot(context, dir, "journal_entry_copies", s -> s.goEntry("extras", "copies"));
		shot(context, dir, "journal_chapter_tuner", s -> s.goCategory("tuner"));
		shot(context, dir, "journal_entry_retune", s -> s.goEntry("tuner", "retune"));
		// The Recipes chapter's mortar pages (the right-hand page of each entry), for the mod-page gallery.
		for (String page : List.of("dust/mortar", "dust/grinding", "extras/glow", "styles/slime", "styles/pulsing", "styles/twinkling",
			"styles/magmatic", "styles/echoing", "styles/gateway", "styles/voided")) {
			String[] id = page.split("/");
			context.getInput().setCursorPos(0, 0); // no hover tooltip in the picture
			shot(context, dir, "journal_recipe_" + id[1], s -> {
				if (!s.goEntry(id[0], id[1])) {
					failures.add("no journal entry " + page);
				}
				if (id[1].equals("grinding")) {
					s.goSpread(s.position() + 1); // its text fills two pages; the recipe follows
				}
			});
		}
		PixelImage dusts = shot(context, dir, "journal_saved_dusts", s -> s.goDusts());
		shot(context, dir, "journal_saved_designs", s -> s.goDesigns());
		String lastView = context.computeOnClient(mc -> {
			JournalScreen screen = (JournalScreen) mc.gui.screen();
			screen.goSpread(screen.spreads() - 1);
			return screen.view();
		});
		if (!lastView.startsWith("DESIGNS")) {
			failures.add("the last page of the book should be the saved designs, got " + lastView);
		}
		String dustsView = context.computeOnClient(mc -> {
			((JournalScreen) mc.gui.screen()).goDusts();
			return ((JournalScreen) mc.gui.screen()).view();
		});
		if (!dustsView.startsWith("DUSTS")) {
			failures.add("goDusts did not reach the saved dusts: " + dustsView);
		}
		shot(context, dir, "journal_entry_tree", s -> {
			s.goDusts();
			s.openEntry(1);
		});
		shot(context, dir, "journal_entry_mortar_styled", s -> {
			s.goDusts();
			s.openEntry(2);
		});
		shot(context, dir, "journal_entry_tuned", s -> {
			s.goDusts();
			s.openEntry(3);
		});

		long differing = PixelImage.compareRegion(contents, 0, 0, dusts, 0, 0, Math.min(contents.width(), dusts.width()), Math.min(contents.height(), dusts.height())).mismatches();
		notes.add("contents vs saved dusts: " + differing + " px differ");
		if (differing <= 0) {
			failures.add("the contents and saved-dust spreads look the same");
		}

		// "Save held dust" through the screen: the diamond dust in the offhand is saved on the server, nothing consumed.
		context.runOnClient(mc -> ((JournalScreen) mc.gui.screen()).goDusts());
		context.runOnClient(mc -> ((JournalScreen) mc.gui.screen()).pressSave());
		context.waitTicks(10);
		int serverSaved = world.getServer().computeOnServer(server -> Journal.data(server.getPlayerList().getPlayers().get(0)).size());
		int offhand = world.getServer().computeOnServer(server -> server.getPlayerList().getPlayers().get(0).getItemInHand(InteractionHand.OFF_HAND).getCount());
		notes.add("saved after the button: " + serverSaved);
		if (serverSaved != 6 || offhand != 1) {
			failures.add("Save held dust: server journal " + serverSaved + " (want 6), offhand count " + offhand + " (want 1)");
		}
		shot(context, dir, "journal_saved_dusts_after_save", s -> s.goDusts());

		// Real mouse input, through the whole book: next from home, a chapter's entry link, the saved-designs link, a page turn.
		context.runOnClient(mc -> ((JournalScreen) mc.gui.screen()).goHome());
		context.waitTicks(3);
		click(context, 290, 194, InputConstants.MOUSE_BUTTON_LEFT);
		String afterNext = view(context);
		notes.add("next from home: " + afterNext);
		if (!afterNext.startsWith("CHAPTER ")) {
			failures.add("next from the home page should reach a chapter's contents page: " + afterNext);
		}
		click(context, 174 + 30, 36 + 6, InputConstants.MOUSE_BUTTON_LEFT);
		String afterEntryLink = view(context);
		notes.add("after clicking the first entry link: " + afterEntryLink);
		if (!afterEntryLink.startsWith("ENTRY ")) {
			failures.add("clicking a chapter's entry link did not open the entry: " + afterEntryLink);
		}
		context.runOnClient(mc -> ((JournalScreen) mc.gui.screen()).goHome());
		context.waitTicks(3);
		click(context, 174 + 30, 34 + 7 * 16 + 4 + 16 + 6, InputConstants.MOUSE_BUTTON_LEFT);
		String afterDesigns = view(context);
		notes.add("after clicking Saved designs: " + afterDesigns);
		if (!afterDesigns.startsWith("DESIGNS")) {
			failures.add("clicking the Saved designs link did not open the designs: " + afterDesigns);
		}
		context.runOnClient(mc -> ((JournalScreen) mc.gui.screen()).goEntry("station", "write"));
		context.waitTicks(3);
		int before = context.computeOnClient(mc -> ((JournalScreen) mc.gui.screen()).position());
		click(context, 290, 194, InputConstants.MOUSE_BUTTON_LEFT);
		int after = context.computeOnClient(mc -> ((JournalScreen) mc.gui.screen()).position());
		notes.add("next arrow: " + before + " -> " + after);
		if (after != before + 1) {
			failures.add("clicking the next-page arrow did not turn one page: " + before + " -> " + after);
		}
		click(context, 28, 194, InputConstants.MOUSE_BUTTON_LEFT);
		int back = context.computeOnClient(mc -> ((JournalScreen) mc.gui.screen()).position());
		if (back != before) {
			failures.add("clicking the previous-page arrow did not turn back: " + after + " -> " + back);
		}
		notes.add("screenshots in " + dir);
	}

	private String view(ClientGameTestContext context) {
		return context.computeOnClient(mc -> ((JournalScreen) mc.gui.screen()).view());
	}

	/** Moves the real cursor to book units (bx, by) and clicks {@code button} (an InputConstants.MOUSE_BUTTON_* id; 26.3 LEFT=1). */
	private void click(ClientGameTestContext context, int bx, int by, int button) {
		double[] p = context.computeOnClient(mc -> {
			double[] s = ((JournalScreen) mc.gui.screen()).screenPos(bx, by);
			double g = mc.getWindow().getGuiScale();
			return new double[] {s[0] * g, s[1] * g};
		});
		context.getInput().setCursorPos(p[0], p[1]);
		context.waitTicks(2);
		context.getInput().pressMouse(button);
		context.waitTicks(3);
	}

	private PixelImage shot(ClientGameTestContext context, Path dir, String name, java.util.function.Consumer<JournalScreen> navigate) {
		context.runOnClient(mc -> navigate.accept((JournalScreen) mc.gui.screen()));
		context.waitTicks(8);
		Path file = context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix().withDestinationDir(dir));
		try (InputStream in = Files.newInputStream(file); NativeImage image = NativeImage.read(in)) {
			int[] argb = new int[image.getWidth() * image.getHeight()];
			for (int y = 0; y < image.getHeight(); y++) {
				for (int x = 0; x < image.getWidth(); x++) {
					argb[y * image.getWidth() + x] = image.getPixel(x, y);
				}
			}
			return new PixelImage(image.getWidth(), image.getHeight(), argb);
		} catch (IOException e) {
			throw new IllegalStateException("Cannot read screenshot " + file, e);
		}
	}
}
