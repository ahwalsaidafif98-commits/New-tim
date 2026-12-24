package io.github.mackle449.trimsgalore.trim;

import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.platform.Registered;
import io.github.mackle449.trimsgalore.platform.Services;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;

public final class TrimsGaloreComponents {
	public static final Registered<DataComponentType<TrimsGaloreTrim>> TRIM = Services.REGISTRATION.register(
		Registries.DATA_COMPONENT_TYPE,
		TrimsGalore.id("trim"),
		() -> DataComponentType.<TrimsGaloreTrim>builder()
			.persistent(TrimsGaloreTrim.CODEC)
			.networkSynchronized(TrimsGaloreTrim.STREAM_CODEC)
			.build());

	/** What a trimming dust is made of; see {@link DustComposition}. */
	public static final Registered<DataComponentType<DustComposition>> DUST = Services.REGISTRATION.register(
		Registries.DATA_COMPONENT_TYPE,
		TrimsGalore.id("dust"),
		() -> DataComponentType.<DustComposition>builder()
			.persistent(DustComposition.CODEC)
			.networkSynchronized(DustComposition.STREAM_CODEC)
			.build());

	/** A trimming dust's style (one per dust); see {@link TrimStyle}. */
	public static final Registered<DataComponentType<TrimStyleComponent>> STYLE = Services.REGISTRATION.register(
		Registries.DATA_COMPONENT_TYPE,
		TrimsGalore.id("style"),
		() -> DataComponentType.<TrimStyleComponent>builder()
			.persistent(TrimStyleComponent.CODEC)
			.networkSynchronized(TrimStyleComponent.STREAM_CODEC)
			.build());

	/** Dust made at the Dust Tuner: its own colors and style params; see {@link TunedDust}. */
	public static final Registered<DataComponentType<TunedDust>> TUNED = Services.REGISTRATION.register(
		Registries.DATA_COMPONENT_TYPE,
		TrimsGalore.id("tuned"),
		() -> DataComponentType.<TunedDust>builder()
			.persistent(TunedDust.CODEC)
			.networkSynchronized(TunedDust.STREAM_CODEC)
			.build());

	/** A player-drawn trim design; on a written trim template. See {@link TrimDesign}. */
	public static final Registered<DataComponentType<TrimDesign>> DESIGN = Services.REGISTRATION.register(
		Registries.DATA_COMPONENT_TYPE,
		TrimsGalore.id("design"),
		() -> DataComponentType.<TrimDesign>builder()
			.persistent(TrimDesign.CODEC)
			.networkSynchronized(TrimDesign.STREAM_CODEC)
			.build());

	private TrimsGaloreComponents() {
	}

	/**
	 * Forces class initialization, which registers the components, registers the trim item predicate, and adds the dust,
	 * style and trim tooltips (vanilla's list is fixed).
	 */
	public static void register() {
		TrimsGaloreTrimPredicate.register();
		Services.CONTENT.addTooltipProvider(DUST);
		Services.CONTENT.addTooltipProvider(TUNED);
		Services.CONTENT.addTooltipProvider(STYLE);
		Services.CONTENT.addTooltipProvider(TRIM);
		Services.CONTENT.addTooltipProvider(DESIGN);
	}
}
