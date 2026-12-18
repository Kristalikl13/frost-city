package com.frostcity.client;

import com.frostcity.FrostCity;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FogType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;

/**
 * Атмосфера Пустоши: дымка и туман по погоде (ясно — далеко, туман — 40 блоков, буря — 30, белая мгла — 12),
 * холодный серо-голубой цвет дымки, под крышей туман слабее; приглушённая холодная цветокоррекция кадра
 * (выключается в настройках и сама — при шейдерах Oculus).
 */
@Mod.EventBusSubscriber(modid = FrostCity.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class Atmos {
    private Atmos() {}

    static float far = -1, near = -1, roof = 0, white = 0;
    static PostChain chain;
    static int cw, ch;
    static boolean failed;
    static Boolean oculus;

    /** Насколько густо идёт снег при обычной погоде (без бури). */
    public static double snowMul() {
        var h = ClientState.hud;
        if (h == null) return 1;
        if (h.storm > 0) return 1;
        return switch (h.weather) { case 0 -> 0.3; case 2 -> 0.55; case 3 -> 2.4; default -> 0.9; };
    }

    /** Целевая дальность тумана (блоки) для погоды. */
    static float target(float vanillaFar) {
        var h = ClientState.hud;
        if (h == null) return vanillaFar;
        float f = switch (h.storm) {
            case 3 -> 12;
            case 2 -> 30;
            case 1 -> 55;
            default -> switch (h.weather) { case 0 -> vanillaFar * 0.95F; case 2 -> 42; case 3 -> 72; default -> Math.min(vanillaFar, 170); };
        };
        return Math.min(vanillaFar, f);
    }

    @SubscribeEvent
    public static void fog(ViewportEvent.RenderFog e) {
        if (e.getType() != FogType.NONE || e.getMode() != FogRenderer.FogMode.FOG_TERRAIN) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        BlockPos eye = BlockPos.containing(e.getCamera().getPosition());
        boolean sky = mc.level.canSeeSky(eye);
        roof += ((sky ? 0 : 1) - roof) * 0.02F;
        float t = target(e.getFarPlaneDistance());
        t = Mth.lerp(roof, t, Math.min(e.getFarPlaneDistance(), t * 3.2F));
        if (far < 0) far = t;
        far += (t - far) * 0.015F;
        var h = ClientState.hud;
        int storm = h == null ? 0 : h.storm;
        float n = storm >= 2 || (h != null && h.weather == 2) ? -far * 0.15F : far * (storm == 1 ? 0.05F : 0.18F);
        if (near < -1e8 || near == -1) near = n;
        near += (n - near) * 0.015F;
        e.setNearPlaneDistance(near);
        e.setFarPlaneDistance(far);
        e.setCanceled(true);
    }

    @SubscribeEvent
    public static void fogColor(ViewportEvent.ComputeFogColor e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        var h = ClientState.hud;
        int storm = h == null ? 0 : h.storm;
        boolean whiteish = storm >= 1 || (h != null && (h.weather == 2 || h.weather == 3));
        white += ((storm >= 2 ? 1F : whiteish ? 0.6F : 0.25F) - white) * 0.01F;
        float lum = 0.3F * e.getRed() + 0.59F * e.getGreen() + 0.11F * e.getBlue();   // день/ночь уже в исходном цвете
        float r = 0.62F, g = 0.68F, b = 0.76F;                                       // холодная серо-голубая дымка
        r = Mth.lerp(white, r, 0.80F); g = Mth.lerp(white, g, 0.84F); b = Mth.lerp(white, b, 0.88F);
        float k = Mth.clamp(lum * 1.25F, 0.06F, 1F);
        e.setRed(Mth.lerp(0.85F, e.getRed(), r * k));
        e.setGreen(Mth.lerp(0.85F, e.getGreen(), g * k));
        e.setBlue(Mth.lerp(0.85F, e.getBlue(), b * k));
    }

    /** Цветокоррекция мира — сразу после погоды (до руки и интерфейса; работает и со скрытым интерфейсом F1). */
    @SubscribeEvent
    public static void grade(net.minecraftforge.client.event.RenderLevelStageEvent e) {
        if (e.getStage() != net.minecraftforge.client.event.RenderLevelStageEvent.Stage.AFTER_WEATHER) return;
        if (!Cfg.grade || failed) return;
        if (oculus == null) oculus = ModList.get().isLoaded("oculus") || ModList.get().isLoaded("iris");
        if (oculus) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        try {
            var t = mc.getMainRenderTarget();
            if (chain == null) chain = new PostChain(mc.getTextureManager(), mc.getResourceManager(), t, FrostCity.id("shaders/post/frost_grade.json"));
            if (cw != t.width || ch != t.height) { cw = t.width; ch = t.height; chain.resize(cw, ch); }
            RenderSystem.disableBlend();
            RenderSystem.disableDepthTest();
            RenderSystem.resetTextureMatrix();
            chain.process(e.getPartialTick());
            t.bindWrite(false);
            RenderSystem.enableDepthTest();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
        } catch (Exception ex) {
            failed = true;
            FrostCity.LOG.warn("Цветокоррекция выключена: {}", ex.toString());
        }
    }
}
