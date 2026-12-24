package io.github.mackle449.trimsgalore.pricing;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.resources.Identifier;

/**
 * What a trim material can color: its 8 palette shades as OKLab (L, a, b), from
 * {@code data/<ns>/trimsgalore/pigment/<material>.json}. Pricing uses (a, b) only (lightness is free). The server has
 * no palette PNGs, so these derived numbers stand in for them (generated for the vanilla materials, see architecture.md).
 */
public record Pigment(Identifier material, List<Lab> shades) {
	public static final int SHADES = 8;

	/** One OKLab color; JSON {@code [L, a, b]}. */
	public record Lab(double l, double a, double b) {
		public static final Codec<Lab> CODEC = Codec.DOUBLE.listOf(3, 3).xmap(
			v -> new Lab(v.get(0), v.get(1), v.get(2)), lab -> List.of(lab.l, lab.a, lab.b));
	}

	public static final Codec<Pigment> CODEC = RecordCodecBuilder.<Pigment>create(i -> i.group(
		Identifier.CODEC.fieldOf("material").forGetter(Pigment::material),
		Lab.CODEC.listOf().fieldOf("shades").forGetter(Pigment::shades)
	).apply(i, Pigment::new)).validate(p -> p.shades.size() == SHADES
		? DataResult.success(p)
		: DataResult.error(() -> "A pigment needs exactly " + SHADES + " shades, got " + p.shades.size()));

	public Pigment {
		shades = List.copyOf(shades);
	}
}
