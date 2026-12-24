package io.github.mackle449.trimsgalore.trim;

import com.mojang.datafixers.util.Either;
import com.mojang.datafixers.util.Unit;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.mackle449.trimsgalore.TrimsGalore;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.codec.RegistryFixedCodec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * A trim style, loaded from {@code data/<ns>/trimsgalore/trim_style/<name>.json} into the synced dynamic registry
 * {@link #KEY}. {@code additive} is the item(s) that give dust this style at the mortar; {@code effect} is how it
 * looks (code, see {@link StyleEffect}); {@code description} names it in tooltips. {@code special} (optional,
 * default false; the effect must support it) means the additive alone, with no material, makes a special dust
 * whose trim takes its colors from the effect ({@link PaletteSource.None}). {@code params} (optional) declares the
 * ranges of the style's advanced options a trim may set in {@code style_params} ({@link StyleParams}).
 */
public record TrimStyle(Ingredient additive, StyleEffect effect, Component description, boolean special,
		Map<String, StyleParamSpec> params) {
	public static final ResourceKey<Registry<TrimStyle>> KEY = ResourceKey.createRegistryKey(TrimsGalore.id("trim_style"));

	/** The flag name before the rename to {@code special}; still accepted when reading. */
	public static final String LEGACY_UNCOLORED = "uncolored";

	public static final Codec<TrimStyle> DIRECT_CODEC = RecordCodecBuilder.<TrimStyle>create(i -> i.group(
		Ingredient.CODEC.fieldOf("additive").forGetter(TrimStyle::additive),
		StyleEffect.CODEC.fieldOf("effect").forGetter(TrimStyle::effect),
		ComponentSerialization.CODEC.fieldOf("description").forGetter(TrimStyle::description),
		Codec.BOOL.optionalFieldOf("special", false).forGetter(TrimStyle::special),
		Codec.BOOL.optionalFieldOf(LEGACY_UNCOLORED, false).forGetter(style -> false), // read only; never written
		// Step 1 declared these in every style JSON but never decoded them, so in game every style_params was clamped away.
		StyleParamSpec.MAP.optionalFieldOf("params", Map.of()).forGetter(TrimStyle::params)
	).apply(i, (additive, effect, description, special, legacy, params) -> new TrimStyle(additive, effect, description, special || legacy, params))).validate(style -> !style.special() || style.effect().supportsSpecial()
		? DataResult.success(style)
		: DataResult.error(() -> "special is not supported by effect " + style.effect().kind().id()));

	public TrimStyle {
		params = Map.copyOf(params);
	}

	public TrimStyle(Ingredient additive, StyleEffect effect, Component description, boolean special) {
		this(additive, effect, description, special, Map.of());
	}

	public TrimStyle(Ingredient additive, StyleEffect effect, Component description) {
		this(additive, effect, description, false);
	}

	/** A style by registry id: a plain id string on disk, which is what the trim and dust components store. */
	public static final Codec<Holder<TrimStyle>> CODEC = RegistryFixedCodec.create(KEY);
	public static final StreamCodec<RegistryFriendlyByteBuf, Holder<TrimStyle>> STREAM_CODEC = ByteBufCodecs.holderRegistry(KEY);

	/**
	 * The removed Glowing style's id. Old items and saves may still name it; it now reads as "glow on, no style"
	 * (migration in {@link #LENIENT} and {@link TrimStyleComponent#CODEC}; see architecture.md).
	 */
	public static final Identifier LEGACY_GLOWING_ID = TrimsGalore.id("glowing");

	/** Decodes only {@link #LEGACY_GLOWING_ID} (to unit); encodes it back. */
	public static final Codec<Unit> LEGACY_GLOWING = Identifier.CODEC
		.validate(id -> id.equals(LEGACY_GLOWING_ID) ? DataResult.success(id) : DataResult.error(() -> "not the legacy glowing style"))
		.xmap(id -> Unit.INSTANCE, unit -> LEGACY_GLOWING_ID);

	/** A style id as stored: left = the legacy glowing marker, right = a real style. */
	public static final Codec<Either<Unit, Holder<TrimStyle>>> LENIENT = Codec.either(LEGACY_GLOWING, CODEC);

	/** The "Glow" line on dust and trimmed armor with glow on. */
	public static final String GLOW_KEY = "item.trimsgalore.glow";

	/** The tooltip line for glow on. */
	public static Component glowLine() {
		return Component.translatable(GLOW_KEY).withStyle(ChatFormatting.GRAY);
	}

	/** The "Style: ..." line on dust and trimmed armor. */
	public static final String TOOLTIP_KEY = "item.trimsgalore.style";

	/** The "Special" line on dust that has a style and no material. */
	public static final String SPECIAL_KEY = "item.trimsgalore.special";
	/** The material line of a trim with no palette (special magma). */
	public static final String SPECIAL_MATERIAL_KEY = "item.trimsgalore.trim.special";

	/**
	 * The material line key of a special trim: {@code item.trimsgalore.trim.special.<style path>} for a
	 * {@code trimsgalore} style when the language has it (Magma for magmatic, Portal for gateway), else the generic
	 * {@link #SPECIAL_MATERIAL_KEY} (so {@code other:gateway} never claims to be Portal).
	 */
	public static String specialMaterialKey(java.util.Optional<net.minecraft.core.Holder<TrimStyle>> style) {
		return style.flatMap(net.minecraft.core.Holder::unwrapKey)
			.filter(k -> k.identifier().getNamespace().equals(io.github.mackle449.trimsgalore.TrimsGalore.MOD_ID))
			.map(k -> SPECIAL_MATERIAL_KEY + "." + k.identifier().getPath())
			.filter(net.minecraft.locale.Language.getInstance()::has)
			.orElse(SPECIAL_MATERIAL_KEY);
	}

	public Component tooltipLine() {
		return Component.translatable(TOOLTIP_KEY, description).withStyle(ChatFormatting.GRAY);
	}
}
