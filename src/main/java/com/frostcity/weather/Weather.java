package com.frostcity.weather;

import com.frostcity.Reg;
import com.frostcity.city.City;
import com.frostcity.city.DType;
import com.frostcity.city.Hex;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Снег на земле и обморожение. Снег копится слоями вокруг игроков (в бурю — сугробы), в тепле генератора и обогретых
 * районах тает. Протоптанный снег проседает. Обморожение — три стадии по теплу тела.
 */
public final class Weather {
    private Weather() {}

    /** Наибольшая высота сугроба по силе бури. */
    static final int[] MAX_LAYERS = {2, 3, 5, 7};
    /** Множитель скорости снегонакопления (для съёмки и ивентов: /city snowrate). */
    public static int RATE = 1;
    static final RandomSource R = RandomSource.create();
    static final Map<UUID, Float> WALK = new HashMap<>();

    /** Насколько тепло тает снег в точке: 0 — не тает, 1 — тает сразу. */
    public static double melt(City c, int x, int z) {
        if (!c.founded) return 0;
        int ox = x - c.center.getX(), oz = z - c.center.getZ();
        City.Tile t = c.tiles.get(Hex.at(ox, oz));
        if (t == null || t.state != City.TState.BUILT) return 0;
        City.District d = c.districtOf(t);
        if (d != null && d.type == DType.GENERATOR) return c.heatSupply > 0 && Math.hypot(ox, oz) < 45 ? 0.9 : 0.05;
        return Math.max(0, c.heatRatio) * 0.45;
    }

    /** Раз в секунду. */
    public static void tick(ServerLevel l, City c) {
        int storm = c.story.stormLevel;
        int max = MAX_LAYERS[Math.max(0, Math.min(3, storm))];
        for (ServerPlayer p : l.players()) {
            int n = (3 + storm * 6) * RATE;
            for (int i = 0; i < n; i++) {
                int x = p.getBlockX() + R.nextInt(81) - 40, z = p.getBlockZ() + R.nextInt(81) - 40;
                if (!l.hasChunk(x >> 4, z >> 4)) continue;
                int y = l.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
                BlockPos top = new BlockPos(x, y - 1, z), at = top.above();
                BlockState ts = l.getBlockState(top);
                double m = melt(c, x, z);
                if (m > 0 && R.nextDouble() < m) {
                    if (ts.is(Blocks.SNOW)) {
                        int k = ts.getValue(SnowLayerBlock.LAYERS);
                        l.setBlockAndUpdate(top, k <= 1 ? Blocks.AIR.defaultBlockState() : ts.setValue(SnowLayerBlock.LAYERS, k - 1));
                    }
                    continue;
                }
                if (m > 0.3) continue;   // в тёплом месте снег не копится
                if (!l.getBiome(at).value().coldEnoughToSnow(at)) continue;
                if (ts.is(Blocks.SNOW)) {
                    int k = ts.getValue(SnowLayerBlock.LAYERS);
                    // сугробы растут неравномерно: ветер наметает у стен
                    int lim = max + (windward(l, top) ? 1 : 0);
                    if (k < lim && R.nextFloat() < 0.7F) l.setBlockAndUpdate(top, ts.setValue(SnowLayerBlock.LAYERS, k + 1));
                } else if (l.getBlockState(at).isAir() && Blocks.SNOW.defaultBlockState().canSurvive(l, at) && !ts.is(Reg.FROZEN_CRUST.get())) {
                    l.setBlockAndUpdate(at, Blocks.SNOW.defaultBlockState());
                }
            }
        }
    }

    static boolean windward(ServerLevel l, BlockPos p) {
        for (BlockPos q : new BlockPos[]{p.north(), p.south(), p.east(), p.west()})
            if (l.getBlockState(q).isCollisionShapeFullBlock(l, q)) return true;
        return false;
    }

    /** Каждые 10 тиков: протоптанный снег проседает. */
    public static void trample(ServerPlayer p) {
        float w = p.walkDist, last = WALK.getOrDefault(p.getUUID(), w);
        WALK.put(p.getUUID(), w);
        if (w - last < 0.4F || !p.onGround() || p.isSpectator()) return;
        BlockPos at = p.blockPosition();
        BlockState s = p.level().getBlockState(at);
        if (s.is(Blocks.SNOW)) {
            int k = s.getValue(SnowLayerBlock.LAYERS);
            if (k >= 3 && R.nextFloat() < 0.25F) p.level().setBlockAndUpdate(at, s.setValue(SnowLayerBlock.LAYERS, k - 1));
        }
    }

    static final String[] STAGE = {
            "Пальцы немеют — пора к теплу",
            "Обморожение: руки не слушаются! Грейся у огня или в доме",
            "Тело замерзает! Срочно к огню, иначе погибнешь"};

    /** Раз в секунду по теплу тела 0..100 и ощущаемой температуре. */
    public static void frostbite(ServerPlayer p, float body, float feel) {
        if (p.isCreative() || p.isSpectator()) return;
        var fx = Reg.FROSTBITE.get();
        MobEffectInstance cur = p.getEffect(fx);
        int stage = body <= 0 ? 2 : body < 12 ? 1 : body < 30 ? 0 : -1;
        if (stage >= 0) {
            if (cur == null || cur.getAmplifier() < stage) {
                if (cur == null) com.frostcity.city.City.get(p.server).stat(p.getUUID(), com.frostcity.city.City.ST_FROST, 1);
                p.displayClientMessage(Component.literal("❄ " + STAGE[stage]).withStyle(stage == 2 ? ChatFormatting.RED : ChatFormatting.AQUA), true);
                p.addEffect(new MobEffectInstance(fx, 20 * 45, stage, false, false, true));
            } else if (cur.getAmplifier() == stage) p.addEffect(new MobEffectInstance(fx, 20 * 45, stage, false, false, true));
        } else if (cur != null && feel >= 15 && cur.getDuration() > 200) {
            // отогреваться у огня — секунд десять, на холоде само не пройдёт быстрее
            p.removeEffect(fx);
            p.addEffect(new MobEffectInstance(fx, 200, Math.max(0, cur.getAmplifier() - 1), false, false, true));
            if (cur.getAmplifier() >= 2) {   // третья стадия не проходит бесследно
                p.addEffect(new MobEffectInstance(Reg.FROST_FINGERS.get(), 20 * 60 * 20, 0, false, true, true));
                p.displayClientMessage(Component.literal("Пальцы отошли, но плохо слушаются — нужна мазь от обморожения.").withStyle(ChatFormatting.AQUA), true);
            }
        }
    }
}
