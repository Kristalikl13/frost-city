package com.frostcity.client;

import com.frostcity.FrostCity;
import com.frostcity.people.Citizen;
import com.frostcity.people.People;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;

/** Горожанин в зимней одежде (модель игрока со слоями: шапка, воротник, полы). */
public class CitizenRenderer extends HumanoidMobRenderer<Citizen, PlayerModel<Citizen>> {
    static final ResourceLocation[] SKINS = new ResourceLocation[People.SKINS];

    static {
        for (int i = 0; i < SKINS.length; i++) SKINS[i] = FrostCity.id("textures/entity/citizen/citizen_" + i + ".png");
    }

    public CitizenRenderer(EntityRendererProvider.Context c) {
        super(c, new PlayerModel<>(c.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
    }

    @Override
    public ResourceLocation getTextureLocation(Citizen e) { return SKINS[Math.floorMod(e.skin(), SKINS.length)]; }
}
