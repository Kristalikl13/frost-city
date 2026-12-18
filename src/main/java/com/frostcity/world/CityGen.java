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
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> WILD = FEATURES.register("wild", () -> new WildGen(NoneFeatureConfiguration.CODEC));

    public static final DeferredRegister<Codec<? extends DensityFunction>> DENSITY = DeferredRegister.create(Registries.DENSITY_FUNCTION_TYPE, FrostCity.MODID);
    public static final RegistryObject<Codec<? extends DensityFunction>> HEIGHT = DENSITY.register("frost_height", () -> FrostHeight.CODEC.codec());

    /** Дальше этого (блоков от центра) города нет — чанк пропускаем сразу. */
    static final int REACH = (int) FrostHeight.CRATER + 8;

    /** Съезды из кратера тянутся до равнины. */
    static final int ROADS = (int) (FrostHeight.CRATER + FrostHeight.WALL + FrostHeight.OUTER + 10);

    public CityGen(Codec<NoneFeatureConfiguration> c) { super(c); }

    /** Съезды: мощёная колея с фонарями по обочинам; по гребню кратера — кольцо фонарей. */
    static void roads(WorldGenLevel l, int x0, int z0) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = x0; x < x0 + 16; x++)
            for (int z = z0; z < z0 + 16; z++) {
                int wx = x - CityPlan.X, wz = z - CityPlan.Z;
                double r = Math.hypot(wx, wz);
                if (r < FrostHeight.CRATER - 2 || r > ROADS) continue;
                double a = Math.atan2(wz, wx), side = 99;
                for (int k = 0; k < 6; k++) {
                    double ang = Math.atan2(17, 30) + Math.PI / 3 * k;
                    double da = ((a - ang + Math.PI) % (2 * Math.PI) + 2 * Math.PI) % (2 * Math.PI) - Math.PI;
                    if (Math.abs(da * r) < Math.abs(side)) side = da * r;
                }
                int y = l.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1;
                double ad = Math.abs(side);
                if (ad < 3.5) {
                    int h = (x * 31 + z * 17) & 7;
                    l.setBlock(p.set(x, y, z), h < 3 ? Blocks.COBBLESTONE.defaultBlockState() : h < 6 ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.PACKED_ICE.defaultBlockState(), 2);
                    for (int k = 1; k < 4; k++) if (!l.getBlockState(p.set(x, y + k, z)).isAir()) l.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
                } else if (ad >= 4.5 && ad < 5.5 && ((int) r) % 18 == 0) {
                    lampPost(l, p, x, y + 1, z);
                }
                // кольцо фонарей по гребню
                double rim = FrostHeight.CRATER + FrostHeight.WALL + 3;
                if (Math.abs(r - rim) < 0.5 && ((int) ((a + Math.PI) * rim)) % 24 == 0 && ad > 8) lampPost(l, p, x, y + 1, z);
            }
    }

    static void lampPost(WorldGenLevel l, BlockPos.MutableBlockPos p, int x, int y, int z) {
        for (int k = 0; k < 4; k++)
            l.setBlock(p.set(x, y + k, z), com.frostcity.Reg.LAMP_POST.get().defaultBlockState().setValue(com.frostcity.arch.Arch.Post.BASE, k == 0), 2);
        l.setBlock(p.set(x, y + 4, z), com.frostcity.Reg.GAS_LAMP.get().defaultBlockState(), 2);
    }

    public static boolean frozen(net.minecraft.world.level.chunk.ChunkGenerator g) {
        return g.getBiomeSource() instanceof FrozenBiomeSource;
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        if (!frozen(ctx.chunkGenerator())) return false;
        int x0 = ctx.origin().getX() & ~15, z0 = ctx.origin().getZ() & ~15;
        double nx = Math.max(Math.abs(x0 + 8 - CityPlan.X) - 8, 0), nz = Math.max(Math.abs(z0 + 8 - CityPlan.Z) - 8, 0);
        double near = Math.hypot(nx, nz);
        if (near > ROADS) return false;
        WorldGenLevel l = ctx.level();
        if (near > REACH - 12) roads(l, x0, z0);
        if (near > REACH) return true;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return false;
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
            if (!CityPlan.inOld(q, r)) continue;
            DType type = CityPlan.type(q, r);
            int v = CityPlan.variant(q, r);
            String name = type == null ? "plaza" : type == DType.GENERATOR ? "generator" : Tiles.nameFor(type, v, com.frostcity.city.Dep.COAL);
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
