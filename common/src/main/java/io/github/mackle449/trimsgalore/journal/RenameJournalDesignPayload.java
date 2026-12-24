package io.github.mackle449.trimsgalore.journal;

import io.github.mackle449.trimsgalore.TrimsGalore;
import io.github.mackle449.trimsgalore.trim.TrimDesign;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client to server: rename saved design {@code index}. The server cleans the name with {@code TrimDesign.cleanName}. */
public record RenameJournalDesignPayload(int index, String name) implements CustomPacketPayload {
	public static final Type<RenameJournalDesignPayload> TYPE = new Type<>(TrimsGalore.id("journal_design_rename"));
	public static final StreamCodec<RegistryFriendlyByteBuf, RenameJournalDesignPayload> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, RenameJournalDesignPayload::index,
		ByteBufCodecs.stringUtf8(TrimDesign.MAX_NAME_LENGTH * 2), RenameJournalDesignPayload::name,
		RenameJournalDesignPayload::new);

	@Override
	public Type<RenameJournalDesignPayload> type() {
		return TYPE;
	}
}
