package com.frostcity.world;

import com.frostcity.FrostCity;
import com.mojang.serialization.Codec;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/** Регистрация источника биомов вечной зимы (тип мира «Город Стужи» — data/frostcity/worldgen/world_preset/frozen.json). */
public final class WorldGen {
    private WorldGen() {}

    public static final DeferredRegister<Codec<? extends BiomeSource>> BIOME_SOURCES = DeferredRegister.create(Registries.BIOME_SOURCE, FrostCity.MODID);
    public static final RegistryObject<Codec<? extends BiomeSource>> FROZEN = BIOME_SOURCES.register("frozen", () -> FrozenBiomeSource.CODEC);
}
