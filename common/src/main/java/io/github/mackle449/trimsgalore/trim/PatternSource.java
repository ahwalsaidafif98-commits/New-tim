package io.github.mackle449.trimsgalore.trim;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import io.netty.handler.codec.DecoderException;
import net.minecraft.core.Holder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.equipment.trim.TrimPattern;

/** Where a trim's shape comes from: a vanilla/datapack pattern, or a player-drawn design. */
public sealed interface PatternSource {
	/** A registered {@link TrimPattern}. Wire id 0. */
	record Vanilla(Holder<TrimPattern> pattern) implements PatternSource {
		@Override
		public int wireId() {
			return VANILLA_ID;
		}
	}

	/** A drawn design (for armor: the part for that piece's slot). Wire id 1. */
	record Design(TrimDesign design) implements PatternSource {
		@Override
		public int wireId() {
			return DESIGN_ID;
		}
	}

	/** Stable wire ids; never reorder or reuse (like {@link PaletteSource}). */
	int VANILLA_ID = 0;
	int DESIGN_ID = 1;

	int wireId();

	/**
	 * A bare pattern id (what every save before designs holds) is {@link Vanilla} and is also how Vanilla is written,
	 * so those saves are unchanged; a design is {@code {"design": {..}}}.
	 */
	Codec<PatternSource> CODEC = Codec.either(TrimPattern.CODEC, TrimDesign.CODEC.fieldOf("design").codec()).xmap(
		either -> either.map(Vanilla::new, Design::new),
		source -> switch (source) {
			case Vanilla v -> Either.left(v.pattern());
			case Design d -> Either.right(d.design());
		});

	StreamCodec<RegistryFriendlyByteBuf, PatternSource> STREAM_CODEC = StreamCodec.of(
		(buf, source) -> {
			buf.writeVarInt(source.wireId());
			switch (source) {
				case Vanilla v -> TrimPattern.STREAM_CODEC.encode(buf, v.pattern());
				case Design d -> TrimDesign.STREAM_CODEC.encode(buf, d.design());
			}
		},
		buf -> {
			int id = buf.readVarInt();
			return switch (id) {
				case VANILLA_ID -> new Vanilla(TrimPattern.STREAM_CODEC.decode(buf));
				case DESIGN_ID -> new Design(TrimDesign.STREAM_CODEC.decode(buf));
				default -> throw new DecoderException("Unknown pattern source type " + id);
			};
		});
}
