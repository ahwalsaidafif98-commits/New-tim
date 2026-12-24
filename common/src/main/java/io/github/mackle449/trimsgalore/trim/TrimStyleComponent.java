package io.github.mackle449.trimsgalore.trim;

import com.mojang.datafixers.util.Either;
import com.mojang.datafixers.util.Unit;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipProvider;

/**
 * Value of {@code trimsgalore:style} on dust: its optional style and its glow flag. Dust with this and no
 * {@code trimsgalore:dust} is special dust (it must then have a style), and its tooltip says so.
 * Serialized as the style's plain id when there is a style and no glow (as it always was), else as
 * {@code {style?, glow?}}; the removed Glowing style's id reads as {@code glow = true} with no style.
 */
public record TrimStyleComponent(Optional<Holder<TrimStyle>> style, boolean glow) implements TooltipProvider {
	private static final Codec<TrimStyleComponent> OBJECT = RecordCodecBuilder.create(i -> i.group(
		TrimStyle.LENIENT.optionalFieldOf("style").forGetter(c -> c.style().map(Either::right)),
		Codec.BOOL.optionalFieldOf("glow", false).forGetter(TrimStyleComponent::glow)
	).apply(i, TrimStyleComponent::fromStored));

	private static final Codec<TrimStyleComponent> PRIMARY = Codec.either(TrimStyle.CODEC, OBJECT).xmap(
		e -> e.map(TrimStyleComponent::new, c -> c),
		c -> c.glow() || c.style().isEmpty() ? Either.right(c) : Either.left(c.style().get()));

	public static final Codec<TrimStyleComponent> CODEC = Codec.withAlternative(PRIMARY,
		TrimStyle.LEGACY_GLOWING.xmap(unit -> new TrimStyleComponent(Optional.empty(), true), c -> Unit.INSTANCE));

	public static final StreamCodec<RegistryFriendlyByteBuf, TrimStyleComponent> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.optional(TrimStyle.STREAM_CODEC), TrimStyleComponent::style,
		ByteBufCodecs.BOOL, TrimStyleComponent::glow,
		TrimStyleComponent::new);

	/** A style with glow off. */
	public TrimStyleComponent(Holder<TrimStyle> style) {
		this(Optional.of(style), false);
	}

	/** Reads a stored style id (possibly the legacy Glowing marker) and the glow field. */
	public static TrimStyleComponent fromStored(Optional<Either<Unit, Holder<TrimStyle>>> stored, boolean glow) {
		boolean legacy = stored.map(e -> e.left().isPresent()).orElse(false);
		return new TrimStyleComponent(stored.flatMap(e -> e.right()), glow || legacy);
	}

	public TrimStyleComponent withGlow(boolean glow) {
		return new TrimStyleComponent(style, glow);
	}

	@Override
	public void addToTooltip(Item.TooltipContext context, Consumer<Component> consumer, TooltipFlag flag, DataComponentGetter components) {
		if (style.isPresent() && components.get(TrimsGaloreComponents.DUST.get()) == null
				&& (components.get(TrimsGaloreComponents.TUNED.get()) == null || components.get(TrimsGaloreComponents.TUNED.get()).palette().isEmpty())) {
			consumer.accept(Component.translatable(TrimStyle.SPECIAL_KEY).withStyle(ChatFormatting.GRAY));
		}
		style.ifPresent(s -> consumer.accept(s.value().tooltipLine()));
		if (glow) {
			consumer.accept(TrimStyle.glowLine());
		}
	}
}
