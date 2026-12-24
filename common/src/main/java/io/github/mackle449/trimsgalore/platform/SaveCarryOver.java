package io.github.mackle449.trimsgalore.platform;

import io.github.mackle449.trimsgalore.TrimsGalore;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/**
 * Moves our player attachments between the two loaders' save layouts, so a world keeps each player's journal and
 * knowledge after moving from Fabric to NeoForge or back. Pure NBT; the player-data mixin calls it before either
 * loader reads the tag. Never throws: a malformed entry is left as it is.
 */
public final class SaveCarryOver {
	/** Where a loader keeps attachments in the player tag, and whether it wraps each value as {@code {v: value}}. */
	public record SaveLayout(String key, boolean wrapped) {
	}

	public static final SaveLayout FABRIC = new SaveLayout("fabric:attachments", false);
	public static final SaveLayout NEOFORGE = new SaveLayout("neoforge:attachments", true);

	/** Our two attachment ids (static: the mixin may run before {@code Journal} and {@code Knowledge} load). */
	public static final List<String> IDS = List.of("trimsgalore:journal", "trimsgalore:knowledge");

	private static final String VALUE = "v";
	private static final AtomicBoolean WARNED = new AtomicBoolean();

	private SaveCarryOver() {
	}

	public static SaveLayout other(SaveLayout own) {
		return own == FABRIC ? NEOFORGE : FABRIC;
	}

	/** Moves our ids from the other loader's compound into {@code own}'s, in place; own's value wins when both exist. */
	public static void migrate(CompoundTag player, SaveLayout own) {
		SaveLayout other = other(own);
		Tag otherTag = player.get(other.key());
		if (otherTag == null) {
			return;
		}
		Tag ownTag = player.get(own.key());
		if (!(otherTag instanceof CompoundTag otherAttachments) || ownTag != null && !(ownTag instanceof CompoundTag)) {
			warn();
			return;
		}
		CompoundTag ownAttachments = (CompoundTag) ownTag;
		for (String id : IDS) {
			Tag value = otherAttachments.get(id);
			if (value == null) {
				continue;
			}
			if (ownAttachments != null && ownAttachments.contains(id)) {
				otherAttachments.remove(id);
				continue;
			}
			Tag converted = convert(value, other.wrapped(), own.wrapped());
			if (converted == null) {
				warn();
				continue;
			}
			if (ownAttachments == null) {
				ownAttachments = new CompoundTag();
				player.put(own.key(), ownAttachments);
			}
			ownAttachments.put(id, converted);
			otherAttachments.remove(id);
		}
		if (otherAttachments.isEmpty()) {
			player.remove(other.key());
		}
	}

	/** The value in the target layout, or null when a wrapped source is not {@code {v: ...}}. */
	private static Tag convert(Tag value, boolean fromWrapped, boolean toWrapped) {
		if (fromWrapped == toWrapped) {
			return value;
		}
		if (toWrapped) {
			CompoundTag wrapped = new CompoundTag();
			wrapped.put(VALUE, value);
			return wrapped;
		}
		return value instanceof CompoundTag compound ? compound.get(VALUE) : null;
	}

	private static void warn() {
		if (WARNED.compareAndSet(false, true)) {
			TrimsGalore.LOGGER.warn("A player save has malformed attachments; left as they are");
		}
	}
}
