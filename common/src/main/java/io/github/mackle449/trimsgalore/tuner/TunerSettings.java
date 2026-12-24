package io.github.mackle449.trimsgalore.tuner;

import io.github.mackle449.trimsgalore.trim.StyleParams;
import io.github.mackle449.trimsgalore.trim.TrimStyle;
import io.github.mackle449.trimsgalore.trim.TrimStyleComponent;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents;
import io.github.mackle449.trimsgalore.trim.TunedDust;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/**
 * Everything but the palette that the Dust Tuner sets: style, glow and the style's advanced params. Params are
 * {@link #sanitized} against the style's declared ranges (lenient names, clamped, unknown dropped; none without a style)
 * whenever they come from outside (the client, a stack), so a tampered or stale value never reaches a stack unclamped.
 */
public record TunerSettings(Optional<Holder<TrimStyle>> style, boolean glow, Optional<StyleParams> params) {
	public static final TunerSettings NONE = new TunerSettings(Optional.empty(), false, Optional.empty());

	public static final StreamCodec<RegistryFriendlyByteBuf, TunerSettings> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.optional(TrimStyle.STREAM_CODEC), TunerSettings::style,
		ByteBufCodecs.BOOL, TunerSettings::glow,
		ByteBufCodecs.optional(StyleParams.STREAM_CODEC), TunerSettings::params,
		TunerSettings::new);

	/** These settings with params made lenient and clamped to the style (empty without a style or with nothing left). */
	public TunerSettings sanitized() {
		if (style.isEmpty() || params.isEmpty()) {
			return params.isEmpty() ? this : new TunerSettings(style, glow, Optional.empty());
		}
		if (!style.get().isBound()) {
			return this;
		}
		Optional<StyleParams> clean = StyleParams.sanitize(params.map(StyleParams::lenient), style.get().value().params());
		return new TunerSettings(style, glow, clean);
	}

	/**
	 * The settings a stack carries, for loading into the tuner: a dust's style, glow and (tuned) params. Empty if the stack is no dust.
	 */
	public static Optional<TunerSettings> of(ItemStack stack) {
		TrimStyleComponent dust = stack.get(TrimsGaloreComponents.STYLE.get());
		TunedDust tuned = stack.get(TrimsGaloreComponents.TUNED.get());
		if (dust != null || tuned != null || stack.has(TrimsGaloreComponents.DUST.get())) {
			Optional<Holder<TrimStyle>> style = dust == null ? Optional.empty() : dust.style();
			return Optional.of(new TunerSettings(style, dust != null && dust.glow(),
				tuned == null ? Optional.empty() : tuned.params()).sanitized());
		}
		return Optional.empty();
	}
}
