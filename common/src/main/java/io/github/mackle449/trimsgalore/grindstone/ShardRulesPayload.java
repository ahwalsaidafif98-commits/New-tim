package io.github.mackle449.trimsgalore.grindstone;

import io.github.mackle449.trimsgalore.TrimsGalore;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Server to client: the current {@link ShardRules} (sent on join and after each reload) so the grindstone hint matches the server's math. */
public record ShardRulesPayload(ShardRules rules) implements CustomPacketPayload {
	public static final Type<ShardRulesPayload> TYPE = new Type<>(TrimsGalore.id("shard_rules"));
	public static final StreamCodec<RegistryFriendlyByteBuf, ShardRulesPayload> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.fromCodec(ShardRules.CODEC), ShardRulesPayload::rules, ShardRulesPayload::new);

	@Override
	public Type<ShardRulesPayload> type() {
		return TYPE;
	}
}
