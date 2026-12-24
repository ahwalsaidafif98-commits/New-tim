package io.github.mackle449.trimsgalore.trim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import org.junit.jupiter.api.Test;

class PaletteTooltipTest {
	private static final DataComponentGetter NONE = new DataComponentGetter() {
		@Override
		public <T> T get(net.minecraft.core.component.DataComponentType<? extends T> type) {
			return null;
		}
	};

	private static final TrimPalette PALETTE = TrimPalette.of(0xFF102030, 0xFF203040, 0xFF304050, 0xFF405060,
		0xFF506070, 0xFF607080, 0xFF708090, 0xFF8090A0);

	private static List<Component> lines(TrimsGaloreTrim trim, TooltipFlag flag) {
		List<Component> out = new ArrayList<>();
		Item.TooltipContext context = Item.TooltipContext.of(HolderLookup.Provider.create(java.util.stream.Stream.of()));
		trim.addToTooltip(context, out::add, flag, NONE);
		return out;
	}

	private static List<Integer> swatchColors(Component line) {
		List<Integer> colors = new ArrayList<>();
		for (Component part : line.getSiblings()) {
			assertEquals("\u25A0", part.getString());
			colors.add(part.getStyle().getColor().getValue());
		}
		return colors;
	}

	@Test
	void colorsTrimShowsEightSwatchesInOrder() {
		TrimsGaloreTrim trim = new TrimsGaloreTrim(new PatternSource.Design(TrimDesign.of(Cells.empty(), Cells.empty())),
			new PaletteSource.Colors(PALETTE), Optional.empty(), false);
		List<Component> lines = lines(trim, TooltipFlag.NORMAL);
		Component swatches = lines.stream().filter(l -> l.getSiblings().size() == TrimPalette.SIZE).findFirst().orElseThrow();
		assertEquals(PALETTE.colors().stream().map(c -> c & 0xFFFFFF).toList(), swatchColors(swatches));
		assertTrue(lines.stream().noneMatch(l -> l.getString().contains("#")), "hex codes only with advanced tooltips");
	}

	@Test
	void advancedTooltipsAddTheHexCodes() {
		TrimsGaloreTrim trim = new TrimsGaloreTrim(new PatternSource.Design(TrimDesign.of(Cells.empty(), Cells.empty())),
			new PaletteSource.Colors(PALETTE), Optional.empty(), false);
		List<Component> lines = lines(trim, TooltipFlag.ADVANCED);
		assertTrue(lines.stream().anyMatch(l -> l.getString().trim().equals(
			"#102030 #203040 #304050 #405060 #506070 #607080 #708090 #8090A0")), lines.toString());
	}

	@Test
	void tunedDustShowsSwatches() {
		List<Component> out = new ArrayList<>();
		new TunedDust(PALETTE, Optional.empty()).addToTooltip(Item.TooltipContext.EMPTY, out::add, TooltipFlag.NORMAL, NONE);
		assertEquals(2, out.size());
		assertEquals(TextColor.fromRgb(0x102030), out.get(1).getSiblings().getFirst().getStyle().getColor());
	}
}
