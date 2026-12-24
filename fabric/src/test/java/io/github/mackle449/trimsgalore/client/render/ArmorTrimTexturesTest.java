package io.github.mackle449.trimsgalore.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import io.github.mackle449.trimsgalore.trim.DustComposition;
import io.github.mackle449.trimsgalore.trim.PaletteSource;
import io.github.mackle449.trimsgalore.trim.TrimsGaloreTestPalettes;
import java.util.Optional;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.client.resources.palette.PalettedTextureManager;
import net.minecraft.resources.Identifier;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import org.junit.jupiter.api.Test;

class ArmorTrimTexturesTest {
	private static PalettedTextureManager.Handle handle(String name) {
		Identifier id = Identifier.withDefaultNamespace(name);
		return new PalettedTextureManager.Handle() {
			@Override
			public Identifier textureLocation() {
				return id;
			}

			@Override
			public float getU(float u) {
				return u;
			}

			@Override
			public float getV(float v) {
				return v;
			}
		};
	}

	@Test
	void baseTextureMatchesVanillaFormula() {
		Identifier coast = Identifier.withDefaultNamespace("coast");
		for (EquipmentClientInfo.LayerType type : EquipmentClientInfo.LayerType.values()) {
			assertEquals(coast.withPath(p -> type.trimAssetPrefix() + "/" + p),
				ArmorTrimTextures.baseTexture(coast, type.trimAssetPrefix()));
		}
		assertEquals(Identifier.withDefaultNamespace("trims/entity/humanoid/coast"),
			ArmorTrimTextures.baseTexture(coast, "trims/entity/humanoid"));
	}

	@Test
	void refUsesRefLookupAndColorsUsesColorsLookup() {
		var viaRef = handle("ref");
		var viaColors = handle("colors");
		var fallback = handle("fallback");
		Identifier gold = Identifier.withDefaultNamespace("trim/gold");

		assertSame(viaRef, ArmorTrimTextures.select(new PaletteSource.Ref(gold),
			id -> id.equals(gold) ? viaRef : fallback, p -> Optional.of(viaColors), c -> Optional.empty(), Optional.empty(), () -> fallback));
		assertSame(viaColors, ArmorTrimTextures.select(new PaletteSource.Colors(TrimsGaloreTestPalettes.HOT_PINK),
			id -> fallback,
			p -> p.equals(TrimsGaloreTestPalettes.HOT_PINK) ? Optional.of(viaColors) : Optional.empty(),
			c -> Optional.empty(), Optional.empty(), () -> fallback));
	}

	@Test
	void emptyColorsResultFallsBack() {
		var fallback = handle("fallback");
		assertSame(fallback, ArmorTrimTextures.select(new PaletteSource.Colors(TrimsGaloreTestPalettes.HOT_PINK),
			id -> handle("ref"), p -> Optional.empty(), c -> Optional.empty(), Optional.empty(), () -> fallback));
	}

	@Test
	void blendResolvesThenUsesColorsLookup() {
		var viaColors = handle("colors");
		var fallback = handle("fallback");
		DustComposition gold = DustComposition.of(ResourceKey.create(Registries.TRIM_MATERIAL, Identifier.fromNamespaceAndPath("test", "gold")));
		PaletteSource blend = new PaletteSource.Blend(gold);

		assertSame(viaColors, ArmorTrimTextures.select(blend, id -> fallback,
			p -> p.equals(TrimsGaloreTestPalettes.HOT_PINK) ? Optional.of(viaColors) : Optional.empty(),
			c -> c.equals(gold) ? Optional.of(TrimsGaloreTestPalettes.HOT_PINK) : Optional.empty(), Optional.empty(), () -> fallback));
		// Nothing resolves, or the texture can't be built: fall back.
		assertSame(fallback, ArmorTrimTextures.select(blend, id -> fallback, p -> Optional.of(viaColors),
			c -> Optional.empty(), Optional.empty(), () -> fallback));
		assertSame(fallback, ArmorTrimTextures.select(blend, id -> fallback, p -> Optional.empty(),
			c -> Optional.of(TrimsGaloreTestPalettes.HOT_PINK), Optional.empty(), () -> fallback));
	}

	@Test
	void noneTakesTheSpecialPresetPaletteThroughColorsLookup() {
		var viaColors = handle("colors");
		var fallback = handle("fallback");
		PaletteSource none = new PaletteSource.None();
		assertSame(viaColors, ArmorTrimTextures.select(none, id -> fallback,
			p -> p.equals(TrimsGaloreTestPalettes.HOT_PINK) ? Optional.of(viaColors) : Optional.empty(),
			c -> Optional.empty(), Optional.of(TrimsGaloreTestPalettes.HOT_PINK), () -> fallback));
		// No preset (a None palette on a style without one): trim_base.
		assertSame(fallback, ArmorTrimTextures.select(none, id -> handle("ref"), p -> Optional.of(viaColors),
			c -> Optional.empty(), Optional.empty(), () -> fallback));
	}
}
