package io.github.mackle449.trimsgalore.config;

import io.github.mackle449.trimsgalore.TrimsGalore;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client, on join: the server's config flags, so the journal shows the item the recipes use and client-side
 * knowledge checks agree with the server.
 */
public record ConfigSyncPayload(boolean useObsidian, boolean requireKnowledge) implements CustomPacketPayload {
	public static final Type<ConfigSyncPayload> TYPE = new Type<>(TrimsGalore.id("config_sync"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ConfigSyncPayload> STREAM_CODEC =
		StreamCodec.composite(ByteBufCodecs.BOOL, ConfigSyncPayload::useObsidian,
			ByteBufCodecs.BOOL, ConfigSyncPayload::requireKnowledge, ConfigSyncPayload::new);

	@Override
	public Type<ConfigSyncPayload> type() {
		return TYPE;
	}
}
