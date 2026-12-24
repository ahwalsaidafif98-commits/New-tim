package io.github.mackle449.trimsgalore.mortar;

import io.github.mackle449.trimsgalore.pricing.Pigment;
import io.github.mackle449.trimsgalore.pricing.PigmentTable;
import io.github.mackle449.trimsgalore.trim.DustComposition;
import io.github.mackle449.trimsgalore.trim.Oklab;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.equipment.trim.TrimMaterial;

/**
 * The particles one grind step throws for one bowl item (user 2026-11-24): trim materials keep their item particle
 * (the texture is right); dust shows its own colors as vanilla dust particles. Colored dust: a random material by
 * weight, then a random one of that pigment's middle shades (2..5, the server has no palette PNGs; see
 * {@link PigmentTable}), fading to a second pick. Special dust (no composition): a fixed color pair per style id (a
 * sensible look of that style; unknown styles are white-gold), also fading.
 */
public final class MortarParticles {
	private static final float SCALE = 0.9F;
	private static final int FIRST_SHADE = 2;
	private static final int LAST_SHADE = 5;
	private static final int FALLBACK = 0xFFE8D8A0;
	/** Special style id path -> {from, to}. */
	private static final Map<String, int[]> SPECIAL = Map.of(
		"echoing", new int[] {0x29DFEB, 0x0C5B63},
		"gateway", new int[] {0xC07CFF, 0x5B1FA8},
		"magmatic", new int[] {0xFFB43C, 0xD8430C},
		"pulsing", new int[] {0xFF9A2A, 0xFFD27A},
		"slime", new int[] {0x8CE05A, 0x3F9A2A},
		"twinkling", new int[] {0xFFF6B0, 0xFFFFFF},
		"voided", new int[] {0x9B6BFF, 0x1B0F3F});

	private MortarParticles() {
	}

	/** The particle for one thrown speck of {@code stack} (a bowl item). */
	public static ParticleOptions of(ItemStack stack, RandomSource random) {
		if (stack.is(io.github.mackle449.trimsgalore.item.TrimsGaloreItems.TRIMMING_DUST.get())) {
			ParticleOptions dust = dust(stack, random);
			if (dust != null) {
				return dust;
			}
		}
		return new ItemParticleOption(ParticleTypes.ITEM, ItemStackTemplate.fromNonEmptyStack(stack));
	}

	private static ParticleOptions dust(ItemStack stack, RandomSource random) {
		DustComposition composition = stack.get(io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents.DUST.get());
		if (composition != null) {
			int from = shade(composition, random);
			int to = shade(composition, random);
			return from == 0 || to == 0 ? null : transition(from, to);
		}
		var style = stack.get(io.github.mackle449.trimsgalore.trim.TrimsGaloreComponents.STYLE.get());
		Optional<Identifier> id = style == null ? Optional.empty() : style.style().flatMap(h -> h.unwrapKey().map(ResourceKey::identifier));
		int[] pair = id.map(i -> SPECIAL.get(i.getPath())).orElse(new int[] {FALLBACK & 0xFFFFFF, 0xFFFFFF});
		if (pair == null) {
			pair = new int[] {FALLBACK & 0xFFFFFF, 0xFFFFFF};
		}
		return transition(pair[0], pair[1]);
	}

	private static ParticleOptions transition(int from, int to) {
		return new DustColorTransitionOptions(from & 0xFFFFFF, to & 0xFFFFFF, SCALE);
	}

	/** A random shade (RGB) of a material picked by weight; 0 if no pigment is loaded for it. */
	private static int shade(DustComposition composition, RandomSource random) {
		int roll = random.nextInt(DustComposition.TOTAL);
		ResourceKey<TrimMaterial> picked = null;
		for (Map.Entry<ResourceKey<TrimMaterial>, Integer> e : composition.weights().entrySet()) {
			picked = e.getKey();
			roll -= e.getValue();
			if (roll < 0) {
				break;
			}
		}
		Pigment pigment = picked == null ? null : PigmentTable.current().pigments().get(picked.identifier());
		if (pigment == null) {
			return 0;
		}
		Pigment.Lab lab = pigment.shades().get(FIRST_SHADE + random.nextInt(LAST_SHADE - FIRST_SHADE + 1));
		return Oklab.toArgb(lab.l(), lab.a(), lab.b()) & 0xFFFFFF;
	}
}
