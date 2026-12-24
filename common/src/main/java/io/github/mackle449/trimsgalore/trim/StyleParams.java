package io.github.mackle449.trimsgalore.trim;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * A trim's own settings for its style's advanced options ({@code style_params} on {@code trimsgalore:trim}): param
 * name -> a number, an enum word or a list of number pairs. Absent = the style's defaults. The allowed ranges are declared per style
 * ({@link TrimStyle#params()}); stored values are always run through {@link #sanitize}, which <b>clamps</b> (never
 * rejects), so a trim whose style was retuned or whose data was tampered with still loads and renders.
 * Speed and offset are not params (the tuner edits only the style's advanced page).
 */
public record StyleParams(Map<String, Value> values) {
	/** A number, an enum word, or a list of number pairs (the Pulsing timeline's stops and curve points). */
	public sealed interface Value {
		record Num(double value) implements Value {
		}

		record Text(String value) implements Value {
		}

		/** {@code [[a, b], ...]}: Pulsing color stops (u, shade) or curve points (u, value). */
		record Pairs(List<Pair> pairs) implements Value {
			public Pairs {
				pairs = List.copyOf(pairs);
			}
		}

		/** {@code [a, b]}, or for a color stop {@code [u, shade, con, bri]} (con / bri absent = 0, written only when nonzero). */
		record Pair(double a, double b, double c, double d) {
			public Pair(double a, double b) {
				this(a, b, 0, 0);
			}

			public static final Codec<Pair> CODEC = Codec.DOUBLE.listOf(2, 4).xmap(
				v -> new Pair(v.get(0), v.get(1), v.size() > 2 ? v.get(2) : 0, v.size() > 3 ? v.get(3) : 0),
				p -> p.c == 0 && p.d == 0 ? List.of(p.a, p.b) : List.of(p.a, p.b, p.c, p.d));
			public static final StreamCodec<ByteBuf, Pair> STREAM_CODEC = StreamCodec.composite(
				ByteBufCodecs.DOUBLE, Pair::a, ByteBufCodecs.DOUBLE, Pair::b, ByteBufCodecs.DOUBLE, Pair::c, ByteBufCodecs.DOUBLE, Pair::d, Pair::new);
		}

		/** Most pairs a value may hold on the wire or on disk (sanitize trims to the spec's own limit). */
		int MAX_PAIRS = 64;

		Codec<Value> CODEC = Codec.either(Codec.DOUBLE, Codec.either(Codec.STRING, Pair.CODEC.sizeLimitedListOf(MAX_PAIRS))).xmap(
			e -> e.map(Num::new, r -> r.map(Text::new, Pairs::new)),
			v -> switch (v) {
				case Num n -> Either.left(n.value());
				case Text t -> Either.right(Either.left(t.value()));
				case Pairs p -> Either.right(Either.right(p.pairs()));
			});

		StreamCodec<ByteBuf, Value> STREAM_CODEC = ByteBufCodecs.either(ByteBufCodecs.DOUBLE,
				ByteBufCodecs.either(ByteBufCodecs.STRING_UTF8, Pair.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_PAIRS)))).map(
			e -> e.map(Num::new, r -> r.map(Text::new, Pairs::new)),
			v -> switch (v) {
				case Num n -> Either.left(n.value());
				case Text t -> Either.right(Either.left(t.value()));
				case Pairs p -> Either.right(Either.right(p.pairs()));
			});
	}

	/** Names are read leniently ({@link #lenientName}): a camelCase or hyphenated name from older or hand-written data still counts. */
	public static final Codec<StyleParams> CODEC = Codec.unboundedMap(Codec.STRING, Value.CODEC)
		.xmap(m -> new StyleParams(m).lenient(), StyleParams::values);

	public static final StreamCodec<ByteBuf, StyleParams> STREAM_CODEC =
		ByteBufCodecs.<ByteBuf, String, Value, Map<String, Value>>map(java.util.HashMap::new, ByteBufCodecs.stringUtf8(64), Value.STREAM_CODEC, 64)
			.map(m -> new StyleParams(m).lenient(), StyleParams::values);

	public StyleParams {
		values = Collections.unmodifiableMap(new TreeMap<>(values));
	}

	/** The number stored for {@code name}, if any. */
	public Optional<Double> number(String name) {
		return values.get(name) instanceof Value.Num n ? Optional.of(n.value()) : Optional.empty();
	}

	/** The number pairs stored for {@code name}, if any. */
	public Optional<List<Value.Pair>> pairs(String name) {
		return values.get(name) instanceof Value.Pairs p ? Optional.of(p.pairs()) : Optional.empty();
	}

	/** The enum word stored for {@code name}, if any. */
	public Optional<String> text(String name) {
		return values.get(name) instanceof Value.Text t ? Optional.of(t.value()) : Optional.empty();
	}

	/**
	 * A param name as the tuner reads it from outside data (lenient): trimmed, lowercase, camelCase and hyphens/spaces
	 * turned into snake_case ({@code "periodTicks"}, {@code "period-ticks"} -> {@code period_ticks}).
	 */
	public static String lenientName(String name) {
		String snake = name.trim().replaceAll("([a-z0-9])([A-Z])", "$1_$2").replaceAll("[\\s-]+", "_");
		return snake.toLowerCase(java.util.Locale.ROOT);
	}

	/** These params with every name made {@link #lenientName lenient} (the first of two names that collide wins). */
	public StyleParams lenient() {
		Map<String, Value> out = new TreeMap<>();
		values.forEach((k, v) -> out.putIfAbsent(lenientName(k), v));
		return new StyleParams(out);
	}

	/**
	 * These params as {@code specs} allow them: a name the style does not declare is dropped; a number is clamped to
	 * its range (rounded for an int; NaN becomes the default); a number for an enum, a word for a number, or a word
	 * the enum does not list is dropped (= the default); pairs are clamped per {@link StyleParamSpec#clampPairs}. Empty = {@link Optional#empty()}.
	 */
	public static Optional<StyleParams> sanitize(Optional<StyleParams> params, Map<String, StyleParamSpec> specs) {
		if (params.isEmpty()) {
			return params;
		}
		Map<String, Value> out = new TreeMap<>();
		for (Map.Entry<String, Value> e : params.get().values().entrySet()) {
			StyleParamSpec spec = specs.get(e.getKey());
			if (spec == null) {
				continue;
			}
			switch (e.getValue()) {
				case Value.Num n when spec.type() != StyleParamSpec.Type.ENUM && !spec.type().pairs() -> out.put(e.getKey(), new Value.Num(spec.clampNumber(n.value())));
				case Value.Text t when spec.type() == StyleParamSpec.Type.ENUM && spec.values().contains(t.value()) -> out.put(e.getKey(), t);
				case Value.Pairs p when spec.type().pairs() -> out.put(e.getKey(), spec.clampPairs(p));
				default -> {
				}
			}
		}
		return out.isEmpty() ? Optional.empty() : Optional.of(new StyleParams(out));
	}
}
