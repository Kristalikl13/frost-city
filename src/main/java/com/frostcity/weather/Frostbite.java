package com.frostcity.weather;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

/**
 * Обморожение, три стадии: I — пальцы немеют (медленнее ходьба, копание, удары), II — руки не слушаются,
 * III — тело замерзает (вдобавок не заживают раны). Тело тратит силы на тепло — быстрее хочется есть.
 */
public class Frostbite extends MobEffect {
    public Frostbite() {
        super(MobEffectCategory.HARMFUL, 0x9fd8ff);
        addAttributeModifier(Attributes.MOVEMENT_SPEED, "6b1f4c1e-2f6d-4b0e-9a51-6f3a1c7d2e01", -0.08, AttributeModifier.Operation.MULTIPLY_TOTAL);
        addAttributeModifier(Attributes.ATTACK_SPEED, "6b1f4c1e-2f6d-4b0e-9a51-6f3a1c7d2e02", -0.12, AttributeModifier.Operation.MULTIPLY_TOTAL);
    }

    @Override
    public void applyEffectTick(LivingEntity e, int amp) {
        if (e instanceof Player p) p.causeFoodExhaustion(0.004F * (amp + 1));
    }

    @Override
    public boolean isDurationEffectTick(int dur, int amp) { return true; }
}
