package io.github.mackle449.trimsgalore.journal;

import io.github.mackle449.trimsgalore.TrimsGalore;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client to server: delete saved dust {@code index}. */
public record DeleteJournalEntryPayload(int index) implements CustomPacketPayload {
	public static final Type<DeleteJournalEntryPayload> TYPE = new Type<>(TrimsGalore.id("journal_delete"));
	public static final StreamCodec<RegistryFriendlyByteBuf, DeleteJournalEntryPayload> STREAM_CODEC =
		StreamCodec.composite(ByteBufCodecs.VAR_INT, DeleteJournalEntryPayload::index, DeleteJournalEntryPayload::new);

	@Override
	public Type<DeleteJournalEntryPayload> type() {
		return TYPE;
	}
}
