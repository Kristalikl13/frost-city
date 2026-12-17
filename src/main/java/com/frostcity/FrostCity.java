package com.frostcity;

import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

/** «Город Стужи» — градостроитель выживания в вечной зиме для многих игроков. */
@Mod(FrostCity.MODID)
public final class FrostCity {
    public static final String MODID = "frostcity";
    public static final Logger LOG = LogUtils.getLogger();

    public static ResourceLocation id(String p) { return new ResourceLocation(MODID, p); }

    public FrostCity() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        Reg.BLOCKS.register(bus);
        Reg.ITEMS.register(bus);
        Reg.TABS.register(bus);
        Reg.EFFECTS.register(bus);
        Reg.PARTICLES.register(bus);
        Reg.SOUNDS.register(bus);
        Reg.ENTITIES.register(bus);
        bus.addListener((net.minecraftforge.event.entity.EntityAttributeCreationEvent e) -> {
            e.put(Reg.CITIZEN.get(), com.frostcity.people.Citizen.attributes().build());
            e.put(Reg.MACHINE.get(), net.minecraft.world.entity.animal.IronGolem.createAttributes().build());
        });
        com.frostcity.world.WorldGen.BIOME_SOURCES.register(bus);
        com.frostcity.world.CityGen.FEATURES.register(bus);
        com.frostcity.world.CityGen.DENSITY.register(bus);
        com.frostcity.net.Net.init();
    }
}
