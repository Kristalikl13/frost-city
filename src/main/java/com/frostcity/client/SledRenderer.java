package com.frostcity.client;

import com.frostcity.FrostCity;
import com.frostcity.wild.Sled;
import com.frostcity.wild.Zip;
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
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;

/** Нарты: настил из досок на двух железных полозьях с загнутыми носами, спинка и поручни. */
public class SledRenderer extends EntityRenderer<Sled> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(FrostCity.id("sled"), "main");
    static final ResourceLocation TEX = FrostCity.id("textures/entity/sled.png");
    final ModelPart root;

    public SledRenderer(EntityRendererProvider.Context c) {
        super(c);
        root = c.bakeLayer(LAYER);
        shadowRadius = 0.7F;
    }

    public static LayerDefinition layer() {
        MeshDefinition m = new MeshDefinition();
        PartDefinition r = m.getRoot();
        r.addOrReplaceChild("deck", CubeListBuilder.create().texOffs(0, 0).addBox(-11, -5, -7, 22, 2, 14), PartPose.ZERO);
        for (int s : new int[]{-1, 1}) {
            r.addOrReplaceChild("runner" + s, CubeListBuilder.create().texOffs(0, 20).addBox(-13, -1, -0.5F, 26, 1, 1), PartPose.offset(0, 0, s * 6.5F));
            r.addOrReplaceChild("nose" + s, CubeListBuilder.create().texOffs(0, 24).addBox(-0.5F, -6, -0.5F, 1, 6, 1), PartPose.offsetAndRotation(-13, 0, s * 6.5F, 0, 0, -0.5F));
            for (int k = -1; k <= 1; k++)
                r.addOrReplaceChild("strut" + s + k, CubeListBuilder.create().texOffs(6, 24).addBox(-0.5F, -3, -0.5F, 1, 3, 1), PartPose.offset(k * 8, 0, s * 6.5F));
            r.addOrReplaceChild("rail" + s, CubeListBuilder.create().texOffs(0, 30).addBox(-6, -0.5F, -0.5F, 16, 1, 1), PartPose.offset(2, -9, s * 6.5F));
            r.addOrReplaceChild("post" + s, CubeListBuilder.create().texOffs(10, 24).addBox(-0.5F, -4, -0.5F, 1, 4, 1), PartPose.offset(10, -5, s * 6.5F));
        }
        r.addOrReplaceChild("back", CubeListBuilder.create().texOffs(0, 34).addBox(-1, -7, -7, 2, 7, 14), PartPose.offset(10, -5, 0));
        r.addOrReplaceChild("bundle", CubeListBuilder.create().texOffs(34, 34).addBox(-3, -4, -4, 6, 4, 8), PartPose.offset(-7, -5, 0));
        return LayerDefinition.create(m, 128, 64);
    }

    @Override
    public void render(Sled e, float yaw, float pt, PoseStack ps, MultiBufferSource buf, int light) {
        ps.pushPose();
        ps.translate(0, 0.375, 0);
        ps.mulPose(Axis.YP.rotationDegrees(180 - yaw));
        float hurt = e.getHurtTime() - pt;
        float dmg = Math.max(0, e.getDamage() - pt);
        if (hurt > 0) ps.mulPose(Axis.XP.rotationDegrees(Mth.sin(hurt) * hurt * dmg / 10F * e.getHurtDir()));
        ps.scale(-1, -1, 1);
        ps.mulPose(Axis.YP.rotationDegrees(90));
        ps.translate(0, -1.5 + 0.375 * 2, 0);
        root.render(ps, buf.getBuffer(RenderType.entityCutout(TEX)), light, OverlayTexture.NO_OVERLAY);
        ps.popPose();
        super.render(e, yaw, pt, ps, buf, light);
    }

    @Override
    public ResourceLocation getTextureLocation(Sled e) { return TEX; }

    /** Люлька канатной дороги: цепь вверх к тросу и железный крюк-ролик. */
    public static class CarRenderer extends EntityRenderer<Zip.Car> {
        public CarRenderer(EntityRendererProvider.Context c) { super(c); }

        @Override
        public void render(Zip.Car e, float yaw, float pt, PoseStack ps, MultiBufferSource buf, int light) {
            var br = net.minecraft.client.Minecraft.getInstance().getBlockRenderer();
            ps.pushPose();
            ps.translate(-0.5, 0.2, -0.5);
            br.renderSingleBlock(Blocks.CHAIN.defaultBlockState(), ps, buf, light, OverlayTexture.NO_OVERLAY);
            ps.translate(0, 1, 0);
            br.renderSingleBlock(Blocks.CHAIN.defaultBlockState(), ps, buf, light, OverlayTexture.NO_OVERLAY);
            ps.translate(0.25, 0.7, 0.25);
            ps.scale(0.5F, 0.4F, 0.5F);
            br.renderSingleBlock(Blocks.IRON_BLOCK.defaultBlockState(), ps, buf, light, OverlayTexture.NO_OVERLAY);
            ps.popPose();
        }

        @Override
        public ResourceLocation getTextureLocation(Zip.Car e) { return new ResourceLocation("minecraft", "textures/block/chain.png"); }
    }
}
