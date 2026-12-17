package com.frostcity.client;

import com.frostcity.FrostCity;
import com.frostcity.tech.Machine;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.IronGolemModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/** Паровые машины: автоматон в латуни и копоти, ледокол вдвое выше, с бурами. */
public class MachineRenderer extends MobRenderer<Machine, IronGolemModel<Machine>> {
    static final ResourceLocation AUTO = FrostCity.id("textures/entity/automaton.png"), ICE = FrostCity.id("textures/entity/icebreaker.png");

    public MachineRenderer(EntityRendererProvider.Context c) { super(c, new IronGolemModel<>(c.bakeLayer(ModelLayers.IRON_GOLEM)), 0.9F); }

    @Override public ResourceLocation getTextureLocation(Machine m) { return m.kind() == Machine.ICEBREAKER ? ICE : AUTO; }

    @Override
    protected void scale(Machine m, PoseStack ps, float pt) {
        if (m.kind() == Machine.ICEBREAKER) ps.scale(2F, 2F, 2F);
    }
}
