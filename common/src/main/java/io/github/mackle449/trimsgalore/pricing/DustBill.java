package io.github.mackle449.trimsgalore.pricing;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.resources.Identifier;

/**
 * The price of a craft of {@code count} dusts.
 *
 * @param materials    trim material id -> items (in id order; zero entries omitted)
 * @param additive     items of the style's additive (0 without a style)
 * @param glowInk      items of {@link DustTuning#glowItem()} (0 without glow)
 * @param base         items of {@link DustTuning#baseItem()}: the stylish gem, once per craft however many dusts
 * @param picks        per shade, the mix the price chose: material id -> its fraction of the shade (sums to 1)
 */
public record DustBill(Map<Identifier, Integer> materials, int additive, int glowInk, int base,
		List<Map<Identifier, Double>> picks) {
	public DustBill {
		materials = Collections.unmodifiableMap(new TreeMap<>(materials));
		picks = picks.stream().<Map<Identifier, Double>>map(m -> Collections.unmodifiableMap(new TreeMap<>(m))).toList();
	}
}
