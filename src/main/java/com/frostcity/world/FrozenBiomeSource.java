package com.frostcity.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;

import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Вечная зима: обычный ландшафт, но каждый тёплый биом заменён снежным (равнины → снежные равнины, леса → снежная тайга,
 * океаны → замёрзшие, реки → замёрзшие реки, пляжи → снежные…). Подземные биомы остаются как есть.
 */
public final class FrozenBiomeSource extends BiomeSource {
    public static final Codec<FrozenBiomeSource> CODEC = RecordCodecBuilder.create(i -> i.group(
            BiomeSource.CODEC.fieldOf("parent").forGetter(s -> s.parent),
            RegistryOps.retrieveGetter(Registries.BIOME)
    ).apply(i, FrozenBiomeSource::new));

    final BiomeSource parent;
    final HolderGetter<Biome> biomes;
    private final Map<ResourceKey<Biome>, Holder<Biome>> map = new HashMap<>();

    public FrozenBiomeSource(BiomeSource parent, HolderGetter<Biome> biomes) {
        this.parent = parent;
        this.biomes = biomes;
    }

    @Override
    protected Codec<? extends BiomeSource> codec() { return CODEC; }

    @Override
    protected Stream<Holder<Biome>> collectPossibleBiomes() {
        return parent.possibleBiomes().stream().map(this::freeze).distinct();
    }

    @Override
    public Holder<Biome> getNoiseBiome(int x, int y, int z, Climate.Sampler sampler) {
        return freeze(parent.getNoiseBiome(x, y, z, sampler));
    }

    Holder<Biome> freeze(Holder<Biome> b) {
        var key = b.unwrapKey().orElse(null);
        if (key == null) return b;
        return map.computeIfAbsent(key, k -> {
            ResourceKey<Biome> t = target(k);
            if (t == null || t == k) return b;
            try { return biomes.getOrThrow(t); } catch (Exception e) { return b; }
        });
    }

    static ResourceKey<Biome> target(ResourceKey<Biome> k) {
        ResourceLocation id = k.location();
        if (!id.getNamespace().equals("minecraft")) return Biomes.SNOWY_PLAINS;
        String n = id.getPath();
        if (n.endsWith("ocean") || n.equals("frozen_river")) return Biomes.SNOWY_PLAINS;
        if (n.startsWith("frozen") || n.startsWith("snowy") || n.equals("ice_spikes") || n.equals("grove") || n.equals("jagged_peaks")
                || n.equals("deep_frozen_ocean")) return k;
        if (n.equals("dripstone_caves") || n.equals("lush_caves") || n.equals("deep_dark")) return k;
        // в пустоши нет морей: рельеф свой (world/FrostHeight), вода не нужна
        if (n.endsWith("ocean")) return Biomes.SNOWY_PLAINS;
        if (n.equals("river") || n.equals("frozen_river")) return Biomes.SNOWY_PLAINS;
        if (n.equals("beach") || n.equals("stony_shore")) return Biomes.SNOWY_BEACH;
        if (n.contains("taiga") || n.contains("forest") || n.equals("windswept_forest") || n.equals("mangrove_swamp")) return Biomes.SNOWY_TAIGA;
        if (n.equals("stony_peaks")) return Biomes.FROZEN_PEAKS;
        if (n.equals("meadow") || n.equals("cherry_grove")) return Biomes.GROVE;
        if (n.startsWith("windswept")) return Biomes.SNOWY_SLOPES;
        if (n.equals("mushroom_fields") || n.equals("sunflower_plains") || n.equals("eroded_badlands")) return Biomes.ICE_SPIKES;
        return Biomes.SNOWY_PLAINS;
    }
}
