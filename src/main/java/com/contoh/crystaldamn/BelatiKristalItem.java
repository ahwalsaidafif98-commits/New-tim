package com.contoh.crystaldamn;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;

/** Belati cepat: target melayang sebentar saat terkena. */
public class BelatiKristalItem extends Item {
    public BelatiKristalItem(Properties properties) {
        super(properties);
    }

    @Override
    public void hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        target.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 30, 0), attacker);
        super.hurtEnemy(stack, target, attacker);
    }
}
