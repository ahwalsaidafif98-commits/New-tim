package io.github.mackle449.trimsgalore.client;

import io.github.mackle449.trimsgalore.item.TrimsGaloreItems;
import io.github.mackle449.trimsgalore.journal.JournalEntry;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import io.github.mackle449.trimsgalore.trim.TrimStyleComponent;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.trim.TunedDust;
import io.github.mackle449.trimsgalore.tuner.DustTuner;
import io.github.mackle449.trimsgalore.tuner.TunerSettings;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** The dust a journal entry saved, as an item (the station's preview and the tuner's Load picker show and use it). */
public final class JournalDusts {
	private JournalDusts() {
	}

	/** The entry's blend, tuned colors or special style, with its style and glow ({@code styles} resolves a style id). */
	public static ItemStack stack(JournalEntry entry, Function<Identifier, Optional<Holder<TrimStyle>>> styles) {
		Optional<Holder<TrimStyle>> style = entry.style().flatMap(styles);
		if (entry.palette() instanceof PaletteSource.Colors colors) {
			return DustTuner.tunedDust(colors.palette(), new TunerSettings(style, entry.glow(), entry.params()), 1);
		}
		ItemStack stack = new ItemStack(TrimsGaloreItems.TRIMMING_DUST.get());
		if (entry.palette() instanceof PaletteSource.Blend blend) {
			stack.set(TrimsGaloreComponents.DUST.get(), blend.composition());
		}
		if (style.isPresent() || entry.glow()) {
			stack.set(TrimsGaloreComponents.STYLE.get(), new TrimStyleComponent(style, entry.glow()));
		}
		if (entry.special() && style.isPresent() && entry.params().isPresent()) { // a special dust tuned at the tuner: params only
			stack.set(TrimsGaloreComponents.TUNED.get(), new TunedDust(Optional.empty(), entry.params()));
		}
		return stack;
	}
}
