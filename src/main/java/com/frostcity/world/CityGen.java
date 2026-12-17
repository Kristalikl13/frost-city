package com.frostcity.world;

import com.frostcity.FrostCity;
import com.frostcity.city.Builder;
import com.frostcity.city.CityPlan;
import com.frostcity.city.DType;
import com.frostcity.city.Hex;
import com.frostcity.city.Tiles;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.server.ServerLifecycleHooks;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

/**
 * Старый город ставится вместе с миром: каждый чанк внутри кратера сразу получает свою часть города —
 * мостовые, кварталы первых двух колец, генератор, ледяной панцирь на внешних клетках. Работает только
 * в мире «Город Стужи» (источник биомов {@link FrozenBiomeSource}); в остальных мирах ничего не делает.
 */
public final class CityGen extends Feature<NoneFeatureConfiguration> {
    public static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(Registries.FEATURE, FrostCity.MODID);
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> CITY = FEATURES.register("city", () -> new CityGen(NoneFeatureConfiguration.CODEC));

    public static final DeferredRegister<Codec<? extends DensityFunction>> DENSITY = DeferredRegister.create(Registries.DENSITY_FUNCTION_TYPE, FrostCity.MODID);
    public static final RegistryObject<Codec<? extends DensityFunction>> HEIGHT = DENSITY.register("frost_height", () -> FrostHeight.CODEC.codec());

    /** Дальше этого (блоков от центра) города нет — чанк пропускаем сразу. */
    static final int REACH = (int) FrostHeight.CRATER + 8;

    public CityGen(Codec<NoneFeatureConfiguration> c) { super(c); }

    public static boolean frozen(net.minecraft.world.level.chunk.ChunkGenerator g) {
        return g.getBiomeSource() instanceof FrozenBiomeSource;
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        if (!frozen(ctx.chunkGenerator())) return false;
        int x0 = ctx.origin().getX() & ~15, z0 = ctx.origin().getZ() & ~15;
        double nx = Math.max(Math.abs(x0 + 8 - CityPlan.X) - 8, 0), nz = Math.max(Math.abs(z0 + 8 - CityPlan.Z) - 8, 0);
        if (Math.hypot(nx, nz) > REACH) return false;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return false;
        WorldGenLevel l = ctx.level();
        int y0 = FrostHeight.CITY_Y;
        Set<Long> cells = new HashSet<>();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = x0; x < x0 + 16; x++)
            for (int z = z0; z < z0 + 16; z++) {
                long k = Hex.at(x - CityPlan.X, z - CityPlan.Z);
                int q = Hex.q(k), r = Hex.r(k);
                if (Hex.dist(q, r) > CityPlan.RADIUS) continue;
                cells.add(k);
                // расчистить столб (деревья, снег, неровности), подсыпать снизу
                for (int y = y0 + 56; y > y0; y--) {
                    p.set(x, y, z);
                    if (!l.getBlockState(p).isAir()) l.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
                }
                for (int y = y0 - 1; y > y0 - 8; y--) {
                    p.set(x, y, z);
                    BlockState s = l.getBlockState(p);
                    if (s.isAir() || s.canBeReplaced() || !s.getFluidState().isEmpty()) l.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
                    else break;
                }
                int dx = x - CityPlan.X - Hex.cx(q, r), dz = z - CityPlan.Z - Hex.cz(q, r);
                if (!CityPlan.inOld(q, r)) {
                    Random rnd = new Random(x * 341873128712L + z * 132897987541L);
                    Builder.crust(l, x, y0, z, dx, dz, rnd);
                } else {
                    l.setBlock(p.set(x, y0, z), Blocks.SNOW_BLOCK.defaultBlockState(), 2);
                    if (!CityPlan.built(q, r) && ((x * 7 + z * 13) & 7) < 2)
                        l.setBlock(p.set(x, y0 + 1, z), Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, 1 + ((x + z) & 1)), 2);
                }
            }
        // постройки старого города, своя часть в этом чанке
        for (long k : cells) {
            int q = Hex.q(k), r = Hex.r(k);
            if (!CityPlan.built(q, r)) continue;
            DType type = CityPlan.type(q, r);
            int v = CityPlan.variant(q, r);
            String name = type == DType.GENERATOR ? "generator" : Tiles.nameFor(type, v, com.frostcity.city.Dep.COAL);
            Tiles.Template tp = Tiles.get(server, name);
            Mirror mx = (v & 16) != 0 ? Mirror.FRONT_BACK : Mirror.NONE, mz = (v & 32) != 0 ? Mirror.LEFT_RIGHT : Mirror.NONE;
            int cx = CityPlan.X + Hex.cx(q, r), cz = CityPlan.Z + Hex.cz(q, r);
            for (int i = 0; i < tp.size(); i++) {
                int x = cx + (mx == Mirror.FRONT_BACK ? -tp.x[i] : tp.x[i]);
                int z = cz + (mz == Mirror.LEFT_RIGHT ? -tp.z[i] : tp.z[i]);
                if (x < x0 || x >= x0 + 16 || z < z0 || z >= z0 + 16) continue;
                if (Hex.at(x - CityPlan.X, z - CityPlan.Z) != k) continue;
                l.setBlock(p.set(x, y0 + tp.y[i], z), tp.st[i].mirror(mx).mirror(mz), 2);
            }
        }
        return true;
    }
}
