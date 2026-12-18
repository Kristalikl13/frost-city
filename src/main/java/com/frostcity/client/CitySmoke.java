package com.frostcity.client;

import com.frostcity.FrostCity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Дым над городом, видный издалека: обычный дым труб Minecraft рисует только в 32 блоках от игрока, а здесь
 * каждая заводская труба и часть печных дымят на всём пути до горизонта — как над Пределом во Frostpunk.
 * Рядом с игроком (ближе 28 блоков) дымят сами блоки, тут не дублируем.
 */
@Mod.EventBusSubscriber(modid = FrostCity.MODID, value = Dist.CLIENT)
public final class CitySmoke {
    private CitySmoke() {}

    static final List<long[]> STACKS = new ArrayList<>();
    static final Random R = new Random();

    public static void set(List<long[]> l) { STACKS.clear(); STACKS.addAll(l); }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused() || STACKS.isEmpty()) return;
        double px = mc.player.getX(), pz = mc.player.getZ();
        float wind = com.frostcity.arch.HeatState.broken ? 0.02F : 0.0F;
        int budget = 60;
        for (int k = 0; k < budget; k++) {
            long[] s = STACKS.get(R.nextInt(STACKS.size()));
            boolean big = s[3] != 0;
            double d = Math.hypot(s[0] + 0.5 - px, s[2] + 0.5 - pz);
            if (d < 28 || d > 320) continue;
            if (R.nextFloat() > (big ? 0.5F : 0.12F)) continue;
            mc.level.addAlwaysVisibleParticle(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, true,
                    s[0] + 0.5 + (R.nextDouble() - 0.5) * (big ? 0.8 : 0.3), s[1] + 1.3, s[2] + 0.5 + (R.nextDouble() - 0.5) * (big ? 0.8 : 0.3),
                    0.01 + wind, 0.06 + R.nextDouble() * 0.03, 0.006);
        }
    }
}
