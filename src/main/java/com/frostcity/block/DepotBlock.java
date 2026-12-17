package com.frostcity.block;

import com.frostcity.Reg;
import com.frostcity.city.City;
import com.frostcity.city.Res;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Городской склад: игрок сдаёт добытое в общий запас города (уголь → топливо, лес и металл → материалы, еда → еда,
 * теплоталоны → в казну), получает заслуги и плату теплоталонами из казны.
 */
public class DepotBlock extends Block {
    public DepotBlock(Properties p) { super(p); }

    /** Сколько единиц ресурса даёт один предмет; null — склад не берёт. */
    static Object[] value(ItemStack s) {
        if (s.is(Items.COAL)) return new Object[]{Res.FUEL, 4.0};
        if (s.is(Items.CHARCOAL)) return new Object[]{Res.FUEL, 3.0};
        if (s.is(Items.COAL_BLOCK)) return new Object[]{Res.FUEL, 36.0};
        if (s.is(ItemTags.LOGS)) return new Object[]{Res.MATERIALS, 2.0};
        if (s.is(ItemTags.PLANKS)) return new Object[]{Res.MATERIALS, 0.5};
        if (s.is(Items.IRON_INGOT) || s.is(Items.RAW_IRON)) return new Object[]{Res.MATERIALS, 5.0};
        if (s.is(Items.IRON_BLOCK)) return new Object[]{Res.MATERIALS, 45.0};
        if (s.is(Items.COPPER_INGOT) || s.is(Items.RAW_COPPER)) return new Object[]{Res.MATERIALS, 2.5};
        if (s.is(Items.COBBLESTONE) || s.is(Items.STONE) || s.is(Items.COBBLED_DEEPSLATE)) return new Object[]{Res.MATERIALS, 0.2};
        if (s.is(Items.BRICKS) || s.is(Items.BRICK)) return new Object[]{Res.MATERIALS, 0.6};
        if (s.is(Reg.HEATSTAMP.get())) return new Object[]{Res.HEATSTAMPS, 1.0};
        if (s.is(Reg.GOODS_CRATE.get())) return new Object[]{Res.GOODS, 12.0};
        Object[] cr = com.frostcity.tech.Compat.depot(s);
        if (cr != null) return cr;
        if (s.is(Reg.WOLF_PELT.get())) return new Object[]{Res.GOODS, 6.0};
        if (s.is(Reg.BEAR_PELT.get())) return new Object[]{Res.GOODS, 15.0};
        if (s.isEdible()) {
            var f = s.getFoodProperties(null);
            return new Object[]{Res.FOOD, f == null ? 1.0 : Math.max(0.5, f.getNutrition() * 0.6)};
        }
        return null;
    }

    @Override
    @SuppressWarnings("deprecation")
    public InteractionResult use(BlockState st, Level l, BlockPos pos, Player pl, InteractionHand hand, BlockHitResult hit) {
        if (l.isClientSide) return InteractionResult.SUCCESS;
        ServerPlayer p = (ServerPlayer) pl;
        City c = City.get(p.server);
        if (!c.founded) { p.sendSystemMessage(Component.literal("Склад пуст: город ещё не основан.").withStyle(ChatFormatting.GRAY)); return InteractionResult.CONSUME; }
        ItemStack s = p.getItemInHand(hand);
        Object[] v = s.isEmpty() ? null : value(s);
        if (v == null) {
            com.frostcity.city.Notes.send(p, com.frostcity.city.Notes.Cat.PERSONAL, "Склад города: принимает уголь, лес, металл, камень, кирпич, еду и теплоталоны. Твои заслуги: "
                    + Math.round(c.merit.getOrDefault(p.getUUID(), 0.0)), ChatFormatting.GRAY);
            return InteractionResult.CONSUME;
        }
        Res r = (Res) v[0];
        double units = (Double) v[1] * s.getCount();
        c.stock[r.ordinal()] += units;
        int n = s.getCount();
        s.shrink(n);
        int pay = 0;
        if (r != Res.HEATSTAMPS) {
            c.merit.merge(p.getUUID(), units, Double::sum);
            pay = (int) Math.min(c.stock[Res.HEATSTAMPS.ordinal()], Math.floor(units / (r == Res.GOODS ? 8.0 : 25.0)));
            pay -= (int) Math.floor(pay * c.eco.tax / 100.0);   // налог остаётся в казне
            if (pay > 0) {
                c.stock[Res.HEATSTAMPS.ordinal()] -= pay;
                ItemStack st2 = new ItemStack(Reg.HEATSTAMP.get(), pay);
                if (!p.getInventory().add(st2)) p.drop(st2, false);
            }
        }
        c.setDirty();
        if (r != Res.HEATSTAMPS) { c.stat(p.getUUID(), com.frostcity.city.City.ST_DELIVER, (int) Math.round(units)); c.stat(p.getUUID(), com.frostcity.city.City.ST_STAMPS, pay); }
        l.playSound(null, pos, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 0.8F, 0.9F);
        com.frostcity.city.Notes.send(p, com.frostcity.city.Notes.Cat.PERSONAL, "Сдано: " + n + " шт. → " + r.ru.toLowerCase() + " +" + Math.round(units) + (pay > 0 ? ", плата " + pay + " теплоталонов" : ""), ChatFormatting.GOLD);
        return InteractionResult.CONSUME;
    }
}
