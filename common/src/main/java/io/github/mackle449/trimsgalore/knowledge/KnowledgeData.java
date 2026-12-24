package io.github.mackle449.trimsgalore.knowledge;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

/** The trim patterns a player has recorded (their ids); the size is their knowledge level. Immutable. */
public record KnowledgeData(Set<Identifier> patterns) {
	public KnowledgeData {
		patterns = Collections.unmodifiableSet(new LinkedHashSet<>(patterns));
	}

	public static final KnowledgeData EMPTY = new KnowledgeData(Set.of());

	public static final Codec<KnowledgeData> CODEC = Identifier.CODEC.listOf().xmap(KnowledgeData::of, data -> new ArrayList<>(data.patterns()));

	public static final StreamCodec<ByteBuf, KnowledgeData> STREAM_CODEC = Identifier.STREAM_CODEC
		.apply(ByteBufCodecs.list())
		.map(KnowledgeData::of, data -> new ArrayList<>(data.patterns()));

	private static KnowledgeData of(java.util.Collection<Identifier> ids) {
		return new KnowledgeData(Collections.unmodifiableSet(new LinkedHashSet<>(ids)));
	}

	public int level() {
		return patterns.size();
	}

	public boolean has(Identifier pattern) {
		return patterns.contains(pattern);
	}

	/** This plus {@code pattern}. */
	public KnowledgeData with(Identifier pattern) {
		Set<Identifier> next = new LinkedHashSet<>(patterns);
		next.add(pattern);
		return of(next);
	}
}
