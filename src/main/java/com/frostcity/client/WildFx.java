package com.frostcity.client;

import com.frostcity.FrostCity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.api.distmarker.Dist;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/** Тросы канатной дороги (провисают) и зарево второго города на горизонте ночью. */
@Mod.EventBusSubscriber(modid = FrostCity.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class WildFx {
    private WildFx() {}

    static final List<long[]> ROPES = new ArrayList<>();
    static final ResourceLocation GLOW = FrostCity.id("textures/misc/city_glow.png");

    public static void ropes(List<long[]> l) { ROPES.clear(); ROPES.addAll(l); }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        Vec3 cam = e.getCamera().getPosition();
        PoseStack ps = e.getPoseStack();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        if (!ROPES.isEmpty()) {
            VertexConsumer vc = buf.getBuffer(RenderType.leash());
            for (long[] r : ROPES) {
                Vec3 a = top(BlockPos.of(r[0])), b = top(BlockPos.of(r[1]));
                if (a.distanceToSqr(cam) > 300 * 300 && b.distanceToSqr(cam) > 300 * 300) continue;
                rope(ps, vc, mc, a, b, cam, 0.045, 0);
                rope(ps, vc, mc, a, b, cam, 0.045, 1);
            }
            buf.endBatch(RenderType.leash());
        }
        glow(mc, ps, buf, cam, e.getPartialTick());
    }

    static Vec3 top(BlockPos p) { return new Vec3(p.getX() + 0.5, p.getY() + 0.9, p.getZ() + 0.5); }

    /** Трос — лента из отрезков с провисом (как поводок, но стальной). */
    static void rope(PoseStack ps, VertexConsumer vc, Minecraft mc, Vec3 a, Vec3 b, Vec3 cam, double w, int axis) {
        int n = 32;
        double len = a.distanceTo(b), sag = Math.min(6, len * 0.04);
        Matrix4f m = ps.last().pose();
        Vec3 dir = b.subtract(a).normalize();
        Vec3 side = axis == 0 ? new Vec3(-dir.z, 0, dir.x).normalize().scale(w) : new Vec3(0, w, 0);
        for (int i = 0; i <= n; i++) {
            double t = i / (double) n;
            Vec3 p = a.lerp(b, t).subtract(0, sag * 4 * t * (1 - t), 0).subtract(cam);
            BlockPos bp = BlockPos.containing(p.add(cam));
            int light = LightTexture.pack(mc.level.getBrightness(LightLayer.BLOCK, bp), mc.level.getBrightness(LightLayer.SKY, bp));
            float k = (i % 2 == 0) ? 0.22F : 0.3F;
            vc.vertex(m, (float) (p.x - side.x), (float) (p.y - side.y), (float) (p.z - side.z)).color(k, k, k * 1.05F, 1F).uv2(light).endVertex();
            vc.vertex(m, (float) (p.x + side.x), (float) (p.y + side.y), (float) (p.z + side.z)).color(k, k, k * 1.05F, 1F).uv2(light).endVertex();
        }
    }

    /** Зарево второго города: ночью за городом, на северо-севере-востоке, низко над горизонтом. */
    static void glow(Minecraft mc, PoseStack ps, MultiBufferSource.BufferSource buf, Vec3 cam, float pt) {
        var h = ClientState.hud;
        if (h == null || h.storm >= 2) return;
        long tod = mc.level.getDayTime() % 24000;
        float night = tod > 13500 && tod < 22500 ? 1F : tod > 12500 && tod <= 13500 ? (tod - 12500) / 1000F : tod >= 22500 && tod < 23500 ? (23500 - tod) / 1000F : 0F;
        if (night <= 0) return;
        double dist = h.cityR > 0 ? Math.hypot(cam.x - h.cityX, cam.z - h.cityZ) : 300;
        float k = (float) Math.min(1, Math.max(0, (dist - 150) / 150)) * night * (h.storm == 1 ? 0.5F : 1F);
        if (k <= 0.02F) return;
        Vec3 d = new Vec3(0.3, 0, -1).normalize();
        double r = Math.min(140, mc.options.getEffectiveRenderDistance() * 16 * 0.75);
        ps.pushPose();
        ps.translate(d.x * r, 6 + r * 0.04, d.z * r);
        ps.mulPose(Axis.YP.rotationDegrees((float) Math.toDegrees(Math.atan2(d.x, d.z)) + 180));
        float pulse = (float) (0.85 + 0.15 * Math.sin(System.currentTimeMillis() / 1400.0));
        VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucentEmissive(GLOW));
        Matrix4f m = ps.last().pose();
        float W = (float) (r * 0.55), H = (float) (r * 0.22);
        int a = (int) (200 * k * pulse);
        quad(vc, m, -W, -H * 0.2F, W, H, a);
        buf.endBatch(RenderType.entityTranslucentEmissive(GLOW));
        ps.popPose();
    }

    static void quad(VertexConsumer vc, Matrix4f m, float x0, float y0, float x1, float y1, int a) {
        int light = LightTexture.FULL_BRIGHT;
        vc.vertex(m, x0, y0, 0).color(255, 170, 90, a).uv(0, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(0, 0, 1).endVertex();
        vc.vertex(m, x1, y0, 0).color(255, 170, 90, a).uv(1, 1).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(0, 0, 1).endVertex();
        vc.vertex(m, x1, y1, 0).color(255, 170, 90, a).uv(1, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(0, 0, 1).endVertex();
        vc.vertex(m, x0, y1, 0).color(255, 170, 90, a).uv(0, 0).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(0, 0, 1).endVertex();
    }
}
