package io.github.mackle449.trimsgalore.trim;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.util.StringRepresentable;

/** Where a trim's colors come from: a resource-pack palette by id, or explicit colors. */
public sealed interface PaletteSource {
	/** A palette loaded from resource packs, e.g. {@code minecraft:trim/gold}. */
	record Ref(Identifier paletteId) implements PaletteSource {
		static final MapCodec<Ref> MAP_CODEC = Identifier.CODEC.fieldOf("id").xmap(Ref::new, Ref::paletteId);

		@Override
		public Type type() {
			return Type.REF;
		}
	}

	/** Explicit colors carried on the stack. */
	record Colors(TrimPalette palette) implements PaletteSource {
		static final MapCodec<Colors> MAP_CODEC = TrimPalette.CODEC.fieldOf("colors").xmap(Colors::new, Colors::palette);

		@Override
		public Type type() {
			return Type.COLORS;
		}
	}

	/** A mix of trim materials (trimming dust); colors are blended client-side. */
	record Blend(DustComposition composition) implements PaletteSource {
		static final MapCodec<Blend> MAP_CODEC = DustComposition.CODEC.fieldOf("composition").xmap(Blend::new, Blend::composition);

		@Override
		public Type type() {
			return Type.BLEND;
		}
	}

	/**
	 * No palette: the style supplies every trim color (special magma dust: the trim shows the lava texture's own
	 * colors). Only a special-capable style can render it; anything else falls back to the trim_base palette.
	 */
	record None() implements PaletteSource {
		static final MapCodec<None> MAP_CODEC = MapCodec.unit(None::new);

		@Override
		public Type type() {
			return Type.NONE;
		}
	}

	enum Type implements StringRepresentable {
		REF(0, "ref"),
		COLORS(1, "colors"),
		BLEND(2, "blend"),
		NONE(3, "none");

		static final Codec<Type> CODEC = StringRepresentable.fromEnum(Type::values);
		/** Stable wire id; never reorder or reuse. */
		final int id;
		private final String name;

		Type(int id, String name) {
			this.id = id;
			this.name = name;
		}

		static Type byId(int id) {
			for (Type t : values()) {
				if (t.id == id) {
					return t;
				}
			}
			throw new DecoderException("Unknown palette source type " + id);
		}

		@Override
		public String getSerializedName() {
			return name;
		}
	}

	Type type();

	/** {@code {"type":"ref","id":..}} / {@code {"type":"none"}} / {@code {"type":"colors","colors":[..]}}; a bare identifier string also decodes to a Ref. */
	Codec<PaletteSource> CODEC = Codec.withAlternative(
		Type.CODEC.<PaletteSource>dispatch("type", PaletteSource::type, t -> switch (t) {
			case REF -> Ref.MAP_CODEC;
			case COLORS -> Colors.MAP_CODEC;
			case BLEND -> Blend.MAP_CODEC;
			case NONE -> None.MAP_CODEC;
		}),
		Identifier.CODEC.xmap(Ref::new, Ref::paletteId));

	StreamCodec<ByteBuf, PaletteSource> STREAM_CODEC = ByteBufCodecs.VAR_INT.<PaletteSource>dispatch(
		s -> s.type().id,
		id -> switch (Type.byId(id)) {
			case REF -> Identifier.STREAM_CODEC.map(Ref::new, Ref::paletteId);
			case COLORS -> TrimPalette.STREAM_CODEC.map(Colors::new, Colors::palette);
			case BLEND -> DustComposition.STREAM_CODEC.map(Blend::new, Blend::composition);
			case NONE -> StreamCodec.unit(new None());
		});
}
