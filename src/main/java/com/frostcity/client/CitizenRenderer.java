package com.frostcity.client;

import com.frostcity.FrostCity;
import com.frostcity.people.Citizen;
import com.frostcity.people.People;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Горожанин в зимней одежде (модель игрока со слоями: шапка, воротник, полы). Дети меньше, старики сутулятся,
 * больные кутаются, у огня тянут руки к теплу, на похоронах опускают головы.
 */
public class CitizenRenderer extends HumanoidMobRenderer<Citizen, PlayerModel<Citizen>> {
    static final ResourceLocation[] SKINS = new ResourceLocation[People.SKINS + 1];   // последний — шинель стражи

    static {
        for (int i = 0; i < SKINS.length; i++) SKINS[i] = FrostCity.id("textures/entity/citizen/citizen_" + i + ".png");
    }

    public CitizenRenderer(EntityRendererProvider.Context c) {
        super(c, new Model(c.bakeLayer(ModelLayers.PLAYER)), 0.5F);
    }

    @Override
    public ResourceLocation getTextureLocation(Citizen e) { return SKINS[Math.floorMod(e.skin(), SKINS.length)]; }

    @Override
    protected void scale(Citizen e, PoseStack ps, float pt) {
        float k = e.age() == Citizen.CHILD ? 0.62F : e.age() == Citizen.ELDER ? 0.94F : 0.9375F;
        ps.scale(k, k, k);
    }

    static final class Model extends PlayerModel<Citizen> {
        Model(ModelPart p) { super(p, false); }

        @Override
        public void setupAnim(Citizen e, float limb, float limbAmt, float age, float yaw, float pitch) {
            super.setupAnim(e, limb, limbAmt, age, yaw, pitch);
            int role = e.role();
            head.z = 0;
            body.zRot = 0;
            boolean hunch = e.age() == Citizen.ELDER || role == Citizen.SICK;
            if (hunch) {
                body.xRot = 0.32F;
                head.xRot += 0.25F;
                head.z = -1.5F;
                rightArm.z = leftArm.z = -1.2F;
                rightLeg.z = leftLeg.z = 2.2F;
                rightArm.xRot += 0.35F;
                leftArm.xRot += 0.35F;
            }
            if (role == Citizen.SICK) {        // кутается: руки обхватили плечи, мелкая дрожь
                float s = Mth.sin(age * 2.1F) * 0.04F;
                rightArm.xRot = -1.05F + s; rightArm.yRot = -0.65F; rightArm.zRot = 0.2F;
                leftArm.xRot = -1.05F - s; leftArm.yRot = 0.65F; leftArm.zRot = -0.2F;
            } else if (role == Citizen.HUDDLE) {   // ладони к огню
                float s = Mth.sin(age * 0.15F + e.getId()) * 0.05F;
                rightArm.xRot = -1.15F + s; rightArm.yRot = -0.25F;
                leftArm.xRot = -1.1F - s; leftArm.yRot = 0.25F;
                body.xRot = 0.12F;
            } else if (role == Citizen.MOURNER) {  // голова опущена, руки сложены
                head.xRot = 0.6F;
                rightArm.xRot = -0.55F; rightArm.yRot = -0.45F;
                leftArm.xRot = -0.55F; leftArm.yRot = 0.45F;
            } else if (role == Citizen.QUEUE && limbAmt < 0.05F) {   // переминается с ноги на ногу
                float s = Mth.sin(age * 0.09F + e.getId());
                body.zRot = s * 0.03F;
                rightArm.xRot = 0.1F; leftArm.xRot = 0.1F;
                rightArm.zRot = 0.08F; leftArm.zRot = -0.08F;
            } else if (role == Citizen.THIEF) {    // крадётся
                body.xRot = 0.4F;
                head.z = -2F;
                rightLeg.z = leftLeg.z = 3F;
                rightArm.z = leftArm.z = -1.5F;
            }
            hat.copyFrom(head);
            jacket.copyFrom(body);
            leftSleeve.copyFrom(leftArm);
            rightSleeve.copyFrom(rightArm);
            leftPants.copyFrom(leftLeg);
            rightPants.copyFrom(rightLeg);
        }
    }
}
