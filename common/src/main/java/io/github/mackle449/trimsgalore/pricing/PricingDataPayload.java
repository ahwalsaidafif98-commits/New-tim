package io.github.mackle449.trimsgalore.pricing;

import io.github.mackle449.trimsgalore.TrimsGalore;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: the server's {@link PigmentTable} and {@link DustTuning} (incl. {@code mix_tolerance} and
 * {@code mix_lightness}) and the {@code easier_recipes} game rule, sent on join, after each reload and rule change so the Dust Tuner screen prices exactly like the server.
 */
public record PricingDataPayload(List<Pigment> pigments, DustTuning tuning, boolean easierRecipes) implements CustomPacketPayload {
	public static final Type<PricingDataPayload> TYPE = new Type<>(TrimsGalore.id("pricing_data"));
	public static final StreamCodec<RegistryFriendlyByteBuf, PricingDataPayload> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.fromCodec(Pigment.CODEC.listOf()), PricingDataPayload::pigments,
		ByteBufCodecs.fromCodec(DustTuning.CODEC), PricingDataPayload::tuning,
		ByteBufCodecs.BOOL, PricingDataPayload::easierRecipes,
		PricingDataPayload::new);

	public PricingDataPayload {
		pigments = List.copyOf(pigments);
	}

	/** The running server's data. */
	public static PricingDataPayload current(boolean easierRecipes) {
		return new PricingDataPayload(List.copyOf(PigmentTable.current().pigments().values()), DustTuning.current(), easierRecipes);
	}

	@Override
	public Type<PricingDataPayload> type() {
		return TYPE;
	}
}
