package io.github.mackle449.trimsgalore.client.grindstone;

import io.github.mackle449.trimsgalore.platform.ClientServices;
import io.github.mackle449.trimsgalore.grindstone.Grinding;
import io.github.mackle449.trimsgalore.grindstone.ShardRules;
import io.github.mackle449.trimsgalore.trim.PatternSource;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreTrim;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.GrindstoneScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;

/**
 * Warns on the grindstone screen what grinding a lone trimmed piece costs. An enchanted piece: only that its
 * enchantments are removed (that grind keeps the trim). Otherwise: the shards it gives (the server's
 * {@link ShardRules}, synced on join and reload) and a lost custom design. Drawn after the screen extracts its render
 * state (no mixin); the lines sit in the free area right of the input slots, above the inventory. Looks only: no
 * packets, no state.
 */
public final class GrindstoneHint {
	private static final int DARK_GRAY = 0xFF404040;
	private static final int RED = 0xFFA00000;
	/** Vanilla's grindstone panel is 176x166; the free strip right of the inputs starts here (panel-relative). */
	private static final int PANEL_W = 176;
	private static final int PANEL_H = 166;
	private static final int X = 62;
	private static final int Y = 57;
	private static final int WIDTH = 108;

	private GrindstoneHint() {
	}

	/** A hint line and its text color. */
	public record Line(Component text, int color) {
	}

	/** The lines for these two grindstone inputs; empty unless a lone trimmed piece or trim template is in. */
	public static List<Line> lines(ItemStack first, ItemStack second) {
		List<Line> lines = new ArrayList<>();
		ItemStack template = Grinding.loneTemplate(first, second);
		if (!template.isEmpty()) {
			int shards = ShardRules.synced().templateAmount(template);
			if (shards > 0) {
				lines.add(new Line(Component.translatable("screen.trimsgalore.grindstone.template_shards", shards), DARK_GRAY));
				lines.add(new Line(Component.translatable("screen.trimsgalore.grindstone.template_destroyed"), RED));
				if (template.has(TrimsGaloreComponents.DESIGN.get())) {
					lines.add(new Line(Component.translatable("screen.trimsgalore.grindstone.design_lost"), RED));
				}
			}
			return lines;
		}
		ItemStack piece = Grinding.loneTrimmedPiece(first, second);
		if (piece.isEmpty()) {
			return lines;
		}
		if (Grinding.hasRemovableEnchantment(piece)) {
			lines.add(new Line(Component.translatable("screen.trimsgalore.grindstone.enchantments_removed"), RED));
			return lines;
		}
		int shards = ShardRules.synced().amount(piece);
		if (shards > 0) {
			lines.add(new Line(Component.translatable("screen.trimsgalore.grindstone.shards", shards), DARK_GRAY));
		}
		TrimsGaloreTrim ours = piece.get(TrimsGaloreComponents.TRIM.get());
		if (ours != null && ours.pattern() instanceof PatternSource.Design) {
			lines.add(new Line(Component.translatable("screen.trimsgalore.grindstone.design_lost"), RED));
		}
		return lines;
	}

	public static void register() {
		ClientServices.EVENTS.onScreenAfterInit(screen -> {
			if (screen instanceof GrindstoneScreen grindstone) {
				ClientServices.EVENTS.afterScreenExtract(screen, (s, g, mouseX, mouseY, delta) -> {
					GrindstoneMenu menu = grindstone.getMenu();
					List<Line> lines = lines(menu.getSlot(0).getItem(), menu.getSlot(1).getItem());
					int left = (s.width - PANEL_W) / 2 + X;
					int top = (s.height - PANEL_H) / 2 + Y;
					var font = Minecraft.getInstance().font;
					for (int i = 0; i < lines.size(); i++) {
						Line line = lines.get(i);
						float scale = Math.min(1f, WIDTH / (float) font.width(line.text()));
						g.pose().pushMatrix();
						g.pose().translate(left, top + i * 9);
						g.pose().scale(scale, scale);
						g.text(font, line.text(), 0, 0, line.color(), false);
						g.pose().popMatrix();
					}
				});
			}
		});
	}
}
