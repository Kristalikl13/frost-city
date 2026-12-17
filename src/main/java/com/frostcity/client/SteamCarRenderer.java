package com.frostcity.client;

import com.frostcity.FrostCity;
import com.frostcity.tech.SteamCar;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/** Паромобиль: рама, котёл-бочка с трубой, кабина с лавкой, четыре колеса со спицами. */
public class SteamCarRenderer extends EntityRenderer<SteamCar> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(FrostCity.id("steam_car"), "main");
    static final ResourceLocation TEX = FrostCity.id("textures/entity/steam_car.png");
    final ModelPart root;

    public SteamCarRenderer(EntityRendererProvider.Context c) { super(c); root = c.bakeLayer(LAYER); shadowRadius = 0.8F; }

    public static LayerDefinition layer() {
        MeshDefinition m = new MeshDefinition();
        PartDefinition r = m.getRoot();
        r.addOrReplaceChild("frame", CubeListBuilder.create().texOffs(0, 0).addBox(-12, -6, -8, 24, 2, 16), PartPose.ZERO);
        r.addOrReplaceChild("boiler", CubeListBuilder.create().texOffs(0, 18).addBox(-11, -15, -5, 11, 9, 10), PartPose.ZERO);
        r.addOrReplaceChild("chimney", CubeListBuilder.create().texOffs(42, 18).addBox(-9, -27, -2, 4, 12, 4), PartPose.ZERO);
        r.addOrReplaceChild("cap", CubeListBuilder.create().texOffs(58, 18).addBox(-10, -29, -3, 6, 2, 6), PartPose.ZERO);
        r.addOrReplaceChild("seat", CubeListBuilder.create().texOffs(0, 38).addBox(2, -10, -7, 9, 4, 14), PartPose.ZERO);
        r.addOrReplaceChild("back", CubeListBuilder.create().texOffs(46, 38).addBox(10, -18, -7, 2, 12, 14), PartPose.ZERO);
        r.addOrReplaceChild("roof", CubeListBuilder.create().texOffs(0, 58).addBox(1, -21, -8, 12, 1, 16), PartPose.ZERO);
        for (int sx : new int[]{-1, 1}) for (int sz : new int[]{-1, 1})
            r.addOrReplaceChild("wheel" + sx + sz, CubeListBuilder.create().texOffs(80, 0).addBox(-4, -4, -1, 8, 8, 2), PartPose.offset(sx * 8, -4, sz * 8.5F));
        return LayerDefinition.create(m, 128, 80);
    }

    @Override
    public void render(SteamCar e, float yaw, float pt, PoseStack ps, MultiBufferSource buf, int light) {
        ps.pushPose();
        ps.mulPose(Axis.YP.rotationDegrees(180 - yaw));
        ps.scale(-1, -1, 1);
        ps.mulPose(Axis.YP.rotationDegrees(90));
        root.render(ps, buf.getBuffer(RenderType.entityCutout(TEX)), light, OverlayTexture.NO_OVERLAY);
        ps.popPose();
        super.render(e, yaw, pt, ps, buf, light);
    }

    @Override public ResourceLocation getTextureLocation(SteamCar e) { return TEX; }
}
