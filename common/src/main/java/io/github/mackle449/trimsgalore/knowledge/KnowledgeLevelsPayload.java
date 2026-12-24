package io.github.mackle449.trimsgalore.knowledge;

import io.github.mackle449.trimsgalore.TrimsGalore;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: the merged {@link KnowledgeLevels} (from the datapacks), sent on join and after each reload so the
 * journal screen shows the levels the server enforces instead of hardcoding them.
 */
public record KnowledgeLevelsPayload(KnowledgeLevels levels) implements CustomPacketPayload {
	public static final Type<KnowledgeLevelsPayload> TYPE = new Type<>(TrimsGalore.id("knowledge_levels"));
	public static final StreamCodec<RegistryFriendlyByteBuf, KnowledgeLevelsPayload> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.fromCodec(KnowledgeLevels.CODEC), KnowledgeLevelsPayload::levels, KnowledgeLevelsPayload::new);

	@Override
	public Type<KnowledgeLevelsPayload> type() {
		return TYPE;
	}
}
