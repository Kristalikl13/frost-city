package com.frostcity.world;

import com.frostcity.city.CityPlan;
import com.frostcity.city.Tiles;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraftforge.server.ServerLifecycleHooks;

/**
 * Находки пустоши при генерации мира: руины домов, упавшие трубы, мёртвые деревья, вмёрзшие повозки,
 * остовы мачт, гурии с фонарями, гондолы дирижаблей. Каждая — в пределах своего чанка. Только в мире «Город Стужи».
 */
public final class WildGen extends Feature<NoneFeatureConfiguration> {
    static final String[] NAMES = {"wild_ruin_0", "wild_ruin_1", "wild_ruin_2", "wild_stack", "wild_trees_0", "wild_trees_1",
            "wild_cart", "wild_mast", "wild_cairn", "wild_gondola"};
    static final int[] WEIGHT = {3, 3, 3, 2, 4, 4, 3, 2, 3, 1};

    public WildGen(Codec<NoneFeatureConfiguration> c) { super(c); }

    /** Последние поставленные находки (для съёмки и отладки): x, y, z, номер вида. */
    public static final java.util.concurrent.ConcurrentLinkedDeque<int[]> PLACED = new java.util.concurrent.ConcurrentLinkedDeque<>();

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        if (!CityGen.frozen(ctx.chunkGenerator())) return false;
        WorldGenLevel l = ctx.level();
        RandomSource rnd = ctx.random();
        int cx = (ctx.origin().getX() & ~15) + 8, cz = (ctx.origin().getZ() & ~15) + 8;
        if (Math.hypot(cx - CityPlan.X, cz - CityPlan.Z) < FrostHeight.CRATER + FrostHeight.WALL + 40) return false;
        int y = l.getHeight(Heightmap.Types.WORLD_SURFACE_WG, cx, cz);
        int lo = y, hi = y;
        for (int[] d : new int[][]{{-6, -6}, {6, -6}, {-6, 6}, {6, 6}}) {
            int h = l.getHeight(Heightmap.Types.WORLD_SURFACE_WG, cx + d[0], cz + d[1]);
            lo = Math.min(lo, h); hi = Math.max(hi, h);
        }
        if (hi - lo > 4) return false;                       // крутой склон — не ставим
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return false;
        int total = 0;
        for (int w : WEIGHT) total += w;
        int pick = rnd.nextInt(total), i = 0;
        while (pick >= WEIGHT[i]) pick -= WEIGHT[i++];
        Tiles.Template tp = Tiles.get(server, NAMES[i]);
        Rotation rot = Rotation.getRandom(rnd);
        Mirror mir = rnd.nextBoolean() ? Mirror.FRONT_BACK : Mirror.NONE;
        int y0 = lo - 1;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int k = 0; k < tp.size(); k++) {
            int x = tp.x[k], z = tp.z[k];
            if (mir == Mirror.FRONT_BACK) x = -x;
            int rx = switch (rot) { case CLOCKWISE_90 -> -z; case CLOCKWISE_180 -> -x; case COUNTERCLOCKWISE_90 -> z; default -> x; };
            int rz = switch (rot) { case CLOCKWISE_90 -> x; case CLOCKWISE_180 -> -z; case COUNTERCLOCKWISE_90 -> -x; default -> z; };
            if (Math.abs(rx) > 7 || Math.abs(rz) > 7) continue;
            BlockState s = tp.st[k].mirror(mir).rotate(rot);
            p.set(cx + rx, y0 + tp.y[k], cz + rz);
            BlockState was = l.getBlockState(p);
            if (s.is(net.minecraft.world.level.block.Blocks.SNOW) && !was.isAir()) continue;   // сугроб только на пустое место
            l.setBlock(p, s, 2);
        }
        PLACED.addFirst(new int[]{cx, y0, cz, i});
        while (PLACED.size() > 64) PLACED.pollLast();
        return true;
    }
}
