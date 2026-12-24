package io.github.mackle449.trimsgalore.station;

import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.trim.TrimDesign;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: the Write button. Carries the editor's whole design in {@link TrimDesign#STREAM_CODEC} (which
 * validates on both encode and decode); {@link DesignWriter} decides whether it is accepted.
 */
public record WriteDesignPayload(TrimDesign design) implements CustomPacketPayload {
	public static final Type<WriteDesignPayload> TYPE = new Type<>(TrimsGalore.id("write_design"));
	public static final StreamCodec<RegistryFriendlyByteBuf, WriteDesignPayload> STREAM_CODEC =
		StreamCodec.composite(TrimDesign.STREAM_CODEC, WriteDesignPayload::design, WriteDesignPayload::new);

	@Override
	public Type<WriteDesignPayload> type() {
		return TYPE;
	}
}
