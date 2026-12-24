package io.github.mackle449.trimsgalore.journal;

import io.github.mackle449.trimsgalore.TrimsGalore;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client to server: the journal's "Save held dust" button. Carries nothing; the server reads the player's offhand. */
public record SaveHeldDustPayload() implements CustomPacketPayload {
	public static final Type<SaveHeldDustPayload> TYPE = new Type<>(TrimsGalore.id("journal_save"));
	public static final StreamCodec<RegistryFriendlyByteBuf, SaveHeldDustPayload> STREAM_CODEC = StreamCodec.unit(new SaveHeldDustPayload());

	@Override
	public Type<SaveHeldDustPayload> type() {
		return TYPE;
	}
}
