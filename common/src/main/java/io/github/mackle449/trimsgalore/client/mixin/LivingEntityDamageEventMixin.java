package io.github.mackle449.trimsgalore.client.mixin;

import io.github.mackle449.trimsgalore.client.render.echoing.EchoingSounds;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Why: Echoing's hit bloom needs the damage source's position on the client, and {@code handleDamageEvent} (run on the
 * client for every damage-event packet) is the only place it arrives; Fabric API has server-side damage events only.
 * One read-only inject at its head; it never changes vanilla behavior.
 */
@Mixin(LivingEntity.class)
public class LivingEntityDamageEventMixin {
	@Inject(method = "handleDamageEvent(Lnet/minecraft/world/damagesource/DamageSource;)V", at = @At("HEAD"))
	private void trimsgalore$echoingHit(DamageSource source, CallbackInfo ci) {
		EchoingSounds.onDamage((LivingEntity) (Object) this, source);
	}
}
