package io.github.mackle449.trimsgalore.journal;

import io.github.mackle449.trimsgalore.TrimsGalore;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client to server: delete saved design {@code index}. */
public record DeleteJournalDesignPayload(int index) implements CustomPacketPayload {
	public static final Type<DeleteJournalDesignPayload> TYPE = new Type<>(TrimsGalore.id("journal_design_delete"));
	public static final StreamCodec<RegistryFriendlyByteBuf, DeleteJournalDesignPayload> STREAM_CODEC =
		StreamCodec.composite(ByteBufCodecs.VAR_INT, DeleteJournalDesignPayload::index, DeleteJournalDesignPayload::new);

	@Override
	public Type<DeleteJournalDesignPayload> type() {
		return TYPE;
	}
}
