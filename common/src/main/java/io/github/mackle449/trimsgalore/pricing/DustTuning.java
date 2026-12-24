package io.github.mackle449.trimsgalore.pricing;

import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.platform.Services;
import java.io.Reader;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * Every tunable number of the Dust Tuner's price, from {@code data/trimsgalore/trimsgalore/dust_tuning.json}
 * (id {@code trimsgalore:dust_tuning}; the top pack's file wins). All fields are optional; unknown (old) fields are ignored.
 *
 * @param itemsPerMaterial items of each distinct pigment material the design needs, per dust (per craft when {@code perCraft})
 * @param mixTolerance     how far (OKLab chroma) a shade's mix may be from its closest one to reuse materials
 * @param maxPigments      pigment colors the price mixes per shade, 1-3 (1 = no mixing; it mixes at most 2)
 * @param maxCount         most dusts one craft makes
 * @param additiveCount    style additive items per dust (per craft when {@code perCraft})
 * @param glowItem         the glow add-on's item
 * @param glowCount        of that item per dust, when glowing
 * @param baseItem         the base cost item (stylish gem)
 * @param baseCount        of that item per craft (not per dust)
 * @param mixLightness     weight of OKLab lightness in the price's mixes (scheme C), 0-4
 * @param perCraft         materials and additive are charged once a craft ({@code trimsgalore:easier_recipes}); not in the JSON
 */
public record DustTuning(int itemsPerMaterial, double mixTolerance, int maxPigments, int maxCount, int additiveCount,
		Identifier glowItem, int glowCount, Identifier baseItem, int baseCount, double mixLightness, boolean perCraft) {
	/** The JSON's numbers: charged per dust. */
	public DustTuning(int itemsPerMaterial, double mixTolerance, int maxPigments, int maxCount, int additiveCount,
			Identifier glowItem, int glowCount, Identifier baseItem, int baseCount, double mixLightness) {
		this(itemsPerMaterial, mixTolerance, maxPigments, maxCount, additiveCount, glowItem, glowCount, baseItem, baseCount, mixLightness, false);
	}

	/** These numbers, charged per craft if {@code perCraft}. */
	public DustTuning withPerCraft(boolean perCraft) {
		return new DustTuning(itemsPerMaterial, mixTolerance, maxPigments, maxCount, additiveCount, glowItem, glowCount, baseItem, baseCount,
			mixLightness, perCraft);
	}

	/** Items of each material a craft of {@code dusts} dusts takes. */
	public int materialItems(int dusts) {
		return itemsPerMaterial * (perCraft ? 1 : dusts);
	}

	/** Style additive items a craft of {@code dusts} dusts takes. */
	public int additiveItems(int dusts) {
		return additiveCount * (perCraft ? 1 : dusts);
	}

	public static final Identifier ID = TrimsGalore.id("dust_tuning");
	private static final Identifier FILE = TrimsGalore.id("trimsgalore/dust_tuning.json");

	public static final Codec<DustTuning> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.intRange(1, 64).optionalFieldOf("items_per_material", 1).forGetter(DustTuning::itemsPerMaterial),
		Codec.doubleRange(0, 0.1).optionalFieldOf("mix_tolerance", 0.01).forGetter(DustTuning::mixTolerance),
		Codec.intRange(1, 3).optionalFieldOf("max_pigments", 3).forGetter(DustTuning::maxPigments),
		Codec.intRange(1, 64).optionalFieldOf("max_count", 8).forGetter(DustTuning::maxCount),
		Codec.intRange(0, 64).optionalFieldOf("additive_count", 1).forGetter(DustTuning::additiveCount),
		Identifier.CODEC.optionalFieldOf("glow_item", Identifier.withDefaultNamespace("glow_ink_sac")).forGetter(DustTuning::glowItem),
		Codec.intRange(0, 64).optionalFieldOf("glow_count", 1).forGetter(DustTuning::glowCount),
		Identifier.CODEC.optionalFieldOf("base_item", TrimsGalore.id("stylish_gem")).forGetter(DustTuning::baseItem),
		Codec.intRange(0, 64).optionalFieldOf("base_count", 1).forGetter(DustTuning::baseCount),
		Codec.doubleRange(0, 4).optionalFieldOf("mix_lightness", 1.0).forGetter(DustTuning::mixLightness)
	).apply(i, DustTuning::new));

	/** What the JSON says when every field is left out (and what a server uses before the first load). */
	public static final DustTuning DEFAULT = CODEC.parse(JsonOps.INSTANCE, new JsonObject()).getOrThrow();

	private static volatile DustTuning current = DEFAULT;

	private static volatile DustTuning synced = DEFAULT;

	/** Client: the tuning the server sent ({@link PricingDataPayload}); the defaults before it arrives. */
	public static DustTuning synced() {
		return synced;
	}

	/** Client: stores the server's tuning. */
	public static void setSynced(DustTuning tuning) {
		synced = tuning;
	}

	/** The tuning of the running server. */
	public static DustTuning current() {
		return current;
	}

	/** Registers the datapack reload listener that fills {@link #current()}. */
	public static void register() {
		Services.DATA.registerServerReloadListener(ID, new Loader());
	}

	private static final class Loader extends SimplePreparableReloadListener<DustTuning> {
		@Override
		protected DustTuning prepare(ResourceManager manager, ProfilerFiller profiler) {
			return manager.getResource(FILE).map(resource -> {
				try (Reader reader = resource.openAsReader()) {
					return CODEC.parse(JsonOps.INSTANCE, GsonHelper.parse(reader)).getOrThrow();
				} catch (Exception e) {
					TrimsGalore.LOGGER.error("Bad {} in pack {}: {}", FILE, resource.sourcePackId(), e.toString());
					return DEFAULT;
				}
			}).orElse(DEFAULT);
		}

		@Override
		protected void apply(DustTuning tuning, ResourceManager manager, ProfilerFiller profiler) {
			current = tuning;
		}
	}
}
