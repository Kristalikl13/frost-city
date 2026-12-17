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
    public static final KeyMapping WASTES_KEY = new KeyMapping("key.frostcity.wastes", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_L, "key.categories.frostcity");
    public static final KeyMapping TABLET_KEY = new KeyMapping("key.frostcity.tablet", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, "key.categories.frostcity");
    public static final KeyMapping ADMIN_KEY = new KeyMapping("key.frostcity.admin", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F6, "key.categories.frostcity");
    public static final KeyMapping HUD_KEY = new KeyMapping("key.frostcity.hud", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, "key.categories.frostcity");

    @Mod.EventBusSubscriber(modid = FrostCity.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBus {
        @SubscribeEvent
        public static void overlays(RegisterGuiOverlaysEvent e) { e.registerAboveAll("city_hud", CityHud::render); }

        @net.minecraftforge.eventbus.api.SubscribeEvent
        public static void renderers(net.minecraftforge.client.event.EntityRenderersEvent.RegisterRenderers e) {
            e.registerEntityRenderer(com.frostcity.Reg.CITIZEN.get(), CitizenRenderer::new);
            e.registerEntityRenderer(com.frostcity.Reg.SLED.get(), SledRenderer::new);
            e.registerEntityRenderer(com.frostcity.Reg.ZIPCAR.get(), SledRenderer.CarRenderer::new);
            e.registerEntityRenderer(com.frostcity.Reg.MACHINE.get(), MachineRenderer::new);
            e.registerEntityRenderer(com.frostcity.Reg.STEAM_CAR.get(), SteamCarRenderer::new);
        }

        @net.minecraftforge.eventbus.api.SubscribeEvent
        public static void layers(net.minecraftforge.client.event.EntityRenderersEvent.RegisterLayerDefinitions e) {
            e.registerLayerDefinition(SledRenderer.LAYER, SledRenderer::layer);
            e.registerLayerDefinition(SteamCarRenderer.LAYER, SteamCarRenderer::layer);
        }

        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent e) {
            Cfg.load(); e.register(MAP_KEY); e.register(HUD_KEY); e.register(COUNCIL_KEY); e.register(IDEAS_KEY); e.register(WASTES_KEY); e.register(TABLET_KEY); e.register(ADMIN_KEY); }
    }

    @Mod.EventBusSubscriber(modid = FrostCity.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static final class ForgeBus {
        /** Буря: белый туман, тем гуще, чем сильнее буря. */
        @SubscribeEvent
        public static void fog(net.minecraftforge.client.event.ViewportEvent.RenderFog e) {
            var h = ClientState.hud;
            if (h == null || h.storm <= 0) return;
            float far = h.storm == 1 ? 90 : h.storm == 2 ? 45 : 18;
            if (e.getFarPlaneDistance() > far) {
                e.setFarPlaneDistance(far);
                e.setNearPlaneDistance(h.storm == 3 ? 0 : far * 0.2F);
                e.setCanceled(true);
            }
        }

        @SubscribeEvent
        public static void fogColor(net.minecraftforge.client.event.ViewportEvent.ComputeFogColor e) {
            var h = ClientState.hud;
            if (h == null || h.storm <= 0) return;
            float k = h.storm == 1 ? 0.5F : h.storm == 2 ? 0.75F : 0.95F;
            e.setRed(e.getRed() + (0.86F - e.getRed()) * k);
            e.setGreen(e.getGreen() + (0.9F - e.getGreen()) * k);
            e.setBlue(e.getBlue() + (0.95F - e.getBlue()) * k);
        }

        private static int t;

        @SubscribeEvent
        public static void tick(TickEvent.ClientTickEvent e) {
            if (e.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null) return;
            while (MAP_KEY.consumeClick()) if (mc.screen == null) ClientState.openMap();
            while (COUNCIL_KEY.consumeClick()) if (mc.screen == null) ClientState.openCouncil();
            while (IDEAS_KEY.consumeClick()) if (mc.screen == null) mc.setScreen(new IdeasScreen());
            while (WASTES_KEY.consumeClick()) if (mc.screen == null) ClientState.openWastes();
            while (HUD_KEY.consumeClick()) CityHud.shown = !CityHud.shown;
            while (TABLET_KEY.consumeClick()) if (mc.screen == null) Tablet.open();
            Crowd.tick(mc);
            SurvivalFx.tick(mc);
            while (ADMIN_KEY.consumeClick()) if (mc.screen == null && mc.player.hasPermissions(2)) AdminScreen.open();
            if (++t % 20 == 0) {
                if (mc.screen instanceof MapScreen || mc.screen instanceof IdeasScreen) com.frostcity.net.Net.CH.sendToServer(new com.frostcity.net.Net.MapReq());
                if (mc.screen instanceof CouncilScreen) com.frostcity.net.Net.CH.sendToServer(new com.frostcity.net.Net.CouncilReq());
                if (mc.screen instanceof WastesScreen) com.frostcity.net.Net.CH.sendToServer(new com.frostcity.net.Net.WastesReq());
            }
        }
    }
}
