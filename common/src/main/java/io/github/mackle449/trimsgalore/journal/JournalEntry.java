package io.github.mackle449.trimsgalore.journal;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.StyleParams;
import io.github.mackle449.trimsgalore.trim.TrimDesign;
import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

/**
 * One saved dust: its look and a name. Registry-free (styles and mortar parts are plain ids), so the codecs are pure.
 *
 * @param name     {@link TrimDesign#cleanName} form, 1 to {@link TrimDesign#MAX_NAME_LENGTH} characters
 * @param palette  {@code Blend} (a mortar or material dust), {@code Colors} (a tuned palette) or {@code None}
 *                 (special: the style supplies the colors, so a style is required); never {@code Ref}
 * @param style    the style's registry id, if any
 * @param parts    the mortar parts (item ids, at most {@link #MAX_PARTS}) when known, for the crafting tree; else empty
 * @param additive the additive item that styled it, when known
 * @param params   a tuned dust's Advanced settings (as {@code trimsgalore:tuned} stores them); empty = the style's standard look
 */
public record JournalEntry(String name, PaletteSource palette, Optional<Identifier> style, boolean glow,
		List<Identifier> parts, Optional<Identifier> additive, Optional<StyleParams> params) {
	public static final int MAX_PARTS = 8;

	public JournalEntry {
		parts = List.copyOf(parts);
		params = params.filter(p -> !p.values().isEmpty());
	}

	/** An entry without Advanced params (everything saved before they were kept). */
	public JournalEntry(String name, PaletteSource palette, Optional<Identifier> style, boolean glow,
			List<Identifier> parts, Optional<Identifier> additive) {
		this(name, palette, style, glow, parts, additive, Optional.empty());
	}

	private static final Codec<JournalEntry> RAW = RecordCodecBuilder.create(i -> i.group(
		Codec.STRING.fieldOf("name").forGetter(JournalEntry::name),
		PaletteSource.CODEC.fieldOf("palette").forGetter(JournalEntry::palette),
		Identifier.CODEC.optionalFieldOf("style").forGetter(JournalEntry::style),
		Codec.BOOL.optionalFieldOf("glow", false).forGetter(JournalEntry::glow),
		Identifier.CODEC.listOf().optionalFieldOf("parts", List.of()).forGetter(JournalEntry::parts),
		Identifier.CODEC.optionalFieldOf("additive").forGetter(JournalEntry::additive),
		StyleParams.CODEC.optionalFieldOf("params").forGetter(JournalEntry::params)
	).apply(i, JournalEntry::new));

	public static final Codec<JournalEntry> CODEC = RAW.validate(JournalEntry::check);

	private static final StreamCodec<ByteBuf, JournalEntry> RAW_STREAM = StreamCodec.composite(
		ByteBufCodecs.stringUtf8(TrimDesign.MAX_NAME_LENGTH), JournalEntry::name,
		PaletteSource.STREAM_CODEC, JournalEntry::palette,
		ByteBufCodecs.optional(Identifier.STREAM_CODEC), JournalEntry::style,
		ByteBufCodecs.BOOL, JournalEntry::glow,
		Identifier.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_PARTS)), JournalEntry::parts,
		ByteBufCodecs.optional(Identifier.STREAM_CODEC), JournalEntry::additive,
		ByteBufCodecs.optional(StyleParams.STREAM_CODEC), JournalEntry::params,
		JournalEntry::new);

	/** Validates on both encode and decode, like {@code TrimDesign.STREAM_CODEC}. */
	public static final StreamCodec<ByteBuf, JournalEntry> STREAM_CODEC = StreamCodec.of(
		(buf, entry) -> RAW_STREAM.encode(buf, check(entry).getOrThrow(IllegalArgumentException::new)),
		buf -> check(RAW_STREAM.decode(buf)).getOrThrow(DecoderException::new));

	/** Ok if this entry may exist: a clean name, a usable palette kind, part count. */
	public static DataResult<JournalEntry> check(JournalEntry entry) {
		if (TrimDesign.cleanName(entry.name).filter(entry.name::equals).isEmpty()) {
			return DataResult.error(() -> "Journal entry name must be 1-" + TrimDesign.MAX_NAME_LENGTH + " clean characters");
		}
		if (entry.palette instanceof PaletteSource.Ref) {
			return DataResult.error(() -> "A journal entry holds a blend or colors, not a palette reference");
		}
		if (entry.palette instanceof PaletteSource.None && entry.style.isEmpty()) {
			return DataResult.error(() -> "A special journal entry needs a style");
		}
		if (entry.parts.size() > MAX_PARTS) {
			return DataResult.error(() -> "A journal entry has at most " + MAX_PARTS + " mortar parts");
		}
		return DataResult.success(entry);
	}

	/** The same dust look (name and recipe hints aside): what makes a save a duplicate. Advanced params are part of the look. */
	public boolean sameLook(JournalEntry other) {
		return palette.equals(other.palette) && style.equals(other.style) && glow == other.glow && params.equals(other.params);
	}

	public JournalEntry named(String newName) {
		return new JournalEntry(newName, palette, style, glow, parts, additive, params);
	}

	public JournalEntry withParams(Optional<StyleParams> newParams) {
		return new JournalEntry(name, palette, style, glow, parts, additive, newParams);
	}

	/** Special dust: no palette, a style supplies the colors. */
	public boolean special() {
		return palette instanceof PaletteSource.None;
	}

	public boolean hasParts() {
		return !parts.isEmpty();
	}
}
