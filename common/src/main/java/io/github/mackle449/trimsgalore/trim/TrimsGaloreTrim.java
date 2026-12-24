package io.github.mackle449.trimsgalore.trim;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Util;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipProvider;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.equipment.trim.TrimPattern;

/** Value of the {@code trimsgalore:trim} component. {@code style} is serialized as a plain style id, as it always was. */
public record TrimsGaloreTrim(PatternSource pattern, PaletteSource palette, Optional<Holder<TrimStyle>> style, boolean glow,
		Optional<StyleParams> styleParams) implements TooltipProvider {
	/**
	 * {@code glow} is optional (missing = false); the removed Glowing style's id reads as glow true with no style.
	 * {@code style_params} is optional (missing = the style's defaults) and is clamped to the style's declared ranges
	 * on decode ({@link #sanitized()}), so old trims decode unchanged.
	 */
	public static final Codec<TrimsGaloreTrim> CODEC = RecordCodecBuilder.create(i -> i.group(
		PatternSource.CODEC.fieldOf("pattern").forGetter(TrimsGaloreTrim::pattern),
		PaletteSource.CODEC.fieldOf("palette").forGetter(TrimsGaloreTrim::palette),
		TrimStyle.LENIENT.optionalFieldOf("style").forGetter(t -> t.style().map(Either::right)),
		Codec.BOOL.optionalFieldOf("glow", false).forGetter(TrimsGaloreTrim::glow),
		StyleParams.CODEC.optionalFieldOf("style_params").forGetter(TrimsGaloreTrim::styleParams)
	).apply(i, (pattern, palette, style, glow, params) -> {
		TrimStyleComponent stored = TrimStyleComponent.fromStored(style, glow);
		return new TrimsGaloreTrim(pattern, palette, stored.style(), stored.glow(), params).sanitized();
	}));

	public static final StreamCodec<RegistryFriendlyByteBuf, TrimsGaloreTrim> STREAM_CODEC = StreamCodec.composite(
		PatternSource.STREAM_CODEC, TrimsGaloreTrim::pattern,
		PaletteSource.STREAM_CODEC, TrimsGaloreTrim::palette,
		ByteBufCodecs.optional(TrimStyle.STREAM_CODEC), TrimsGaloreTrim::style,
		ByteBufCodecs.BOOL, TrimsGaloreTrim::glow,
		ByteBufCodecs.optional(StyleParams.STREAM_CODEC), TrimsGaloreTrim::styleParams,
		(pattern, palette, style, glow, params) -> new TrimsGaloreTrim(pattern, palette, style, glow, params).sanitized());

	/** A trim with default style settings. */
	public TrimsGaloreTrim(PatternSource pattern, PaletteSource palette, Optional<Holder<TrimStyle>> style, boolean glow) {
		this(pattern, palette, style, glow, Optional.empty());
	}

	/**
	 * This with {@code style_params} clamped to the style's declared ranges (dropped without a style). Params of a style
	 * that is not resolved yet (a bare registry reference during early loading) are kept as they are.
	 */
	public TrimsGaloreTrim sanitized() {
		if (styleParams.isEmpty()) {
			return this;
		}
		Optional<StyleParams> clean;
		if (style.isEmpty()) {
			clean = Optional.empty();
		} else if (!style.get().isBound()) {
			return this;
		} else {
			clean = StyleParams.sanitize(styleParams, style.get().value().params());
		}
		return clean.equals(styleParams) ? this : new TrimsGaloreTrim(pattern, palette, style, glow, clean);
	}

	/** A trim with glow off. */
	public TrimsGaloreTrim(PatternSource pattern, PaletteSource palette, Optional<Holder<TrimStyle>> style) {
		this(pattern, palette, style, false);
	}

	/** A trim with a registered pattern (the only kind before designs), glow off. */
	public TrimsGaloreTrim(Holder<TrimPattern> pattern, PaletteSource palette, Optional<Holder<TrimStyle>> style) {
		this(new PatternSource.Vanilla(pattern), palette, style, false);
	}

	/** Pattern line for a design without a name. */
	public static final String DESIGN_KEY = "item.trimsgalore.trim.design";

	/** Material line for a {@code Colors} palette. */
	public static final String CUSTOM_KEY = "item.trimsgalore.trim.custom";

	private static final Component UPGRADE_TITLE = Component.translatable(
		Util.makeDescriptionId("item", Identifier.withDefaultNamespace("smithing_template.upgrade"))).withStyle(ChatFormatting.GRAY);

	/**
	 * Vanilla-style lines: the "Armor Trim:" header, the pattern, then the material. Blend lists the composition
	 * (as the dust tooltip does) in the largest material's style; Ref names the material whose palette it is, if any;
	 * Colors is "Custom" plus its swatches; None (special) is "Material: Magma".
	 */
	@Override
	public void addToTooltip(Item.TooltipContext context, Consumer<Component> consumer, TooltipFlag flag, DataComponentGetter components) {
		Optional<? extends HolderLookup.RegistryLookup<TrimMaterial>> registry = context.registries().lookup(Registries.TRIM_MATERIAL);
		consumer.accept(UPGRADE_TITLE);
		switch (palette) {
			case PaletteSource.Blend blend -> {
				Optional<Holder<TrimMaterial>> largest = largest(blend.composition(), registry);
				consumer.accept(patternLine(largest));
				Style style = largest.map(h -> h.value().description().getStyle()).orElse(Style.EMPTY);
				List<Component> lines = new ArrayList<>();
				blend.composition().addToTooltip(context, lines::add, flag, components);
				for (Component line : lines) {
					consumer.accept(CommonComponents.space().withStyle(style).append(line));
				}
			}
			case PaletteSource.Ref ref -> {
				Optional<Holder<TrimMaterial>> material = registry.flatMap(r -> r.listElements()
					.filter(h -> h.value().paletteId().equals(ref.paletteId()))
					.findFirst().map(h -> (Holder<TrimMaterial>) h));
				consumer.accept(patternLine(material));
				material.ifPresent(h -> consumer.accept(CommonComponents.space().append(h.value().description())));
			}
			case PaletteSource.None none -> {
				consumer.accept(patternLine(Optional.empty()));
				consumer.accept(CommonComponents.space().append(Component.translatable(TrimStyle.specialMaterialKey(style)).withStyle(ChatFormatting.GRAY)));
			}
			case PaletteSource.Colors colors -> {
				consumer.accept(patternLine(Optional.empty()));
				consumer.accept(CommonComponents.space().append(Component.translatable(CUSTOM_KEY).withStyle(ChatFormatting.GRAY)));
				colors.palette().addToTooltip(consumer, flag);
			}
		}
		style.ifPresent(s -> consumer.accept(s.value().tooltipLine()));
		if (glow) {
			consumer.accept(TrimStyle.glowLine());
		}
	}

	private Component patternLine(Optional<Holder<TrimMaterial>> material) {
		Component name = switch (pattern) {
			case PatternSource.Vanilla v -> material.map(v.pattern().value()::copyWithStyle).orElseGet(() -> v.pattern().value().description());
			case PatternSource.Design d -> {
				Component title = d.design().name().<Component>map(Component::literal).orElseGet(() -> Component.translatable(DESIGN_KEY));
				yield material.<Component>map(m -> title.copy().withStyle(m.value().description().getStyle())).orElse(title);
			}
		};
		return CommonComponents.space().append(name);
	}

	/** The heaviest resolvable material (ties: first key). */
	private static Optional<Holder<TrimMaterial>> largest(
			DustComposition composition, Optional<? extends HolderLookup.RegistryLookup<TrimMaterial>> registry) {
		if (registry.isEmpty()) {
			return Optional.empty();
		}
		Optional<Holder<TrimMaterial>> best = Optional.empty();
		int bestWeight = 0;
		for (Map.Entry<ResourceKey<TrimMaterial>, Integer> e : composition.weights().entrySet()) {
			Optional<Holder<TrimMaterial>> holder = registry.get().get(e.getKey()).map(h -> (Holder<TrimMaterial>) h);
			if (holder.isPresent() && e.getValue() > bestWeight) {
				best = holder;
				bestWeight = e.getValue();
			}
		}
		return best;
	}
}
