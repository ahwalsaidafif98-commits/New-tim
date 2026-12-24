package io.github.mackle449.trimsgalore.client.render.echoing;

import io.github.mackle449.trimsgalore.platform.ClientServices;
import io.github.mackle449.trimsgalore.client.render.StyleRenderer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Echoing triggers, all client side (no packets): a {@link SoundEventListener} on the sound manager hears every
 * positional sound the client plays and blooms each Echoing wearer within 8 blocks ({@link EchoBlooms#soundStrength}).
 * Footsteps are sound ids ending in {@code .step}; their source is the nearest living entity within 1.5 blocks of the
 * sound, and a crouching source is silent. A wearer's own steps rise from its feet. The local player
 * hitting an entity ((the loader's attack-entity event)) blooms at 1.3; a hit with a source position ({@link #onDamage}) at 1.15 from the
 * struck point. Other players' attacks are not detected (no client signal without a
 * mixin). A client tick prunes the state.
 */
public final class EchoingSounds implements SoundEventListener {
	/** A footstep's source is the nearest living entity within this many blocks of the sound. */
	public static final double STEP_SOURCE_BLOCKS = 1.5;

	private EchoingSounds() {
	}

	/** Registers the sound listener, attack callback, tick pruning and disconnect reset. */
	public static void register() {
		ClientServices.EVENTS.onClientStarted(client -> client.getSoundManager().addListener(new EchoingSounds()));
		// Only an attack that hits an entity (fires on the client too); air swings and mining don't bloom.
		ClientServices.EVENTS.onAttackEntity((player, target) -> {
			if (player.level().isClientSide() && player == Minecraft.getInstance().player && EchoingTrims.isWearer(player)) {
				EchoingTrims.blooms().attack(player.getId(), StyleRenderer.clientTime());
			}
		});
		ClientServices.EVENTS.onClientTickEnd(EchoingTrims::tick);
		ClientServices.EVENTS.onDisconnect(client -> client.execute(() -> EchoingTrims.reset(client)));
	}

	/** True if a sound id is a footstep ({@code ...step}, e.g. {@code block.stone.step}, {@code entity.zombie.step}). */
	public static boolean isFootstep(String soundPath) {
		return soundPath.endsWith(".step");
	}

	/**
	 * A damage event on the client ({@code LivingEntityDamageEventMixin}): an Echoing wearer hit by a source with a
	 * position blooms from the struck point: a projectile's own position (or the source position when the arrow is not
	 * on the client) mapped exactly ({@link EchoBlooms#projectileHitPoint}); a melee attacker's aim meeting the wearer's
	 * box ({@link EchoBlooms#meleeHitPoint}); anything else with a position (explosions) strikes the face toward it
	 * ({@link EchoBlooms#hitPoint}). No position (falling, starving): no bloom.
	 */
	public static void onDamage(LivingEntity wearer, DamageSource source) {
		if (!wearer.level().isClientSide() || !EchoingTrims.isWearer(wearer)) {
			return;
		}
		Entity direct = source.getDirectEntity();
		double height = Math.max(0.1, wearer.getBbHeight());
		double yaw = wearer.yBodyRot;
		double[] point;
		if (direct instanceof LivingEntity attacker) {
			// Melee: where the attacker's aim meets the wearer's box (else the face toward its eyes).
			Vec3 eye = attacker.getEyePosition().subtract(wearer.position());
			Vec3 view = attacker.getViewVector(1f);
			point = EchoBlooms.meleeHitPoint(new double[] {eye.x, eye.y, eye.z}, new double[] {view.x, view.y, view.z},
				wearer.getBbWidth() / 2, height, yaw);
		} else {
			boolean projectile = direct instanceof Projectile || source.is(DamageTypeTags.IS_PROJECTILE);
			Vec3 from = direct != null ? direct.position() : source.getSourcePosition();
			if (from == null) {
				return;
			}
			Vec3 d = from.subtract(wearer.position());
			// Projectiles: their own position is the exact point; anything else with a position strikes the face toward it.
			point = projectile
				? EchoBlooms.projectileHitPoint(d.x, d.y, d.z, yaw, height)
				: EchoBlooms.hitPoint(d.x, d.y, d.z, yaw, height);
		}
		EchoingTrims.blooms().hit(wearer.getId(), StyleRenderer.clientTime(), point[0], point[1]);
	}

	@Override
	public void onPlaySound(SoundInstance sound, WeighedSoundEvents events, float range) {
		Minecraft minecraft = Minecraft.getInstance();
		ClientLevel level = minecraft.level;
		if (level == null || sound.isRelative() || sound.getAttenuation() == SoundInstance.Attenuation.NONE
			|| sound.getSource() == SoundSource.MUSIC || sound.getSource() == SoundSource.MASTER) {
			return;
		}
		// Cheap gates, allocation-free: the per-tick wearer set (empty while effects are reduced), then squared distance;
		// most sounds stop here before any list, vector or entity query.
		List<LivingEntity> all = EchoingTrims.wearers();
		if (all.isEmpty()) {
			return;
		}
		double sx = sound.getX(), sy = sound.getY(), sz = sound.getZ();
		List<LivingEntity> wearers = null;
		for (LivingEntity wearer : all) {
			if (!wearer.isRemoved() && wearer.distanceToSqr(sx, sy, sz) <= EchoBlooms.RANGE_BLOCKS * EchoBlooms.RANGE_BLOCKS) {
				if (wearers == null) {
					wearers = new ArrayList<>(2);
				}
				wearers.add(wearer);
			}
		}
		if (wearers == null) {
			return;
		}
		Vec3 at = new Vec3(sx, sy, sz);
		boolean footstep = isFootstep(sound.getIdentifier().getPath());
		Optional<LivingEntity> source = footstep
			? level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(STEP_SOURCE_BLOCKS)).stream()
				.filter(e -> e.position().distanceTo(at) <= STEP_SOURCE_BLOCKS)
				.min(Comparator.comparingDouble(e -> e.position().distanceToSqr(at)))
			: Optional.empty();
		boolean crouching = source.map(e -> e.isCrouching() || e.isSteppingCarefully()).orElse(false);
		double t = StyleRenderer.clientTime();
		for (LivingEntity wearer : wearers) {
			OptionalDouble strength = EchoBlooms.soundStrength(wearer.position().distanceTo(at), footstep, crouching);
			if (strength.isPresent()) {
				// The wearer's own step rises from its feet.
				boolean own = footstep && source.isPresent() && source.get() == wearer;
				if (own) {
					EchoingTrims.blooms().sound(wearer.getId(), t, strength.getAsDouble(), true, footstep);
				} else {
					// Heard: the bloom starts on the face toward the sound (user, 2026-11-24).
					Vec3 d = at.subtract(wearer.position());
					double[] point = EchoBlooms.hitPoint(d.x, d.y, d.z, wearer.yBodyRot, Math.max(0.1, wearer.getBbHeight()));
					EchoingTrims.blooms().heard(wearer.getId(), t, strength.getAsDouble(), footstep, point[0], point[1]);
				}
			}
		}
	}
}
