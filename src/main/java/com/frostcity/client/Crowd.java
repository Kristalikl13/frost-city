package com.frostcity.client;

import com.frostcity.people.Citizen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/** Гул толпы: чем больше горожан рядом, тем громче (площадь, очередь, митинг); в бурю его глушит ветер. */
public final class Crowd {
    private Crowd() {}

    static Loop loop;
    static float want;

    public static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null) { want = 0; return; }
        if (mc.level.getGameTime() % 10 != 0 && loop != null) return;
        var near = mc.level.getEntitiesOfClass(Citizen.class, mc.player.getBoundingBox().inflate(16, 6, 16));
        float n = 0;
        for (Citizen e : near) n += e.role() == Citizen.PROTEST || e.role() == Citizen.RALLY ? 1.6F : e.role() == Citizen.MOURNER ? 0.2F : 1F;
        int storm = ClientState.hud == null ? 0 : ClientState.hud.storm;
        want = n < 3 ? 0 : Math.min(1F, (n - 2) / 10F) * (storm >= 2 ? 0.35F : 1F);
        if (want > 0.01F && (loop == null || loop.isStopped()) && !mc.getSoundManager().isActive(loop == null ? null : loop)) {
            loop = new Loop();
            mc.getSoundManager().play(loop);
        }
    }

    static final class Loop extends AbstractTickableSoundInstance {
        Loop() {
            super(com.frostcity.Reg.MURMUR.get(), SoundSource.AMBIENT, RandomSource.create());
            looping = true;
            delay = 0;
            volume = 0.01F;
            relative = true;
        }

        @Override
        public void tick() {
            volume += (want * 0.55F * Cfg.crowd - volume) * 0.05F;
            if (want <= 0.01F && volume < 0.012F) stop();
        }
    }
}
