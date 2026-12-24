package io.github.mackle449.trimsgalore.trim;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipProvider;

/**
 * Value of {@code trimsgalore:tuned} on dust made at the Dust Tuner: its own 8 colors and the style's advanced
 * settings. A special dust modified at the tuner stays special: no palette (its style's preset supplies the colors,
 * as {@link PaletteSource.None}), only params. The style and glow stay in {@code trimsgalore:style}; tuned dust has no {@code trimsgalore:dust}
 * composition, so the mortar, the styling, glow and special recipes reject it (tuned dust is final). Smithing gives
 * {@link PaletteSource.Colors} with these params. Stacks only with identical tuning (plain component equality).
 *
 * @param palette the dust's colors (opaque; the design's own shades)
 * @param params  the style's advanced settings; empty = the style's standard look
 */
public record TunedDust(Optional<TrimPalette> palette, Optional<StyleParams> params) implements TooltipProvider {
	public static final String TOOLTIP_KEY = "item.trimsgalore.trimming_dust.tuned";

	public static final Codec<TunedDust> CODEC = RecordCodecBuilder.create(i -> i.group(
		TrimPalette.CODEC.optionalFieldOf("palette").forGetter(TunedDust::palette),
		StyleParams.CODEC.optionalFieldOf("params").forGetter(TunedDust::params)
	).apply(i, TunedDust::new));

	public static final StreamCodec<RegistryFriendlyByteBuf, TunedDust> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.optional(TrimPalette.STREAM_CODEC), TunedDust::palette,
		ByteBufCodecs.optional(StyleParams.STREAM_CODEC), TunedDust::params,
		TunedDust::new);

	public TunedDust {
		params = params.filter(p -> !p.values().isEmpty());
	}

	/** Tuned dust with its own colors. */
	public TunedDust(TrimPalette palette, Optional<StyleParams> params) {
		this(Optional.of(palette), params);
	}

	/**
	 * True if {@code dust} is special (its style's preset supplies the colors): a style, no composition, and no tuned
	 * palette (never tuned, or a special dust modified at the tuner).
	 */
	public static boolean isSpecial(net.minecraft.world.item.ItemStack dust) {
		TrimStyleComponent style = dust.get(TrimsGaloreComponents.STYLE.get());
		TunedDust tuned = dust.get(TrimsGaloreComponents.TUNED.get());
		return style != null && style.style().isPresent() && !dust.has(TrimsGaloreComponents.DUST.get())
			&& (tuned == null || tuned.palette().isEmpty());
	}

	@Override
	public void addToTooltip(Item.TooltipContext context, Consumer<Component> consumer, TooltipFlag flag, DataComponentGetter components) {
		consumer.accept(Component.translatable(TOOLTIP_KEY).withStyle(ChatFormatting.GRAY));
		palette.ifPresent(p -> p.addToTooltip(consumer, flag));
	}
}
