package com.frostcity.city;

import com.frostcity.FrostCity;
import com.frostcity.net.Net;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

@Mod.EventBusSubscriber(modid = FrostCity.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class Events {
    private Events() {}

    private static int ticks;

    @SubscribeEvent
    public static void started(ServerStartedEvent e) {
        Builder.reset();
        ticks = 0;
        City c = City.get(e.getServer());
        Builder.resume(e.getServer().overworld(), c);
    }

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        ServerLevel l = e.getServer().overworld();
        City c = City.get(e.getServer());
        ticks++;
        if (c.founded) Builder.work(l, c);
        if (ticks % 20 == 0) {
            c.tick(l);
            for (ServerPlayer p : e.getServer().getPlayerList().getPlayers()) {
                float feel = Body.update(p, c);
                if (ticks % 40 == 0) Net.CH.send(PacketDistributor.PLAYER.with(() -> p), Net.Hud.of(c, feel, Body.body(p)));
            }
        }
    }

    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent e) {
        if (e.phase == TickEvent.Phase.END && e.player instanceof ServerPlayer p) Body.frost(p);
    }

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent e) { CityCmd.register(e.getDispatcher()); }
}
