package com.frostcity.client;

import com.frostcity.Reg;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.phys.Vec3;

/** Клиент: снежная слепота на экране, кашель при простуде, кошки на льду, подъём по льду с ледорубом. */
public final class SurvivalFx {
    private SurvivalFx() {}

    public static void tick(Minecraft mc) {
        var p = mc.player;
        if (p == null || mc.level == null) return;
        // кашель
        if (p.hasEffect(Reg.COLD.get()) && p.getRandom().nextFloat() < 0.004F) {
            mc.level.playLocalSound(p.getX(), p.getY(), p.getZ(), Reg.COUGH.get(), SoundSource.PLAYERS, 0.8F, 0.9F + p.getRandom().nextFloat() * 0.2F, false);
            Vec3 f = p.getLookAngle();
            for (int i = 0; i < 6; i++) mc.level.addParticle(net.minecraft.core.particles.ParticleTypes.POOF, p.getX() + f.x * 0.5, p.getEyeY() - 0.1, p.getZ() + f.z * 0.5, f.x * 0.06, 0, f.z * 0.06);
        }
        BlockPos under = BlockPos.containing(p.getX(), p.getY() - 0.2, p.getZ());
        // кошки: на льду не скользишь
        if (p.onGround() && p.getItemBySlot(EquipmentSlot.FEET).is(Reg.CRAMPONS.get()) && mc.level.getBlockState(under).is(BlockTags.ICE)) {
            Vec3 d = p.getDeltaMovement();
            if (p.xxa == 0 && p.zza == 0) p.setDeltaMovement(d.x * 0.5, d.y, d.z * 0.5);
        }
        // ледоруб: у ледяной стены с прыжком — лезешь вверх
        if (p.horizontalCollision && mc.options.keyJump.isDown() && (p.getMainHandItem().is(Reg.ICE_AXE.get()) || p.getOffhandItem().is(Reg.ICE_AXE.get()))) {
            Vec3 f = Vec3.directionFromRotation(0, p.getYRot());
            BlockPos wall = BlockPos.containing(p.getX() + f.x * 0.6, p.getY() + 0.5, p.getZ() + f.z * 0.6);
            var s = mc.level.getBlockState(wall);
            if (s.is(BlockTags.ICE) || s.is(net.minecraft.world.level.block.Blocks.SNOW_BLOCK) || s.is(net.minecraft.world.level.block.Blocks.PACKED_ICE)) {
                p.setDeltaMovement(p.getDeltaMovement().x * 0.5, 0.18, p.getDeltaMovement().z * 0.5);
                p.fallDistance = 0;
                if (p.tickCount % 8 == 0) mc.level.playLocalSound(wall, net.minecraft.sounds.SoundEvents.GLASS_HIT, SoundSource.PLAYERS, 0.4F, 1.4F, false);
            }
        }
    }

    /** Ослепительный снег: белая пелена, пульсирует, по краям ярче. */
    public static void overlay(GuiGraphics g, int w, int h) {
        var p = Minecraft.getInstance().player;
        if (p == null) return;
        var e = p.getEffect(Reg.GLARE.get());
        if (e == null) return;
        float k = Math.min(1F, e.getDuration() / 200F);
        float pulse = (float) (0.75 + 0.25 * Math.sin(System.currentTimeMillis() / 700.0));
        int a = (int) (150 * k * pulse);
        g.fill(0, 0, w, h, (a << 24) | 0xF4F8FF);
        for (int i = 0; i < 12; i++) {
            int aa = (int) (a * (1 - i / 12F) * 0.6F);
            g.fill(0, 0, w, h / 24 * (i + 1) / 2, (aa << 24) | 0xFFFFFF);
            g.fill(0, h - h / 24 * (i + 1) / 2, w, h, (aa << 24) | 0xFFFFFF);
        }
    }
}
