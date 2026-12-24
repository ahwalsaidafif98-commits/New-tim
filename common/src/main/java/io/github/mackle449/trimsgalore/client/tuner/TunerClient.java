package io.github.mackle449.trimsgalore.client.tuner;

import io.github.mackle449.trimsgalore.client.render.BlendPaletteResolver;
import io.github.mackle449.trimsgalore.client.render.SpecialPresets;
import io.github.mackle449.trimsgalore.pricing.DustTuning;
import io.github.mackle449.trimsgalore.pricing.PigmentTable;
import io.github.mackle449.trimsgalore.pricing.PricingDataPayload;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.TrimPalette;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import io.github.mackle449.trimsgalore.tuner.DustTuners;
import java.util.Optional;
import io.github.mackle449.trimsgalore.platform.ClientServices;
import net.minecraft.core.Holder;

/** Client side of the Dust Tuner: its screen and the synced pricing data. */
public final class TunerClient {
	private TunerClient() {
	}

	public static void register() {
		ClientServices.RENDER.registerMenuScreen(DustTuners.MENU, DustTunerScreen::new);
		ClientServices.NETWORK.registerReceiver(PricingDataPayload.TYPE, payload -> {
			PigmentTable.setSynced(PigmentTable.of(payload.pigments()));
			DustTuning.setSynced(payload.tuning().withPerCraft(payload.easierRecipes()));
		});
	}

	/** The colors a palette source shows (client: palettes are resource-pack PNGs); empty if unreadable. */
	public static Optional<TrimPalette> colors(PaletteSource source, Optional<Holder<TrimStyle>> style) {
		return switch (source) {
			case PaletteSource.Colors c -> Optional.of(c.palette());
			case PaletteSource.Blend b -> BlendPaletteResolver.resolve(b.composition(), Optional.empty());
			case PaletteSource.Ref r -> BlendPaletteResolver.palette(r.paletteId());
			case PaletteSource.None n -> SpecialPresets.palette(n, style);
		};
	}
}
