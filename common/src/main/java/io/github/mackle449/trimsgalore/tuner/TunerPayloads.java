package io.github.mackle449.trimsgalore.tuner;

import io.github.mackle449.trimsgalore.TrimsGalore;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.Item;

/**
 * The Dust Tuner's packets, all client to server: Craft (design + count), Modify (the dust in the slot), Layout (which
 * item each bill slot takes). The client never sends a price: the server prices every design itself ({@link DustTuner}).
 */
public final class TunerPayloads {
	private TunerPayloads() {
	}

	/** Eight shades (ARGB) as sent; the server rejects any that are not opaque. */
	static final StreamCodec<io.netty.buffer.ByteBuf, List<Integer>> SHADES = ByteBufCodecs.INT.apply(ByteBufCodecs.list(8));

	/** Craft {@code count} tuned dusts of the design into the output. */
	public record Craft(int containerId, List<Integer> shades, TunerSettings settings, int count) implements CustomPacketPayload {
		public static final Type<Craft> TYPE = new Type<>(TrimsGalore.id("tuner_craft"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Craft> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, Craft::containerId,
			SHADES, Craft::shades,
			TunerSettings.STREAM_CODEC, Craft::settings,
			ByteBufCodecs.VAR_INT, Craft::count,
			Craft::new);

		@Override
		public Type<Craft> type() {
			return TYPE;
		}
	}

	/** Rewrite the dust in the dust slot with the design. */
	public record Modify(int containerId, List<Integer> shades, TunerSettings settings) implements CustomPacketPayload {
		public static final Type<Modify> TYPE = new Type<>(TrimsGalore.id("tuner_modify"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Modify> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, Modify::containerId,
			SHADES, Modify::shades,
			TunerSettings.STREAM_CODEC, Modify::settings,
			Modify::new);

		@Override
		public Type<Modify> type() {
			return TYPE;
		}
	}

	/**
	 * The client's bill changed: the row icons in bill order, one per ingredient slot. Only where items may go; the
	 * server checks it ({@link DustTunerMenu#setLayout}) and still prices every craft itself.
	 */
	public record Layout(int containerId, List<Item> items) implements CustomPacketPayload {
		public static final Type<Layout> TYPE = new Type<>(TrimsGalore.id("tuner_layout"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Layout> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, Layout::containerId,
			ByteBufCodecs.registry(Registries.ITEM).apply(ByteBufCodecs.list(TunerBill.MAX_ROWS)), Layout::items,
			Layout::new);

		@Override
		public Type<Layout> type() {
			return TYPE;
		}
	}
}
