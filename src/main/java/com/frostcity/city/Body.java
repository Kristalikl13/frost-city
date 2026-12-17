package com.frostcity.city;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Тепло тела игрока 0..100. На морозе убывает (тем быстрее, чем холоднее), у огня, в тёплом районе и в одежде — держится.
 * На нуле — ванильное обморожение (иней на экране, замедление, урон холодом).
 */
public final class Body {
    private Body() {}

    static final String KEY = "frostcity_body";
    /** Множитель остывания (для ивентов и съёмки: /city coldrate). */
    public static float RATE = 1F;

    public static float body(ServerPlayer p) {
        var t = p.getPersistentData();
        return t.contains(KEY) ? t.getFloat(KEY) : 100F;
    }

    /** Ощущаемая температура в точке игрока. */
    public static float feel(ServerPlayer p, City c) {
        if (!c.founded) return 10F;
        double t = c.temperature();
        int ox = p.getBlockX() - c.center.getX(), oz = p.getBlockZ() - c.center.getZ();
        City.Tile tile = c.tiles.get(Hex.at(ox, oz));
        boolean sky = p.level().canSeeSky(p.blockPosition().above());
        if (tile == null) t -= 8;                                   // за пределами города — ветер Пустоши
        else if (tile.state == City.TState.BUILT) {
            City.District d = c.districtOf(tile);
            double heat = c.heatRatio;
            if (d != null && d.type == DType.GENERATOR) {
                double r = Math.hypot(ox, oz);
                t += Math.max(0, 45 - r) * 1.1 * (c.heatSupply > 0 ? 1 : 0.1);
            } else t += (sky ? 12 : 34) * heat;                     // улицы греет город, в домах тепло, если генератор справляется
        } else if (tile.state != City.TState.ICE) t += 4;
        if (!sky) t += 6;                                           // под крышей нет ветра
        else t -= 4 * c.story.stormLevel;                           // в бурю ветер выдувает тепло
        int sh = com.frostcity.survival.Survival.shelter(p);
        t += nearFire(p) || sh == 1 ? 30 : 0;
        if (sh == 2) t += 12 + (sky ? 4 * c.story.stormLevel : 0);    // в палатке нет ветра
        t += clothes(p);
        t += com.frostcity.survival.Survival.warmth(p);
        return (float) t;
    }

    static boolean nearFire(ServerPlayer p) {
        BlockPos o = p.blockPosition();
        for (BlockPos q : BlockPos.betweenClosed(o.offset(-3, -2, -3), o.offset(3, 2, 3))) {
            BlockState s = p.level().getBlockState(q);
            if (s.is(BlockTags.CAMPFIRES) && s.getValue(CampfireBlock.LIT)) return true;
            if (com.frostcity.tech.Compat.heat(s)) return true;
            if (s.is(BlockTags.FIRE) || s.is(Blocks.LAVA) || s.is(Blocks.MAGMA_BLOCK)) return true;
            if (s.getBlock() instanceof AbstractFurnaceBlock && s.getValue(AbstractFurnaceBlock.LIT)) return true;
        }
        return false;
    }

    static float clothes(ServerPlayer p) {
        float w = 0;
        for (EquipmentSlot s : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack it = p.getItemBySlot(s);
            if (it.getItem() instanceof com.frostcity.weather.WinterClothes wc) w += wc.warmth;
            else if (it.getItem() instanceof ArmorItem a) w += a.getMaterial() == ArmorMaterials.LEATHER ? 7 : 2;
        }
        return w;
    }

    /** Горячая еда: тело сразу теплее. */
    public static void warm(ServerPlayer p, float up) { p.getPersistentData().putFloat(KEY, Math.min(100, body(p) + up)); }

    /** Раз в секунду. */
    public static float update(ServerPlayer p, City c) {
        float feel = feel(p, c);
        float b = body(p);
        if (p.isCreative() || p.isSpectator() || !c.founded || !c.season.live()) b = 100;
        else if (feel >= 5) b = Math.min(100, b + 4F);
        else if (feel < 0) b = Math.max(0, b + feel * 0.025F * RATE);
        p.getPersistentData().putFloat(KEY, b);
        com.frostcity.weather.Weather.frostbite(p, b, feel);
        if (c.founded && c.season.live()) com.frostcity.survival.Survival.tick(p, c, b, feel);
        return feel;
    }

    /** Каждый тик: иней на экране по мере остывания. */
    public static void frost(ServerPlayer p) {
        if (p.isCreative() || p.isSpectator()) return;
        float b = body(p);
        if (b > 0) return;   // иней на экране рисует сам мод; на нуле — ванильное обморожение с уроном
        int need = p.getTicksRequiredToFreeze();
        if (p.getTicksFrozen() < need + 20) p.setTicksFrozen(need + 20);
    }
}
