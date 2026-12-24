package io.github.mackle449.trimsgalore;

import io.github.mackle449.trimsgalore.platform.Services;
import io.github.mackle449.trimsgalore.platform.Registered;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;

/** The mod's sound events; their files (vanilla ones) are chosen in {@code assets/trimsgalore/sounds.json}. */
public final class TrimsGaloreSounds {
	public static final Registered<SoundEvent> TUNER_CRAFT = register("block.dust_tuner.craft");
	public static final Registered<SoundEvent> TUNER_CRAFT_CHIME = register("block.dust_tuner.craft_chime");
	public static final Registered<SoundEvent> STATION_WRITE = register("block.trimming_station.write");

	private TrimsGaloreSounds() {
	}

	private static Registered<SoundEvent> register(String path) {
		Identifier id = TrimsGalore.id(path);
		return Services.REGISTRATION.register(Registries.SOUND_EVENT, id, () -> SoundEvent.createVariableRangeEvent(id));
	}

	/** Server side: everyone nearby hears {@code sound} at the block. */
	public static void playAt(Level level, BlockPos pos, SoundEvent sound) {
		level.playSound(null, pos, sound, SoundSource.BLOCKS, 1.0F, 1.0F);
	}

	static void register() {
		// loading the class registers the events
	}
}
