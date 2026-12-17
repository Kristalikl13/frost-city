package com.frostcity.survival;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

/** Состояния тела на морозе: согрет, промок, снежная слепота, отмороженные пальцы, простуда. */
public class Ailment extends MobEffect {
    final int kind;
    public static final int WARM = 0, WET = 1, GLARE = 2, FINGERS = 3, COLD = 4;

    public Ailment(int kind) {
        super(kind == WARM ? MobEffectCategory.BENEFICIAL : MobEffectCategory.HARMFUL,
                switch (kind) { case WARM -> 0xFF9A3C; case WET -> 0x4A7AB8; case GLARE -> 0xF4F8FF; case FINGERS -> 0x9FD8FF; default -> 0xB8C890; });
        this.kind = kind;
        if (kind == FINGERS) addAttributeModifier(Attributes.ATTACK_SPEED, "7c2f5d2e-3a7e-4c1f-8b62-7a4b2d8e3f11", -0.08, AttributeModifier.Operation.MULTIPLY_TOTAL);
        if (kind == WET) addAttributeModifier(Attributes.MOVEMENT_SPEED, "7c2f5d2e-3a7e-4c1f-8b62-7a4b2d8e3f12", -0.04, AttributeModifier.Operation.MULTIPLY_TOTAL);
        if (kind == COLD) addAttributeModifier(Attributes.MOVEMENT_SPEED, "7c2f5d2e-3a7e-4c1f-8b62-7a4b2d8e3f13", -0.05, AttributeModifier.Operation.MULTIPLY_TOTAL);
    }

    @Override
    public void applyEffectTick(LivingEntity e, int amp) {
        if (kind == COLD && e instanceof Player p) p.causeFoodExhaustion(0.006F);
    }

    @Override
    public boolean isDurationEffectTick(int dur, int amp) { return kind == COLD; }
}
