package com.frostcity.client;

import com.frostcity.FrostCity;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

public final class ClientSetup {
    private ClientSetup() {}

    public static final KeyMapping MAP_KEY = new KeyMapping("key.frostcity.map", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_M, "key.categories.frostcity");
    public static final KeyMapping COUNCIL_KEY = new KeyMapping("key.frostcity.council", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, "key.categories.frostcity");
    public static final KeyMapping IDEAS_KEY = new KeyMapping("key.frostcity.ideas", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, "key.categories.frostcity");
    public static final KeyMapping HUD_KEY = new KeyMapping("key.frostcity.hud", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, "key.categories.frostcity");

    @Mod.EventBusSubscriber(modid = FrostCity.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBus {
        @SubscribeEvent
        public static void overlays(RegisterGuiOverlaysEvent e) { e.registerAboveAll("city_hud", CityHud::render); }

        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent e) { e.register(MAP_KEY); e.register(HUD_KEY); e.register(COUNCIL_KEY); e.register(IDEAS_KEY); }
    }

    @Mod.EventBusSubscriber(modid = FrostCity.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static final class ForgeBus {
        private static int t;

        @SubscribeEvent
        public static void tick(TickEvent.ClientTickEvent e) {
            if (e.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null) return;
            while (MAP_KEY.consumeClick()) if (mc.screen == null) ClientState.openMap();
            while (COUNCIL_KEY.consumeClick()) if (mc.screen == null) ClientState.openCouncil();
            while (IDEAS_KEY.consumeClick()) if (mc.screen == null) mc.setScreen(new IdeasScreen());
            while (HUD_KEY.consumeClick()) CityHud.shown = !CityHud.shown;
            if (++t % 20 == 0) {
                if (mc.screen instanceof MapScreen || mc.screen instanceof IdeasScreen) com.frostcity.net.Net.CH.sendToServer(new com.frostcity.net.Net.MapReq());
                if (mc.screen instanceof CouncilScreen) com.frostcity.net.Net.CH.sendToServer(new com.frostcity.net.Net.CouncilReq());
            }
        }
    }
}
